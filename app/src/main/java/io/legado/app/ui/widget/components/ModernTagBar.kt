package io.legado.app.ui.widget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.pageSecondaryTextColor

/**
 * 新版发现/订阅共用的横滚胶囊标签条（与 py 首页分类栏样式统一）：
 * 选中项主色填充，非选中项 surfaceVariant 填充，末尾可带展开按钮（选项多时点开网格选择弹窗）。
 *
 * @param items 标签文案
 * @param selectedIndex 选中下标；-1 表示无选中
 * @param onSelect 点击标签回调
 * @param showExpand 是否显示末尾的展开按钮
 * @param onExpand 展开按钮点击回调
 * @param verticalPadding 上下内边距，默认 8.dp；多行标签栏场景可传入更小值收紧间距
 */
@Composable
fun ModernTagBar(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    showExpand: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 8.dp,
) {
    if (items.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(items, key = { index, title -> "${index}_$title" }) { index, title ->
                val selected = index == selectedIndex
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    onClick = { onSelect(index) }
                ) {
                    Text(
                        text = title,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            pageSecondaryTextColor()
                        },
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (showExpand) {
            IconButton(onClick = onExpand, modifier = Modifier.size(32.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_drop_down),
                    contentDescription = stringResource(R.string.expand),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}
