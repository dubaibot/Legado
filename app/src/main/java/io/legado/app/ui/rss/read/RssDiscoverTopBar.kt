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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.theme.pageTopBarBackground
import io.legado.app.ui.theme.pageTopBarColors

@Composable
fun RssDiscoverTopBar(
    sourceName: String,
    loginVisible: Boolean,
    onBack: () -> Unit,
    onPickSource: () -> Unit,
    onRefresh: () -> Unit,
    onFavorite: () -> Unit,
    onLogin: () -> Unit,
    onMenuItem: (Int) -> Unit,
    menuItems: List<Pair<Int, String>>,
    favoriteVisible: Boolean = true,
    favoriteActive: Boolean = false,
    onSearch: (() -> Unit)? = null,
) {
    var showMore by remember { mutableStateOf(false) }
    val colors = pageTopBarColors()
    Box(
        modifier = Modifier
            .pageTopBarBackground(colors)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = colors.contentColor)
            }
            Row(
                modifier = Modifier.weight(1f).clickable(onClick = onPickSource)
                    .padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (sourceName.length > 10) sourceName.take(10) + "..." else sourceName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    Icons.Default.KeyboardArrowDown, "切换源",
                    Modifier.size(18.dp), tint = colors.contentColor,
                )
            }
            if (loginVisible) {
                IconButton(onClick = onLogin) {
                    Icon(
                        painter = painterResource(R.drawable.ic_login_person_bold),
                        contentDescription = "登录",
                        modifier = Modifier.size(20.dp),
                        tint = colors.contentColor,
                    )
                }
            }
            if (onSearch != null) {
                IconButton(onClick = onSearch) {
                    Icon(Icons.Default.Search, "搜索", tint = colors.contentColor)
                }
            }
            IconButton(onClick = onRefresh) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh_black_24dp),
                    contentDescription = "刷新",
                    modifier = Modifier.size(20.dp),
                    tint = colors.contentColor,
                )
            }
            if (favoriteVisible) {
                IconButton(onClick = onFavorite) {
                    Icon(
                        painter = painterResource(
                            if (favoriteActive) R.drawable.ic_star else R.drawable.ic_star_border
                        ),
                        contentDescription = "收藏",
                        modifier = Modifier.size(20.dp),
                        tint = colors.contentColor,
                    )
                }
            }
            Box {
                IconButton(onClick = { showMore = true }) {
                    Icon(Icons.Default.MoreVert, "更多", tint = colors.contentColor)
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
