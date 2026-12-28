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
 * 相比只提取 <path d> 的简易解析，支持：
 * - 根 <svg> 的 fill / stroke / stroke-width / stroke-linecap / stroke-linejoin 继承
 * - <text> 元素（含 font-size / font-weight / transform 透视变换）
 * - <path> / <circle> / <rect> / <line> / <polyline> / <polygon> / <ellipse> / <g>
 * - viewBox、注释、CSS 类以外的内联属性与 transform
 *
 * 线条粗细控制：
 * - 描边型：把 SVG 内所有 stroke-width 按「全局粗细 / 基准线宽」等比缩放；
 * - 填充型：以基准线宽为原图外观，加粗时给根元素注入同色描边膨胀，
 *   变细时用离屏 CLEAR 蒙版腐蚀，保持原图标外形，不出现中空双线。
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

    private fun colorHex(colorArgb: Int): String = "#%06X".format(0xFFFFFF and colorArgb)

    /** 裸 path 包成 SVG；normalize=true 时按 18.2 包围盒等比居中，与图标库既有视觉尺寸一致 */
    private fun barePathSvg(pathData: String, paintAttr: String, normalize: Boolean): String {
        var viewBox = "0 0 24 24"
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
                }
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"$viewBox\">" +
            "<path d=\"$pathData\" $paintAttr stroke-linecap=\"round\" stroke-linejoin=\"round\"/>" +
            "</svg>"
    }

    /** 构造可直接交给 androidsvg 解析的 SVG 文档，并应用颜色与线宽 */
    private fun buildDocument(
        source: String,
        targetStroke: Float,
        baseStroke: Float,
        colorHex: String,
        normalize: Boolean,
        clearMask: Boolean = false,
        clearWidth: Float = 0f,
    ): String {
        val input = source.trim().removePrefix("\uFEFF")
            .replace(Regex("""<\?xml[^>]*\?>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<!DOCTYPE\s+svg\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")

        val hasSvgRoot = svgOpenTagRegex.containsMatchIn(input)
        val doc = if (hasSvgRoot) {
            // 完整 SVG 尊重用户自己的 viewBox 与构图（含 text / transform / 注释）
            input
        } else {
            val paintAttr = if (clearMask) {
                "fill=\"none\" stroke=\"$colorHex\" stroke-width=\"${"%.3f".format(clearWidth.coerceAtLeast(0.05f))}\""
            } else {
                "fill=\"$colorHex\" stroke=\"none\""
            }
            barePathSvg(input, paintAttr, normalize)
        }

        // 腐蚀蒙版按实际缩减量绘制，不参与全局等比缩放
        val ratio = if (clearMask) 1f else (targetStroke / baseStroke).coerceIn(0.2f, 3f)
        // 统一着色：保留 none / transparent，其余颜色替换为当前 tint（或黑色供 ColorFilter 着色）
        var out = colorAttrRegex.replace(doc) { m ->
            val value = m.groupValues[2].trim()
            if (value.equals("none", true) || value.equals("transparent", true) || value.startsWith("url(")) {
                m.value
            } else {
                "${m.groupValues[1]}=\"$colorHex\""
            }
        }
        // 等比缩放所有 stroke-width
        out = strokeWidthAttrRegex.replace(out) { m ->
            val match = numberRegex.find(m.groupValues[2].trim()) ?: return@replace m.value
            val num = match.groupValues[1].toFloatOrNull() ?: return@replace m.value
            val unit = match.groupValues[2].trim()
            val scaled = (num * ratio).coerceIn(0.05f, 12f)
            "${m.groupValues[1]}=\"${"%.3f".format(scaled)}$unit\""
        }

        if (hasSvgRoot && !strokeWidthAttrRegex.containsMatchIn(out)) {
            // 纯填充型 SVG：通过根元素继承注入描边，实现保形加粗或变细腐蚀蒙版
            val delta = (targetStroke - baseStroke) / 2f
            val width = if (clearMask) maxOf(0.05f, -delta * 2f) else maxOf(0f, delta * 2f)
            if (width > 0.01f) {
                out = svgOpenTagRegex.replace(out) { m ->
                    val tag = m.value.replace(
                        Regex("""\s(stroke|stroke-width|stroke-linecap|stroke-linejoin)\s*=\s*["'][^"']*["']""", RegexOption.IGNORE_CASE),
                        "",
                    )
                    val inject = " stroke=\"$colorHex\" stroke-width=\"${"%.3f".format(width)}\"" +
                        " stroke-linecap=\"round\" stroke-linejoin=\"round\""
                    if (tag.endsWith("/>")) tag.dropLast(2) + inject + "/>" else tag.dropLast(1) + inject + ">"
                }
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
        clearMask: Boolean = false,
        clearWidth: Float = 0f,
    ): Boolean {
        val key = "${source.hashCode()}#$targetStroke#$baseStroke#$colorHex#$normalize#$clearMask"
        val doc = buildDocument(source, targetStroke, baseStroke, colorHex, normalize, clearMask, clearWidth)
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
     * @param normalize 裸 path 是否按 18.2 包围盒归一化（与图标库既有视觉尺寸一致）
     * @param colorArgb 目标着色；外部若再套 ColorFilter.tint，可传 Color.Black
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
            return renderSvg(canvas, source, targetStroke, baseStroke, colorHex, sizePx, normalize)
        }

        // 纯填充型图标变细：离屏渲染填充体 + CLEAR 腐蚀蒙版
        val width = sizePx.toInt().coerceAtLeast(1)
        val body = Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888)
        val mask = Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888)
        return runCatching {
            val bodyCanvas = Canvas(body)
            val maskCanvas = Canvas(mask)
            val okBody = renderSvg(bodyCanvas, source, targetStroke, baseStroke, colorHex, sizePx, normalize)
            val okMask = renderSvg(
                maskCanvas, source, targetStroke, baseStroke, colorHex, sizePx, normalize,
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
