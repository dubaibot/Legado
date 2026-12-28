package io.legado.app.ui.widget.icons

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import splitties.init.appCtx

/**
 * 单线 stroke SVG Drawable：供播放页 XML 控件使用，
 * 与首页 / 发现页共用 [SingleLineIcons] 与 [SvgIconRenderer] 同一套渲染与线宽。
 */
class SingleLineIconDrawable(private val iconId: String) : Drawable() {

    private var tintArgb: Int = 0xFFFFFFFF.toInt()
    private var currentRevision: Int = -1
    private var cachedSource: String? = null

    private val intrinsicPx: Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        AppIcons.DEFAULT_SIZE_DP,
        appCtx.resources.displayMetrics,
    ).toInt()

    override fun draw(canvas: Canvas) {
        val revision = AppIcons.revision
        if (revision != currentRevision) {
            currentRevision = revision
            cachedSource = SingleLineIcons.extraPath(iconId)
                ?: AppIcons.spec(iconId)?.path
                ?: SingleLineIcons.path(iconId)
        }
        val source = cachedSource ?: return
        val b = bounds
        val size = minOf(b.width(), b.height()).toFloat()
        if (size <= 0f) return
        canvas.save()
        canvas.translate(b.exactCenterX() - size / 2f, b.exactCenterY() - size / 2f)
        SvgIconRenderer.draw(
            canvas = canvas,
            source = source,
            targetStroke = AppIcons.strokeWidth,
            baseStroke = SingleLineIcons.BASE_STROKE_DP,
            colorArgb = tintArgb,
            sizePx = size,
            filled = false,
        )
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        tintArgb = (tintArgb and 0x00FFFFFF) or (alpha shl 24)
        invalidateSelf()
    }

    override fun getAlpha(): Int = tintArgb ushr 24

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setTint(color: Int) {
        tintArgb = color
        invalidateSelf()
    }

    override fun getIntrinsicWidth(): Int = intrinsicPx
    override fun getIntrinsicHeight(): Int = intrinsicPx
}

/** 播放页状态切换（播放/暂停、收藏等）使用同一动态单线图标 */
fun setSingleLineIcon(view: ImageView, iconId: String) {
    view.tag = "single_line:$iconId"
    view.setImageDrawable(SingleLineIconDrawable(iconId))
}

/**
 * 将 XML 中标记 android:tag="single_line:ic_player_xxx" 的播放页控件
 * 绑定到统一的单线 SVG Drawable，幂等可重复调用。
 */
fun applySingleLineIcons(root: View) {
    fun walk(v: View) {
        val tag = v.tag as? String
        if (tag != null && tag.startsWith("single_line:")) {
            val id = tag.substringAfter("single_line:")
            if (id in SingleLineIcons.PLAYER_ALL_IDS) {
                val drawable = SingleLineIconDrawable(id)
                when (v) {
                    is ImageView -> v.setImageDrawable(drawable)
                    is TextView -> {
                        val d = v.compoundDrawables
                        v.setCompoundDrawablesWithIntrinsicBounds(d[0], drawable, d[2], d[3])
                    }
                }
            }
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
    }
    walk(root)
}
