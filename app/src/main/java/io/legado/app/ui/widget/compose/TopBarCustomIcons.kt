package io.legado.app.ui.widget.compose

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import io.legado.app.R
import io.legado.app.ui.widget.icons.AppIcons

/**
 * 顶栏按钮图标的「一套」规格配置。
 *
 * 字段与图标管理页使用的 JSON 结构保持一致：
 * ```json
 * {
 *   "order": 1, "id": "back", "name_zh": "返回", "name_en": "Back",
 *   "group": "top", "group_label": "顶部栏", "element_id": null,
 *   "viewBox": "0 0 24 24", "path": "...", "fill": "#fff",
 *   "stroke": null, "stroke_width": null, "source": "..."
 * }
 * ```
 * - [fill] 非空且 [stroke] 为空时 [path] 作为填充路径；否则作为描边路径。
 * - [strokeWidth] 为 null 时继承全局统一 [TopBarCustomIcons.strokeWidth]。
 */
data class TopBarIconSpec(
    val order: Int = 0,
    val id: String,
    val nameZh: String,
    val nameEn: String,
    val group: String = "top",
    val groupLabel: String = "顶部栏",
    val elementId: String? = null,
    val viewBox: String = "0 0 24 24",
    val path: String = "",
    val fill: String? = null,
    val stroke: String? = null,
    val strokeWidth: Float? = null,
    val source: String? = null,
) {
    val isFill: Boolean get() = fill != null && stroke == null
}

enum class TopBarIconScope(val key: String, val title: String) {
    HOME("home", "首页"),
    DISCOVER("discover", "发现页"),
}

/**
 * 顶栏图标唯一配置源。
 *
 * 首页 / 发现页 / 订阅正文顶栏共用一套 [iconSize] 与 [strokeWidth]，
 * 所有图标按发现页「登录」图标的包围盒（[BASE_SPAN]）等比归一化，
 * 不再为单个图标单独设置尺寸或粗细。「图标管理」页负责修改并持久化本配置。
 */
object TopBarCustomIcons {
    /** 以发现页登录图标的 18.2/24 包围盒为基准：所有图标等比归一到此尺寸并居中 */
    const val BASE_SPAN: Float = AppIcons.BASE_SPAN

    val enabled: Boolean get() = true
    val iconSize: Float get() = AppIcons.iconSize
    val strokeWidth: Float get() = AppIcons.strokeWidth
    val revision: Int get() = AppIcons.revision

    fun specs(scope: TopBarIconScope): List<TopBarIconSpec> = defaultSpecs(scope)

    fun spec(scope: TopBarIconScope, id: String): TopBarIconSpec? =
        specs(scope).firstOrNull { it.id == id }

    fun findKind(id: String): TopBarIconKind? =
        TopBarIconKind.entries.firstOrNull { it.id == id }

    fun updateEnabled(value: Boolean) = Unit
    fun toggle() = Unit

    fun save(
        scope: TopBarIconScope,
        specs: List<TopBarIconSpec>,
        iconSize: Float,
        strokeWidth: Float,
        enabled: Boolean = this.enabled,
    ) {
        val overrides = specs.mapNotNull { spec ->
            val appId = TopBarIconKind.entries.firstOrNull { it.id == spec.id }?.appIconId()
                ?: return@mapNotNull null
            AppIcons.spec(appId)?.copy(
                nameZh = spec.nameZh,
                nameEn = spec.nameEn,
                path = spec.path,
                isFill = spec.isFill,
            )
        }
        AppIcons.saveSettings(iconSize, strokeWidth, overrides)
    }

    fun reset(scope: TopBarIconScope? = null) = AppIcons.resetAll()

