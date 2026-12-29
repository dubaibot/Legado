package io.legado.app.ui.rss.read

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.help.config.TopBarConfig
import io.legado.app.ui.widget.compose.TopBarCustomIcons
import io.legado.app.ui.widget.compose.TopBarIcon
import io.legado.app.ui.widget.compose.TopBarIconKind
import io.legado.app.ui.widget.compose.TopBarIconScope
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.theme.pageTopBarColors

@Composable
fun RssDiscoverTopBar(
    sourceName: String,
    loginVisible: Boolean,
    onPickSource: () -> Unit,
    onFavorite: () -> Unit,
    onLogin: () -> Unit,
    onMenuItem: (Int) -> Unit,
    menuItems: List<Pair<Int, String>>,
    favoriteVisible: Boolean = true,
    favoriteActive: Boolean = false,
    onSearch: (() -> Unit)? = null,
    /** 非空时在顶栏显示刷新按钮（经典刷新样式） */
    onRefresh: (() -> Unit)? = null,
    /** 非空时在顶栏最左侧显示返回按钮（与发现页订阅源顶栏一致） */
    onBack: (() -> Unit)? = null,
) {
    val iconSize = TopBarCustomIcons.iconSize.dp
    val actionContainerSize = maxOf(TopBarConfig.actionContainerSize(LocalContext.current), TopBarCustomIcons.iconSize + 8f).dp
    var showMore by remember { mutableStateOf(false) }
    val colors = pageTopBarColors()
    Box(
        modifier = Modifier
            .pageTopBarBackground(colors)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(actionContainerSize)) {
                    TopBarIcon(
                        kind = TopBarIconKind.ARROW_BACK,
                        contentDescription = "返回",
                        modifier = Modifier.size(iconSize),
                        tint = colors.contentColor,
                        scope = TopBarIconScope.DISCOVER,
                    )
                }
            }
            Row(
                modifier = Modifier.weight(1f).clickable(onClick = onPickSource)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = sourceName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                TopBarIcon(
                    kind = TopBarIconKind.ARROW_DROP,
                    contentDescription = "切换源",
                    modifier = Modifier.size(20.dp),
                    tint = colors.contentColor,
                    scope = TopBarIconScope.DISCOVER,
                )
            }
            if (onRefresh != null) {
                IconButton(onClick = onRefresh, modifier = Modifier.size(actionContainerSize)) {
                    TopBarIcon(
                        kind = TopBarIconKind.REFRESH,
                        contentDescription = "刷新",
                        modifier = Modifier.size(iconSize),
                        tint = colors.contentColor,
                        scope = TopBarIconScope.DISCOVER,
                    )
                }
            }
            if (onSearch != null) {
                IconButton(onClick = onSearch, modifier = Modifier.size(actionContainerSize)) {
                    TopBarIcon(
                        kind = TopBarIconKind.SEARCH,
                        contentDescription = "搜索",
                        modifier = Modifier.size(iconSize),
                        tint = colors.contentColor,
                        scope = TopBarIconScope.DISCOVER,
                    )
                }
            }
            if (loginVisible) {
                IconButton(onClick = onLogin, modifier = Modifier.size(actionContainerSize)) {
                    TopBarIcon(
                        kind = TopBarIconKind.PERSON,
                        contentDescription = "登录",
                        modifier = Modifier.size(iconSize),
                        tint = colors.contentColor,
                        scope = TopBarIconScope.DISCOVER,
                    )
                }
            }
            if (favoriteVisible) {
                IconButton(onClick = onFavorite, modifier = Modifier.size(actionContainerSize)) {
                    TopBarIcon(
                        kind = if (favoriteActive) TopBarIconKind.STAR_FILLED else TopBarIconKind.STAR,
                        contentDescription = "收藏",
                        modifier = Modifier.size(iconSize),
                        tint = colors.contentColor,
                        scope = TopBarIconScope.DISCOVER,
                    )
                }
            }
            Box {
                IconButton(onClick = { showMore = true }, modifier = Modifier.size(actionContainerSize)) {
                    TopBarIcon(
                        kind = TopBarIconKind.MORE,
                        contentDescription = "更多",
                        modifier = Modifier.size(iconSize),
                        tint = colors.contentColor,
                        scope = TopBarIconScope.DISCOVER,
                    )
                }
                DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                    menuItems.forEach { (id, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            showMore = false
                            onMenuItem(id)
                        })
                    }
                }
            }
        }
    }
}
