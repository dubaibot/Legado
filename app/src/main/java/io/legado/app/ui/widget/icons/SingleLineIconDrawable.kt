package io.legado.app.ui.widget.icons

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PorterDuff
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import java.util.WeakHashMap
import kotlin.math.roundToInt
import splitties.init.appCtx

/**
 * 三页统一的单线图标 Drawable：供播放页 XML 控件使用。
 *
 * 与首页 / 发现页共用 [AppIcons] 的 path 覆盖、[AppIcons.iconSize]、[AppIcons.strokeWidth]
 * 以及 [SvgIconRenderer] 同一套渲染，因此大小、线条、自定义 path 在三页表现一致。
 */
class SingleLineIconDrawable(private val iconId: String) : Drawable() {

    private companion object {
        const val DEFAULT_TINT = 0xFFFFFFFF.toInt()
    }

    private var tintArgb: Int = DEFAULT_TINT
    private var currentRevision: Int = -1
    private var cachedSource: String? = null
    private var cachedBaseStroke: Float = SingleLineIcons.BASE_STROKE_DP
    private var intrinsicPx: Int = sizePx(AppIcons.iconSize)

    /** 图标固有尺寸随「大小」设置变化时回调，宿主控件需据此重新排布 */
    var onIntrinsicChanged: (() -> Unit)? = null

    private fun sizePx(dp: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp,
        appCtx.resources.displayMetrics,
    ).roundToInt()

    /** 读取最新的 path / 基准线宽 / 尺寸；[notify] 为 true 且尺寸变化时通知宿主 */
    private fun refresh(notify: Boolean) {
        val revision = AppIcons.revision
        if (revision == currentRevision) return
        currentRevision = revision
        val spec = AppIcons.spec(iconId)
        cachedSource = SingleLineIcons.extraPath(iconId)
            ?: spec?.path
            ?: SingleLineIcons.path(iconId)
        cachedBaseStroke = (spec?.baseStroke ?: SingleLineIcons.BASE_STROKE_DP)
            .coerceIn(AppIcons.MIN_STROKE_DP, AppIcons.MAX_STROKE_DP)
        val newSize = sizePx(AppIcons.iconSize)
        if (newSize != intrinsicPx) {
            intrinsicPx = newSize
            if (notify) onIntrinsicChanged?.invoke()
        }
    }