    fun defaultSpecs(scope: TopBarIconScope): List<TopBarIconSpec> {
        val kinds = when (scope) {
            TopBarIconScope.HOME -> listOf(
                TopBarIconKind.SOURCE_MANAGE,
                TopBarIconKind.SEARCH,
                TopBarIconKind.THEME_NIGHT,
                TopBarIconKind.IMPORT,
                TopBarIconKind.MORE,
            )
            TopBarIconScope.DISCOVER -> listOf(
                TopBarIconKind.ARROW_BACK,
                TopBarIconKind.ARROW_DROP,
                TopBarIconKind.REFRESH,
                TopBarIconKind.SEARCH,
                TopBarIconKind.PERSON,
                TopBarIconKind.STAR,
                TopBarIconKind.STAR_FILLED,
                TopBarIconKind.TUNE,
                TopBarIconKind.MORE,
            )
        }
        return kinds.mapIndexed { index, kind -> kind.toSpec(index + 1) }
    }
}

/** 顶栏图标类型：集中声明唯一一套默认外形路径与回退 drawable（24×24 viewport） */
enum class TopBarIconKind(
    val id: String,
    val nameZh: String,
    val nameEn: String,
    @DrawableRes val fallbackRes: Int,
    val defaultPath: String,
    val defaultFill: String? = null,
    val defaultStroke: String? = null,
    val normalize: Boolean = true,
) {
    SOURCE_MANAGE(
        "source_manage", "源管理", "Source Manage", R.drawable.ic_topbar_source_manage,
        defaultPath = "M12,6.5C10.2,5.2 7.8,4.6 4.5,4.8V17.2C7.8,17 10.2,17.6 12,18.9C13.8,17.6 16.2,17 19.5,17.2V4.8C16.2,4.6 13.8,5.2 12,6.5ZM12,6.5V18.9",
        defaultStroke = "#fff",
    ),
    SEARCH(
        "search", "搜索", "Search", R.drawable.ic_topbar_search,
        defaultPath = "M9,1.5a7.5,7.5 0,1 1,0 15a7.5,7.5 0,1 1,0 -15M14.5,14.5L21,21",
        defaultStroke = "#fff",
    ),
    THEME_NIGHT(
        "theme_night", "夜间模式", "Night Mode", R.drawable.ic_moon,
        defaultPath = "M20,14.5A8.5,8.5 0 0 1,9.5,4A8.5,8.5 0 1 0,20,14.5Z",
        defaultStroke = "#fff",
    ),
    THEME_DAY(
        "theme_day", "日间模式", "Day Mode", R.drawable.ic_daytime,
        defaultPath = "M12,7a5,5 0 1 1,0 10a5,5 0 1 1,0 -10M12,2v2M12,20v2M2,12h2M20,12h2M4.9,4.9l1.4,1.4M17.7,17.7l1.4,1.4M19.1,4.9l-1.4,1.4M6.3,17.7l-1.4,1.4",
        defaultStroke = "#fff",
    ),
    IMPORT(
        "import", "导入", "Import", R.drawable.ic_topbar_import,
        defaultPath = "M2,9V2H21V22H13M2,17H11M7,13.5L11,17L7,20.5",
        defaultStroke = "#fff",
    ),
    REFRESH(
        "refresh", "刷新", "Refresh", R.drawable.ic_topbar_refresh,
        defaultPath = "M19.5,12a7.5,7.5 0 1,1-2.2-5.3M20,3.5v4.5h-4.5",
        defaultStroke = "#fff",
    ),
    PERSON(
        "person", "登录", "Login", R.drawable.ic_topbar_person,
        defaultPath = "M12,6.8m-4,0a4,4 0,1 1,8 0a4,4 0,1 1,-8 0M5,21V17.5A4.5,4.5 0 0 1,9.5 13H14.5A4.5,4.5 0 0 1,19 17.5V21",
        defaultStroke = "#fff",
    ),
    TUNE(
        "tune", "筛选设置", "Filter Settings", R.drawable.ic_topbar_tune,
        defaultPath = "M2,4H13M19,4H22M16,1V7M2,12H4.5M9,12H22M6.5,9V15M2,19.5H9.5M14.5,19.5H22M12,16.5V22.5",
        defaultStroke = "#fff",
    ),
    STAR(
        "star", "收藏", "Favorite", R.drawable.ic_star_border,
        defaultPath = "M12,3.2L14.9,9.1L21.4,10.0L16.7,14.6L17.8,21.1L12,18.0L6.2,21.1L7.3,14.6L2.6,10.0L9.1,9.1Z",
        defaultStroke = "#fff",
    ),
    STAR_FILLED(
        "star_filled", "已收藏", "Favorited", R.drawable.ic_topbar_star_filled,
        defaultPath = "M12,3.2L14.9,9.1L21.4,10.0L16.7,14.6L17.8,21.1L12,18.0L6.2,21.1L7.3,14.6L2.6,10.0L9.1,9.1Z",
        defaultFill = "#fff",
    ),
    SHARE(
        "share", "分享", "Share", R.drawable.ic_topbar_share,
        defaultPath = "M18,8.5m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M6,12m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M18,15.5m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M8.2,10.8L15.8,7.2M8.2,13.2L15.8,16.8",
        defaultStroke = "#fff",
    ),
    VOLUME_UP(
        "volume_up", "朗读", "Read Aloud", R.drawable.ic_topbar_volume_up,
        defaultPath = "M4,9.5h3.5L12,5.5v13l-4.5,-4H4zM15.5,9a4.2,4.2 0,0 1,0 6M18,6.5a7.7,7.7 0,0 1,0 11",
        defaultStroke = "#fff",
    ),
    ARROW_BACK(
        "back", "返回", "Back", R.drawable.ic_topbar_arrow_back,
        defaultPath = "M20,12H5m0,0l6,-6m-6,6l6,6",
        defaultStroke = "#fff",
    ),
    ARROW_DROP(
        "arrow_drop", "切换源", "Switch Source", R.drawable.ic_topbar_arrow_drop,
        defaultPath = "M7,10l5,5 5,-5z",
        defaultFill = "#fff",
        normalize = false,
    ),
    MORE(
        "more", "更多", "More", R.drawable.ic_topbar_more,
        defaultPath = "M12,5.5m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0M12,12m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0M12,18.5m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0",
        defaultFill = "#fff",
    ),
}

