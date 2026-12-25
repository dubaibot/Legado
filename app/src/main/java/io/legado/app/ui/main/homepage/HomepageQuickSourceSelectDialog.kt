package io.legado.app.ui.main.homepage

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.legado.app.R
import io.legado.app.constant.AppPattern
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.lib.theme.titleTextColor
import io.legado.app.lib.theme.view.ThemeCheckBox
import io.legado.app.ui.main.discovery.DiscoverSourceType
import io.legado.app.ui.main.discovery.DiscoverViewModel
import io.legado.app.ui.widget.compose.LegadoComposeTheme
import io.legado.app.ui.widget.compose.LegadoMiuixActionButton
import io.legado.app.ui.widget.compose.LegadoMiuixCard
import io.legado.app.ui.widget.compose.rememberAppManagementPalette
import io.legado.app.utils.splitNotBlank

private data class QuickSourceEntry(
    val source: HomepageQuickSourceStore.QuickSource,
    val typeLabel: String,
    val groups: List<String>,
)

private val quickSourceTabs = listOf(
    "ALL" to "全部",
    "book" to "书源",
    "rss" to "订阅源",
    "py" to "py源",
)

/**
 * 选择快捷入口源全屏弹窗：按源管理页视觉重做，支持类型/分组筛选、搜索与批量操作。
 */
