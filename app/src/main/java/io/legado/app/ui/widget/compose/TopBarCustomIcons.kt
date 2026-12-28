package io.legado.app.ui.widget.compose

import android.content.Context
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import io.legado.app.R
import splitties.init.appCtx

/**
 * 顶栏自定义图标组件（代码统一控制外形与线条粗细）。
 *
 * 首页 / 发现页 / 订阅源正文顶栏的按钮外形统一由本对象维护：
 * - 修改 [strokeWidth] 一处即可统一调整所有顶栏图标的描边粗细；
 * - 修改 [TopBarIconKind] 中的 pathData 即可统一调整按钮外形；
 * - 首页与发现页顶栏「更多」菜单提供「自定义组件」开关，关闭时回退到 drawable 资源。
 */
object TopBarCustomIcons {
    private const val PREF_NAME = "topbar_custom_icons"
    private const val PREF_ENABLED = "enabled"

    /** 统一线条粗细（dp），改这一处即可全局调整所有自定义顶栏图标 */
    var strokeWidth: Float = 1.5f

    /** 统一图标尺寸（dp） */
    val iconSize: Dp = 24.dp

    private val prefs get() = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    var enabled: Boolean by mutableStateOf(prefs.getBoolean(PREF_ENABLED, true))
        private set

    fun updateEnabled(value: Boolean) {
        enabled = value
        prefs.edit().putBoolean(PREF_ENABLED, value).apply()
    }

    fun toggle() = updateEnabled(!enabled)
}

/** 顶栏图标类型：集中声明 pathData（24×24 viewport）与回退 drawable */
enum class TopBarIconKind(
    @DrawableRes val fallbackRes: Int,
    val strokePaths: List<String> = emptyList(),
    val fillPaths: List<String> = emptyList(),
) {
    SOURCE_MANAGE(
        R.drawable.ic_topbar_source_manage,
        strokePaths = listOf(
            "M12,6.5C10.2,5.2 7.8,4.6 4.5,4.8V17.2C7.8,17 10.2,17.6 12,18.9C13.8,17.6 16.2,17 19.5,17.2V4.8C16.2,4.6 13.8,5.2 12,6.5ZM12,6.5V18.9",
        ),
    ),
    IMPORT(
        R.drawable.ic_topbar_import,
        strokePaths = listOf(
            "M2,9V2H21V22H13",
            "M2,17H11M7,13.5L11,17L7,20.5",
        ),
    ),
    SEARCH(
        R.drawable.ic_topbar_search,
        strokePaths = listOf(
            "M9,1.5a7.5,7.5 0,1 1,0 15a7.5,7.5 0,1 1,0 -15M14.5,14.5L21,21",
        ),
    ),
    REFRESH(
        R.drawable.ic_topbar_refresh,
        strokePaths = listOf("M11,2.5A9.5,9.5 0 1 0,19.5,19.5"),
        fillPaths = listOf("M16.5,9L18.5,7H21.5V10.5H16.5Z"),
    ),
    TUNE(
        R.drawable.ic_topbar_tune,
        strokePaths = listOf(
            "M2,4H13M19,4H22M16,1V7",
            "M2,12H4.5M9,12H22M6.5,9V15",
            "M2,19.5H9.5M14.5,19.5H22M12,16.5V22.5",
        ),
    ),
    STAR(
        R.drawable.ic_star_border,
        strokePaths = listOf(
            "M12,3.2L14.9,9.1L21.4,10.0L16.7,14.6L17.8,21.1L12,18.0L6.2,21.1L7.3,14.6L2.6,10.0L9.1,9.1Z",
        ),
    ),
    STAR_FILLED(
        R.drawable.ic_topbar_star_filled,
        fillPaths = listOf(
            "M12,3.2L14.9,9.1L21.4,10.0L16.7,14.6L17.8,21.1L12,18.0L6.2,21.1L7.3,14.6L2.6,10.0L9.1,9.1Z",
        ),
    ),
    PERSON(
        R.drawable.ic_topbar_person,
        strokePaths = listOf(
            "M12,6.8m-4,0a4,4 0,1 1,8 0a4,4 0,1 1,-8 0",
            "M5,21V17.5A4.5,4.5 0 0 1,9.5 13H14.5A4.5,4.5 0 0 1,19 17.5V21",
        ),
    ),
    SHARE(
        R.drawable.ic_topbar_share,
        strokePaths = listOf(
            "M18,8.5m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M6,12m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M18,15.5m-2.5,0a2.5,2.5 0,1 1,5 0a2.5,2.5 0,1 1,-5 0M8.2,10.8L15.8,7.2M8.2,13.2L15.8,16.8",
        ),
    ),
    VOLUME_UP(
        R.drawable.ic_topbar_volume_up,
        strokePaths = listOf(
            "M4,9.5h3.5L12,5.5v13l-4.5,-4H4z",
            "M15.5,9a4.2,4.2 0,0 1,0 6M18,6.5a7.7,7.7 0,0 1,0 11",
        ),
    ),
    ARROW_BACK(
        R.drawable.ic_topbar_arrow_back,
        strokePaths = listOf("M20,12H5m0,0l6,-6m-6,6l6,6"),
    ),
    ARROW_DROP(
        R.drawable.ic_topbar_arrow_drop,
        fillPaths = listOf("M7,10l5,5 5,-5z"),
    ),
    MORE(
        R.drawable.ic_topbar_more,
        fillPaths = listOf(
            "M12,5.5m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0",
            "M12,12m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0",
            "M12,18.5m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0",
        ),
    ),
}

/** 顶栏图标：启用自定义组件时按 [TopBarCustomIcons.strokeWidth] 统一绘制，否则回退 drawable */
@Composable
fun TopBarIcon(
    kind: TopBarIconKind,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    if (!TopBarCustomIcons.enabled) {
        Icon(
            painter = painterResource(kind.fallbackRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier,
        )
        return
    }
    val strokePx = with(LocalDensity.current) { TopBarCustomIcons.strokeWidth.dp.toPx() }
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Canvas(modifier = semanticsModifier) {
        val scale = size.width / 24f
        fun buildPath(pathData: String): AndroidPath {
            val raw = PathParser.createPathFromPathData(pathData)
            return AndroidPath().apply {
                addPath(raw)
                transform(Matrix().apply { setScale(scale, scale) })
            }
        }
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = tint.toArgb()
                strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = tint.toArgb()
            }
            kind.strokePaths.forEach { native.drawPath(buildPath(it), strokePaint) }
            kind.fillPaths.forEach { native.drawPath(buildPath(it), fillPaint) }
        }
    }
}