fun TopBarIconKind.appIconId(): String = when (this) {
    TopBarIconKind.SOURCE_MANAGE -> "ic_cfg_source"
    TopBarIconKind.SEARCH -> "ic_topbar_search"
    TopBarIconKind.THEME_NIGHT -> "ic_moon"
    TopBarIconKind.THEME_DAY -> "ic_daytime"
    TopBarIconKind.IMPORT -> "ic_import"
    TopBarIconKind.REFRESH -> "ic_topbar_refresh"
    TopBarIconKind.PERSON -> "ic_topbar_person"
    TopBarIconKind.TUNE -> "ic_topbar_tune"
    TopBarIconKind.STAR -> "ic_star_border"
    TopBarIconKind.STAR_FILLED -> "ic_topbar_star_filled"
    TopBarIconKind.SHARE -> "ic_topbar_share"
    TopBarIconKind.VOLUME_UP -> "ic_topbar_volume_up"
    TopBarIconKind.ARROW_BACK -> "ic_topbar_arrow_back"
    TopBarIconKind.ARROW_DROP -> "ic_topbar_arrow_drop"
    TopBarIconKind.MORE -> "ic_topbar_more"
}

fun TopBarIconKind.toSpec(order: Int): TopBarIconSpec {
    val appSpec = AppIcons.spec(appIconId())
    return TopBarIconSpec(
        order = order,
        id = id,
        nameZh = appSpec?.nameZh ?: nameZh,
        nameEn = appSpec?.nameEn ?: nameEn,
        group = "top",
        groupLabel = "顶部栏",
        elementId = null,
        viewBox = "0 0 24 24",
        path = appSpec?.path ?: defaultPath,
        fill = if (appSpec?.isFill == true) "#fff" else null,
        stroke = if (appSpec?.isFill == true) null else "#fff",
        strokeWidth = null,
        source = "AppIcons",
    )
}