@Composable
fun HomepageQuickSourceSelectDialog(
    onDismiss: () -> Unit,
    onConfirm: (List<HomepageQuickSourceStore.QuickSource>) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        LegadoComposeTheme {
            val context = LocalContext.current
            val palette = rememberAppManagementPalette()
            val discoverViewModel: DiscoverViewModel = viewModel()
            val pyViewModel: PyHomepageViewModel = viewModel()
            val discoverSources by discoverViewModel.sources.collectAsStateWithLifecycle()
            val pySources by pyViewModel.sources.collectAsStateWithLifecycle()
            val pyGroupInfo = remember(pySources) {
                HomeSourceManagementStore.groups("PY")
            }
            fun groupsOf(raw: String?): List<String> =
                raw?.splitNotBlank(AppPattern.splitGroupRegex)?.toList().orEmpty()
            val rawItems = remember(discoverSources, pySources, pyGroupInfo) {
                buildList {
                    discoverSources.filter { it.type == DiscoverSourceType.BOOK }.forEach {
                        add(
                            QuickSourceEntry(
                                source = HomepageQuickSourceStore.QuickSource("book", it.key, it.name),
                                typeLabel = "书源",
                                groups = groupsOf(it.group),
                            )
                        )
                    }
                    discoverSources.filter { it.type == DiscoverSourceType.RSS }.forEach {
                        add(
                            QuickSourceEntry(
                                source = HomepageQuickSourceStore.QuickSource("rss", it.key, it.name),
                                typeLabel = "订阅源",
                                groups = groupsOf(it.group),
                            )
                        )
                    }
                    pySources.forEach {
                        add(
                            QuickSourceEntry(
                                source = HomepageQuickSourceStore.QuickSource("py", it.id, it.name),
                                typeLabel = "py源",
                                groups = groupsOf(pyGroupInfo.assignments["PY:${it.id}"]),
                            )
                        )
                    }
                }
            }
            val selected = remember {
                mutableStateMapOf<String, HomepageQuickSourceStore.QuickSource>().apply {
                    HomepageQuickSourceStore.load().forEach {
                        put(HomepageQuickSourceStore.identity(it), it)
                    }
                }
            }
            var selectedTab by rememberSaveable { mutableStateOf("ALL") }
            var selectedGroup by rememberSaveable { mutableStateOf("全部") }
            var query by rememberSaveable { mutableStateOf("") }

            fun toggle(source: HomepageQuickSourceStore.QuickSource, checked: Boolean? = null) {
                val identity = HomepageQuickSourceStore.identity(source)
                val nextChecked = checked ?: (identity !in selected.keys)
                if (nextChecked) {
                    selected[identity] = source
                } else {
                    selected.remove(identity)
                }
            }

            val sortedItems = rawItems.sortedByDescending {
                HomepageQuickSourceStore.identity(it.source) in selected.keys
            }
            val tabItems = if (selectedTab == "ALL") {
                sortedItems
            } else {
                sortedItems.filter { it.source.type == selectedTab }
            }
            val groups = buildList {
                add("全部")
                if (selectedTab == "ALL" || selectedTab == "py") {
                    pyGroupInfo.names.forEach { if (it.isNotBlank() && it !in this) add(it) }
                }
                tabItems.forEach { entry ->
                    entry.groups.forEach { if (it.isNotBlank() && it !in this) add(it) }
                }
            }
            val activeGroup = selectedGroup.takeIf { it in groups } ?: "全部"
            val queryText = query.trim()
            val currentItems = tabItems.filter { entry ->
                (activeGroup == "全部" || activeGroup in entry.groups) &&
                    (
                        queryText.isEmpty() ||
                            entry.source.name.contains(queryText, ignoreCase = true) ||
                            entry.groups.any { it.contains(queryText, ignoreCase = true) }
                        )
            }
            val currentKeys = currentItems.map {
                HomepageQuickSourceStore.identity(it.source)
            }.toSet()
            val allCurrentSelected = currentKeys.isNotEmpty() && currentKeys.all { it in selected.keys }

            val topBarColor = if (AppConfig.immersiveManageBar) {
                context.backgroundColor
            } else {
                context.primaryColor
            }
            val topBarContentColor = Color(context.titleTextColor)

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(topBarColor))
                            .windowInsetsPadding(WindowInsets.statusBars),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_arrow_back),
                                    contentDescription = "返回",
                                    tint = topBarContentColor,
                                )
                            }
                            Text(
                                text = "选择快捷入口源",
                                color = topBarContentColor,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = palette.settings.titleFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                            )
                            TextButton(
                                onClick = { onConfirm(selected.values.toList()) },
                            ) {
                                Text(
                                    text = "确定",
                                    color = topBarContentColor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        LegadoMiuixCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                            color = Color(palette.settings.row),
                            contentColor = palette.settings.primaryText,
                            cornerRadius = palette.miuix.actionRadius ?: 12.dp,
                            insidePadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_search),
                                    contentDescription = null,
                                    tint = palette.settings.secondaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                BasicTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = palette.settings.primaryText,
                                        fontSize = 14.sp,
                                        fontFamily = palette.settings.bodyFontFamily,
                                    ),
                                    cursorBrush = SolidColor(palette.settings.accent),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { innerTextField ->
                                        Box {
                                            if (query.isBlank()) {
                                                Text(
                                                    text = "搜索源名称或分组",
                                                    color = palette.settings.secondaryText,
                                                    fontSize = 14.sp,
                                                    fontFamily = palette.settings.bodyFontFamily,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                )
                                if (query.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { query = "" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_baseline_close),
                                            contentDescription = "清空搜索",
                                            tint = palette.settings.secondaryText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    QuickSourceChoiceBar(
                        items = quickSourceTabs,
                        selected = selectedTab,
                        onSelected = {
                            selectedTab = it
                            selectedGroup = "全部"
                        },
                    )
                    QuickSourceChoiceBar(
                        items = groups.map { it to it },
                        selected = activeGroup,
                        onSelected = { selectedGroup = it },
                    )

                    if (currentItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "暂无源",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(
                                items = currentItems,
                                key = { HomepageQuickSourceStore.identity(it.source) },
                            ) { entry ->
                                val identity = HomepageQuickSourceStore.identity(entry.source)
                                val checked = identity in selected.keys
                                LegadoMiuixCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color(palette.settings.row),
                                    contentColor = palette.settings.primaryText,
                                    cornerRadius = palette.miuix.actionRadius ?: 12.dp,
                                    insidePadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { toggle(entry.source) },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AndroidView(
                                            factory = { viewContext ->
                                                ThemeCheckBox(viewContext, null).apply {
                                                    setOnUserCheckedChangeListener { isChecked ->
                                                        toggle(entry.source, isChecked)
                                                    }
                                                }
                                            },
                                            update = { it.isChecked = checked },
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(start = 4.dp),
                                        ) {
                                            Text(
                                                text = entry.source.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val meta = buildList {
                                                add(entry.typeLabel)
                                                if (entry.groups.isNotEmpty()) {
                                                    add(entry.groups.joinToString("、"))
                                                }
                                            }.joinToString(" · ")
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.settings.secondaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(palette.settings.bottomBar))
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(start = 16.dp, top = 6.dp, end = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "已选 ${selected.size}/${rawItems.size} 项",
                            color = palette.settings.bottomBarText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = palette.settings.bodyFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (allCurrentSelected) {
                                        currentKeys.forEach { selected.remove(it) }
                                    } else {
                                        currentItems.forEach {
                                            selected[HomepageQuickSourceStore.identity(it.source)] =
                                                it.source
                                        }
                                    }
                                }
                                .padding(vertical = 9.dp),
                        )
                        LegadoMiuixActionButton(
                            text = "反选",
                            palette = palette.miuix,
                            onClick = {
                                currentItems.forEach {
                                    val identity = HomepageQuickSourceStore.identity(it.source)
                                    if (identity in selected.keys) {
                                        selected.remove(identity)
                                    } else {
                                        selected[identity] = it.source
                                    }
                                }
                            },
                            minWidth = 64.dp,
                            minHeight = 34.dp,
                            insidePadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        LegadoMiuixActionButton(
                            text = "清理所选",
                            palette = palette.miuix,
                            danger = true,
                            onClick = {
                                if (selected.isEmpty()) {
                                    Toast.makeText(context, "暂无可清理的已选项", Toast.LENGTH_SHORT)
                                        .show()
                                } else {
                                    selected.clear()
                                }
                            },
                            minWidth = 72.dp,
                            minHeight = 34.dp,
                            insidePadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSourceChoiceBar(
    items: List<Pair<String, String>>,
    selected: String,
    onSelected: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (key, label) ->
            val active = key == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surface
                    )
                    .border(
                        width = 1.dp,
                        color = if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(50),
                    )
                    .clickable { onSelected(key) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
