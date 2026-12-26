package io.legado.app.ui.widget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.book.search.SearchPill
import io.legado.app.ui.theme.pageContentBackgroundColor
import io.legado.app.ui.widget.components.dialog.AppTagGridDialog

/**
 * 发现页书源 / 订阅源 / py 源共用的分类标签栏。
 * 胶囊外观统一复用 SearchPill（与首页「推荐」榜单 / 推荐分类页一致）；
 * 胶囊超过可用宽度时横向滚动，并在右侧固定显示带背景遮罩的「…」胶囊，
 * 点击弹出网格选择弹窗或走 onExpand。
 *
 * @param onExpand 展开按钮回调；传 null 时使用内置 AppTagGridDialog
 */
@Composable
fun ModernTagBar(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onExpand: (() -> Unit)? = null,
    pickerTitle: String = "选择分类",
    verticalPadding: Dp = 3.dp,
) {
    if (items.isEmpty()) return
    var showPicker by remember { mutableStateOf(false) }
    // 过滤掉纯省略号伪分类，同时保留其在原始列表中的下标，选中与回调仍按原始下标
    val entries = items.mapIndexedNotNull { index, title ->
        if (title.isPseudoEllipsis()) null else index to title.ifBlank { "全部" }
    }
    if (entries.isEmpty()) return
    val selectedVisibleIndex = entries.indexOfFirst { it.first == selectedIndex }
    val displayItems = entries.map { it.second }
    val scrollState = rememberScrollState()

    SubcomposeLayout(
        modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = verticalPadding, end = 4.dp, bottom = verticalPadding)
    ) { constraints ->
        val spacingPx = 8.dp.roundToPx()
        // 第一遍：按无宽度限制测量所有胶囊的固有宽度，判断是否真的溢出可用宽度
        val measuredChips = subcompose("measure_chips") {
            displayItems.forEach { title -> SearchPill(selected = false, title = title) {} }
        }.map { it.measure(Constraints()) }
        val contentWidth = measuredChips.sumOf { it.width } +
            spacingPx * (displayItems.size - 1).coerceAtLeast(0)
        val chipHeightPx = measuredChips.maxOfOrNull { it.height } ?: 0
        val availableWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            constraints.minWidth
        }
        val overflow = contentWidth > availableWidth
        val expandWidth = 42.dp
        val expandGap = 8.dp
        val layoutConstraints = if (constraints.hasBoundedWidth) {
            constraints
        } else {
            Constraints(
                minWidth = availableWidth,
                maxWidth = availableWidth,
                minHeight = constraints.minHeight,
                maxHeight = constraints.maxHeight,
            )
        }

        // 第二遍：按是否溢出组合最终 UI
        val placeables = subcompose("content") {
            val chipHeight = with(LocalDensity.current) { chipHeightPx.toDp() }
            val pageBackground = pageContentBackgroundColor()
            Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    entries.forEachIndexed { visibleIndex, (originalIndex, title) ->
                        SearchPill(visibleIndex == selectedVisibleIndex, title) { onSelect(originalIndex) }
                    }
                    if (overflow) {
                        Spacer(Modifier.width(expandWidth + expandGap))
                    }
                }
                if (overflow) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .height(chipHeight)
                            .background(
                                Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    0.35f to pageBackground,
                                    1f to pageBackground,
                                )
                            )
                            .padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clickable {
                                    if (onExpand != null) onExpand.invoke() else showPicker = true
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "…",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }.map { it.measure(layoutConstraints) }

        layout(availableWidth, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEach { it.place(0, 0) }
        }
    }

    if (showPicker) {
        AppTagGridDialog(
            title = pickerTitle,
            options = displayItems,
            selectedIndex = selectedVisibleIndex,
            onSelect = { index ->
                showPicker = false
                entries.getOrNull(index)?.let { onSelect(it.first) }
            },
            onDismissRequest = { showPicker = false },
        )
    }
}

private fun String.isPseudoEllipsis(): Boolean {
    val trimmed = trim()
    return trimmed.isNotEmpty() && trimmed.all { it == '.' || it == '…' || it == '。' || it == '·' || it == '•' }
}