/**
 * 按登录图标基准归一化 path，使所有按钮视觉大小完全一致。
 * 还原「自定义组件」时期的绘制方式：由 spec.isFill 决定填入填充路径还是描边路径。
 */
internal fun buildNormalizedPaths(
    spec: TopBarIconSpec,
    doNormalize: Boolean,
): Pair<AndroidPath, AndroidPath> {
    val strokePath = AndroidPath()
    val fillPath = AndroidPath()
    val raw = spec.path.trim()
    val pathData = if (raw.startsWith("<")) {
        SVG_PATH_REGEX.findAll(raw).joinToString(" ") { it.groupValues[1] }
    } else {
        raw
    }
    val parsed = runCatching { PathParser.createPathFromPathData(pathData) }.getOrNull()
    if (parsed != null) {
        if (spec.isFill) fillPath.addPath(parsed) else strokePath.addPath(parsed)
    }
    if (!doNormalize) return strokePath to fillPath

    val bounds = RectF()
    val check = RectF()
    strokePath.computeBounds(check, false)
    bounds.union(check)
    fillPath.computeBounds(check, false)
    bounds.union(check)
    val span = maxOf(bounds.width(), bounds.height())
    if (span <= 0f) return strokePath to fillPath

    val scale = TopBarCustomIcons.BASE_SPAN / span
    val tx = 12f - bounds.centerX() * scale
    val ty = 12f - bounds.centerY() * scale
    val matrix = Matrix().apply {
        setScale(scale, scale)
        postTranslate(tx, ty)
    }
    val normalizedStroke = AndroidPath().apply { addPath(strokePath); transform(matrix) }
    val normalizedFill = AndroidPath().apply { addPath(fillPath); transform(matrix) }
    return normalizedStroke to normalizedFill
}

private val SVG_PATH_REGEX = Regex(
    """<path\b[^>]*?\bd\s*=\s*["']([^"']+)["']""",
    RegexOption.IGNORE_CASE,
)

/** 顶栏图标：按唯一配置与当前页面 spec 绘制，支持编辑器直接传入草稿 spec 预览 */
@Composable
fun TopBarIcon(
    kind: TopBarIconKind,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
    scope: TopBarIconScope = TopBarIconScope.HOME,
    specOverride: TopBarIconSpec? = null,
    sizeOverride: androidx.compose.ui.unit.Dp? = null,
    strokeOverride: Float? = null,
) {
    // 读取 revision 使编辑保存后所有顶栏自动重组
    val revision = TopBarCustomIcons.revision
    val iconSize = sizeOverride ?: TopBarCustomIcons.iconSize.dp
    val strokeWidth = strokeOverride ?: TopBarCustomIcons.strokeWidth
    val spec = specOverride ?: TopBarCustomIcons.spec(scope, kind.id) ?: kind.toSpec(0)

    if (!TopBarCustomIcons.enabled && specOverride == null) {
        Icon(
            painter = painterResource(kind.fallbackRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
        return
    }
    val strokePx = with(LocalDensity.current) { strokeWidth.dp.toPx() }
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Canvas(modifier = semanticsModifier) {
        val scale = size.width / 24f
        val (strokePath, fillPath) = buildNormalizedPaths(spec, kind.normalize)
        val scaledStroke = AndroidPath().apply {
            addPath(strokePath)
            transform(Matrix().apply { setScale(scale, scale) })
        }
        val scaledFill = AndroidPath().apply {
            addPath(fillPath)
            transform(Matrix().apply { setScale(scale, scale) })
        }
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = tint.toArgb()
                this.strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = tint.toArgb()
            }
            native.drawPath(scaledStroke, strokePaint)
            native.drawPath(scaledFill, fillPaint)
        }
    }
}