    override fun draw(canvas: Canvas) {
        refresh(notify = true)
        val source = cachedSource ?: return
        val b = bounds
        val size = minOf(b.width(), b.height()).toFloat()
        if (size <= 0f) return
        canvas.save()
        canvas.translate(b.exactCenterX() - size / 2f, b.exactCenterY() - size / 2f)
        SvgIconRenderer.draw(
            canvas = canvas,
            source = source,
            targetStroke = AppIcons.strokeFor(iconId),
            baseStroke = cachedBaseStroke,
            colorArgb = tintArgb,
            sizePx = size,
            filled = false,
            normalize = true,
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

    /**
     * Android 7.0+ 的 ImageView 通过 setTintList 应用 app:tint / imageTintList，
     * 且基类 setTint 会反向委托给本方法，因此必须在这里同步颜色，否则图标会回退成默认白色。
     */
    override fun setTintList(tint: ColorStateList?) {
        setTint(tint?.defaultColor ?: DEFAULT_TINT)
    }

    override fun setTintMode(tintMode: PorterDuff.Mode?) = Unit

    override fun getIntrinsicWidth(): Int {
        refresh(notify = false)
        return intrinsicPx
    }

    override fun getIntrinsicHeight(): Int {
        refresh(notify = false)
        return intrinsicPx
    }
}

/** 首次绑定时各控件的原始左内边距，图标放大时以内边距让位，但不超过原值 */
private val originalPadding = WeakHashMap<View, Int>()

/** 已挂接布局监听的控件，避免重复添加 */
private val layoutHooked = WeakHashMap<View, Boolean>()

/** 统一入口：把播放页控件绑定到指定单线图标（状态切换也走这里） */
fun setSingleLineIcon(view: View, iconId: String) = bind(view, iconId)

/**
 * 将 XML 中标记 android:tag="single_line:ic_xxx" 的播放页控件
 * 绑定到统一的单线 SVG Drawable，幂等可重复调用。
 */
fun applySingleLineIcons(root: View) {
    fun walk(v: View) {
        val tag = v.tag as? String
        if (tag != null && tag.startsWith("single_line:")) {
            val id = tag.substringAfter("single_line:")
            if (id in SingleLineIcons.PLAYER_ALL_IDS && v is ImageView) {
                bind(v, id)
            } else if (id in SingleLineIcons.PLAYER_ALL_IDS && v is TextView) {
                bind(v, id)
            }
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
    }
    walk(root)
}

private fun bind(view: View, iconId: String) {
    if (iconId !in SingleLineIcons.PLAYER_ALL_IDS) return
    view.tag = "single_line:$iconId"
    val drawable = SingleLineIconDrawable(iconId)
    when (view) {
        is ImageView -> {
            originalPadding.putIfAbsent(view, view.paddingLeft)
            // 未指定缩放方式的控件默认 fitCenter，会把图标拉伸填满控件并放大线宽，统一为原尺寸居中
            if (view.scaleType != ImageView.ScaleType.CENTER_INSIDE) {
                view.scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
            drawable.onIntrinsicChanged = { view.post { relayoutImage(view, drawable) } }
            view.setImageDrawable(drawable)
            // 立即应用宿主已有的着色（如播放详情页底部三个黑色图标），不依赖系统对 setTintList 的调用时机
            view.imageTintList?.defaultColor?.let { drawable.setTint(it) }
            fitImagePadding(view, drawable)
            if (layoutHooked.put(view, true) == null) {
                view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    (v as? ImageView)?.drawable?.let { fitImagePadding(v, it) }
                }
            }
        }
        is TextView -> {
            originalPadding.putIfAbsent(view, view.paddingLeft)
            val d = view.compoundDrawables
            view.setCompoundDrawables(d[0], drawable, d[2], d[3])
            applyCompoundBounds(view, drawable)
            drawable.onIntrinsicChanged = { view.post { applyCompoundBounds(view, drawable) } }
            if (layoutHooked.put(view, true) == null) {
                view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    (v as? TextView)?.let {
                        (it.compoundDrawables[1] as? SingleLineIconDrawable)?.let { icon ->
                            applyCompoundBounds(it, icon)
                        }
                    }
                }
            }
        }
    }
}

private fun relayoutImage(view: ImageView, drawable: Drawable) {
    if (view.drawable !== drawable) return
    // 重新设置才会让 ImageView 按新的固有尺寸重算 bounds
    view.setImageDrawable(null)
    view.setImageDrawable(drawable)
    fitImagePadding(view, drawable)
}

/** 图标大于控件可用区域时缩小内边距为其让位，使「大小」设置在播放页生效 */
private fun fitImagePadding(view: ImageView, drawable: Drawable) {
    val width = view.width
    if (width <= 0) return
    val base = originalPadding[view] ?: view.paddingLeft
    val need = ((width - drawable.intrinsicWidth) / 2).coerceAtLeast(0)
    val pad = minOf(base, need)
    if (view.paddingLeft != pad) view.setPadding(pad, pad, pad, pad)
}

private fun applyCompoundBounds(view: TextView, drawable: Drawable) {
    val size = drawable.intrinsicWidth
    // 与 ImageView 的 fitImagePadding 保持同一口径：图标变大时缩小内边距让位
    val height = view.height
    if (height > 0 && size > 0 && view.paddingLeft > 0) {
        val base = originalPadding[view] ?: view.paddingLeft
        val need = ((height - size) / 2).coerceAtLeast(0)
        val pad = minOf(base, need)
        if (view.paddingLeft != pad) view.setPadding(pad, pad, pad, pad)
    }
    drawable.setBounds(0, 0, size, size)
    view.invalidate()
}
