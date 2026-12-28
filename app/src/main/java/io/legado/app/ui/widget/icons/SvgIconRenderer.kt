package io.legado.app.ui.widget.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.core.graphics.PathParser as AndroidPathParser
import com.caverock.androidsvg.SVG

/**
 * 完整 SVG 渲染后端（基于项目已有的 androidsvg）。
 *
 * 支持根标签继承属性、<text> 与 transform、viewBox、注释、多段 path 等完整 SVG 语法。
 * 线条粗细：描边型按「全局粗细 / 基准线宽」等比缩放 stroke-width；
 * 填充型以原图为基准做保形偏移（加粗同色膨胀、变细离屏 CLEAR 腐蚀），不出现中空双线。
 * 描绘方式（[filled]）始终以用户选择为准，会覆盖 SVG 自身的 fill / stroke 声明。
 */
object SvgIconRenderer {

    private const val CACHE_LIMIT = 240
    private val cache = LinkedHashMap<String, SVG>()

    private val colorAttrRegex = Regex(
        """(\bfill|\bstroke|\bstop-color)\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )
    private val strokeWidthAttrRegex = Regex(
        """(\bstroke-width)\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )
    private val numberRegex = Regex("""^\s*(\d+(?:\.\d+)?)(.*)$""")
    private val svgOpenTagRegex = Regex("""<svg\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val xmlnsRegex = Regex("""\bxmlns\s*=""", RegexOption.IGNORE_CASE)

    /** 解析输入中的首个 stroke-width（用于 Spec.baseStroke） */
    fun parseStrokeWidth(input: String): Float? {
        val m = strokeWidthAttrRegex.find(input) ?: return null
        return numberRegex.find(m.groupValues[2])?.groupValues?.get(1)?.toFloatOrNull()
            ?.takeIf { it > 0f }
    }

    /** 解析整体绘制方式：fill="none" + stroke 非空 → 描边；否则填充 */
    fun parseIsFill(input: String): Boolean? {
        if (!input.trim().startsWith("<")) return null
        val fills = colorAttrRegex.findAll(input).filter { it.groupValues[1].lowercase() == "fill" }
            .map { it.groupValues[2].trim() }.toList()
        val strokes = colorAttrRegex.findAll(input).filter { it.groupValues[1].lowercase() == "stroke" }
            .map { it.groupValues[2].trim() }.toList()
        val hasStroke = strokes.any { it.isNotBlank() && !it.equals("none", true) && !it.equals("transparent", true) }
        val hasFill = fills.any { it.isNotBlank() && !it.equals("none", true) && !it.equals("transparent", true) }
        return when {
            hasStroke && !hasFill -> false
            hasFill -> true
            else -> null
        }
    }

    /** 校验 SVG / 裸 path 是否可解析；返回 null 表示有效，否则返回错误说明 */
    fun validate(
        source: String,
        targetStroke: Float,
        baseStroke: Float,
        filled: Boolean,
    ): String? {
        if (source.isBlank()) return "内容为空"
        val error = runCatching {
            val doc = buildDocument(source, targetStroke, baseStroke, "#000000", false, filled)
            SVG.getFromString(doc)
        }.exceptionOrNull() ?: return null
        return error.message?.take(120) ?: "无法解析该 SVG / path"
    }

    private fun colorHex(colorArgb: Int): String = "#%06X".format(0xFFFFFF and colorArgb)

    /** 裸 path 包成 SVG；normalize=true 时按 18.2 包围盒等比居中并补偿线宽 */
    private fun barePathSvg(pathData: String, paintAttr: String, normalize: Boolean): String {
        var viewBox = "0 0 24 24"
        var effectivePaintAttr = paintAttr
        if (normalize) {
            val parsed = runCatching { AndroidPathParser.createPathFromPathData(pathData) }.getOrNull()
            if (parsed != null) {
                val bounds = RectF()
                parsed.computeBounds(bounds, false)
                val span = maxOf(bounds.width(), bounds.height())
                if (span > 0f) {
                    val vb = span * AppIcons.VIEWPORT / AppIcons.BASE_SPAN
                    viewBox = "%.3f %.3f %.3f %.3f".format(
                        bounds.centerX() - vb / 2f, bounds.centerY() - vb / 2f, vb, vb,
                    )
                    // viewBox 变大/变小时反向补偿 stroke-width，使归一化后的屏幕线宽仍为 targetStroke
                    // 否则跨度大的图标线会变细、跨度小的图标线会变粗
                    val strokeScale = vb / AppIcons.VIEWPORT
                    effectivePaintAttr = strokeWidthAttrRegex.replace(paintAttr) { m ->
                        val match = numberRegex.find(m.groupValues[2].trim()) ?: return@replace m.value
                        val num = match.groupValues[1].toFloatOrNull() ?: return@replace m.value
                        val unit = match.groupValues[2].trim()
                        "${m.groupValues[1]}=\"${"%.3f".format(num * strokeScale)}$unit\""
                    }
                }
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"$viewBox\">" +
            "<path d=\"$pathData\" $effectivePaintAttr stroke-linecap=\"round\" stroke-linejoin=\"round\"/>" +
            "</svg>"
    }

    /** 根标签注入绘制属性 */
    private fun injectRootAttrs(tag: String, attrs: String): String {
        var out = tag.replace(
            Regex("""\s(fill|stroke|stroke-width|stroke-linecap|stroke-linejoin)\s*=\s*["'][^"']*["']""", RegexOption.IGNORE_CASE),
            "",
        )
        if (out.endsWith("/>")) out = out.dropLast(2) + attrs + "/>"
        else if (out.endsWith(">")) out = out.dropLast(1) + attrs + ">"
        return out
    }

    /** 构造可直接交给 androidsvg 解析的 SVG 文档，并应用颜色、描绘方式与线宽 */
    private fun buildDocument(
        source: String,
        targetStroke: Float,
        baseStroke: Float,
        colorHex: String,
        normalize: Boolean,
        filled: Boolean,
        clearMask: Boolean = false,
        clearWidth: Float = 0f,
    ): String {
        val input = source.trim().removePrefix("\uFEFF")
            .replace(Regex("""<\?xml[^>]*\?>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<!DOCTYPE\s+svg\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val hasSvgRoot = svgOpenTagRegex.containsMatchIn(input)
        val doc = if (hasSvgRoot) {
            input
        } else {
            // 裸 path 以 baseStroke 写入，随后统一按 ratio 缩放到 targetStroke
            val paintAttr = if (clearMask) {
                "fill=\"none\" stroke=\"$colorHex\" stroke-width=\"${"%.3f".format(clearWidth.coerceAtLeast(0.05f))}\""
            } else if (filled) {
                "fill=\"$colorHex\" stroke=\"none\""
            } else {
                "fill=\"none\" stroke=\"$colorHex\" stroke-width=\"${"%.3f".format(baseStroke.coerceAtLeast(0.05f))}\""
            }
            barePathSvg(input, paintAttr, normalize)
        }

        val ratio = if (clearMask) 1f else (targetStroke / baseStroke).coerceIn(0.2f, 3f)
        var out = colorAttrRegex.replace(doc) { m ->
            val value = m.groupValues[2].trim()
            if (value.equals("none", true) || value.equals("transparent", true) || value.startsWith("url(")) {
                m.value
            } else {
                "${m.groupValues[1]}=\"$colorHex\""
            }
        }
        out = strokeWidthAttrRegex.replace(out) { m ->
            val match = numberRegex.find(m.groupValues[2].trim()) ?: return@replace m.value
            val num = match.groupValues[1].toFloatOrNull() ?: return@replace m.value
            val unit = match.groupValues[2].trim()
            val scaled = (num * ratio).coerceIn(0.05f, 12f)
            "${m.groupValues[1]}=\"${"%.3f".format(scaled)}$unit\""
        }

        if (hasSvgRoot) {
            // 描绘方式以用户选择为准，覆盖 SVG 自身的 fill / stroke 声明
            if (!filled && !clearMask) {
                out = colorAttrRegex.replace(out) { m ->
                    val v = m.groupValues[2].trim()
                    if (m.groupValues[1].equals("fill", true) &&
                        !v.equals("none", true) && !v.equals("transparent", true) && !v.startsWith("url(")
                    ) "fill=\"none\"" else m.value
                }
            } else if (filled && !clearMask) {
                out = colorAttrRegex.replace(out) { m ->
                    val v = m.groupValues[2].trim()
                    if (m.groupValues[1].equals("stroke", true) &&
                        !v.equals("none", true) && !v.equals("transparent", true)
                    ) "stroke=\"none\"" else m.value
                }
            }

            val strokeAttrs = colorAttrRegex.findAll(out).filter { it.groupValues[1].equals("stroke", true) }
            val hasStroke = strokeAttrs.any {
                val v = it.groupValues[2].trim()
                !v.equals("none", true) && !v.equals("transparent", true)
            }
            val hasFill = colorAttrRegex.findAll(out).any { it.groupValues[1].equals("fill", true) }
            val delta = (targetStroke - baseStroke) / 2f
            val injectAttrs = when {
                clearMask -> " stroke=\"$colorHex\" stroke-width=\"${"%.3f".format(maxOf(0.05f, clearWidth))}\"" +
                    " stroke-linecap=\"round\" stroke-linejoin=\"round\""
                !filled && !hasStroke -> " stroke=\"$colorHex\" stroke-width=\"${"%.3f".format(targetStroke)}\"" +
                    " stroke-linecap=\"round\" stroke-linejoin=\"round\""
                !filled -> " stroke-width=\"${"%.3f".format(targetStroke)}\"" +
                    " stroke-linecap=\"round\" stroke-linejoin=\"round\""
                !hasFill -> " fill=\"$colorHex\" stroke=\"none\""
                delta > 0.05f -> " stroke=\"$colorHex\" stroke-width=\"${"%.3f".format(delta * 2f)}\"" +
                    " stroke-linecap=\"round\" stroke-linejoin=\"round\""
                else -> ""
            }
            if (injectAttrs.isNotBlank()) {
                out = svgOpenTagRegex.replace(out) { m -> injectRootAttrs(m.value, injectAttrs) }
            }
        }
        if (hasSvgRoot && !xmlnsRegex.containsMatchIn(out)) {
            out = svgOpenTagRegex.replace(out) { m ->
                m.value.replace("<svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"", ignoreCase = true)
            }
        }
        return out
    }

    private fun getSvg(key: String, document: String): SVG? {
        cache[key]?.let { return it }
        val svg = runCatching { SVG.getFromString(document) }.getOrNull() ?: return null
        if (svg.documentViewBox == null) {
            runCatching { svg.setDocumentViewBox(0f, 0f, AppIcons.VIEWPORT, AppIcons.VIEWPORT) }
        }
        if (cache.size >= CACHE_LIMIT) {
            val it = cache.iterator()
            it.next(); it.remove()
        }
        cache[key] = svg
        return svg
    }

    private fun renderSvg(
        canvas: Canvas,
        source: String,
        targetStroke: Float,
        baseStroke: Float,
        colorHex: String,
        sizePx: Float,
        normalize: Boolean,
        filled: Boolean,
        clearMask: Boolean = false,
        clearWidth: Float = 0f,
    ): Boolean {
        val key = "${source.hashCode()}#$targetStroke#$baseStroke#$colorHex#$normalize#$filled#$clearMask"
        val doc = buildDocument(source, targetStroke, baseStroke, colorHex, normalize, filled, clearMask, clearWidth)
        val svg = getSvg(key, doc) ?: return false
        runCatching {
            svg.setDocumentWidth(sizePx)
            svg.setDocumentHeight(sizePx)
            svg.renderToCanvas(canvas)
        }.onFailure { return false }
        return true
    }

    /**
     * 将 SVG / 裸 path 绘制到 [canvas]。
     * @param normalize 裸 path 是否按 18.2 包围盒归一化
     * @param colorArgb 目标着色
     */
    fun draw(
        canvas: Canvas,
        source: String,
        targetStroke: Float,
        baseStroke: Float,
        colorArgb: Int,
        sizePx: Float,
        filled: Boolean,
        normalize: Boolean = false,
    ): Boolean {
        if (source.isBlank() || sizePx <= 0f) return false
        val colorHex = colorHex(colorArgb)
        val delta = (targetStroke - baseStroke) / 2f
        val erode = filled && delta < -0.05f && !strokeWidthAttrRegex.containsMatchIn(source)
        if (!erode) {
            return renderSvg(canvas, source, targetStroke, baseStroke, colorHex, sizePx, normalize, filled)
        }

        val width = sizePx.toInt().coerceAtLeast(1)
        val body = Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888)
        val mask = Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888)
        return runCatching {
            val bodyCanvas = Canvas(body)
            val maskCanvas = Canvas(mask)
            val okBody = renderSvg(bodyCanvas, source, targetStroke, baseStroke, colorHex, sizePx, normalize, filled)
            val okMask = renderSvg(
                maskCanvas, source, targetStroke, baseStroke, colorHex, sizePx, normalize, filled,
                clearMask = true, clearWidth = (baseStroke - targetStroke).coerceAtLeast(0.05f),
            )
            if (okBody && okMask) {
                bodyCanvas.drawBitmap(mask, 0f, 0f, Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                })
                canvas.drawBitmap(body, 0f, 0f, null)
                true
            } else false
        }.getOrDefault(false).also {
            if (!body.isRecycled) body.recycle()
            if (!mask.isRecycled) mask.recycle()
        }
    }
}
