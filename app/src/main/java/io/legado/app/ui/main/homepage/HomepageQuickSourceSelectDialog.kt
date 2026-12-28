package io.legado.app.ui.main.homepage

import io.legado.app.ui.widget.icons.AppIcons

import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.legado.app.R
import io.legado.app.constant.AppPattern
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.lib.theme.titleTextColor
import io.legado.app.lib.theme.view.ThemeCheckBox
import io.legado.app.ui.book.search.SearchPill
import io.legado.app.ui.main.discovery.DiscoverSourceType
import io.legado.app.ui.main.discovery.DiscoverViewModel
import io.legado.app.ui.widget.compose.LegadoComposeTheme
import io.legado.app.ui.widget.compose.LegadoMiuixActionButton
import io.legado.app.ui.widget.compose.LegadoMiuixCard
import io.legado.app.ui.widget.compose.rememberAppManagementPalette
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.splitNotBlank
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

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
    onSaved: (List<HomepageQuickSourceStore.QuickSource>) -> Unit,
    onDismiss: () -> Unit,
) {
    var savedSources by remember {
        mutableStateOf(HomepageQuickSourceStore.load())
    }
    val draftChecked = remember {
        mutableStateListOf<String>().apply {
            addAll(savedSources.map(HomepageQuickSourceStore::identity))
        }
    }
    val draftOrder = remember {
        mutableStateListOf<String>().apply {
            addAll(savedSources.map(HomepageQuickSourceStore::identity))
        }
    }
    var showExitConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    fun buildSaveResult(rawItems: List<QuickSourceEntry>): List<HomepageQuickSourceStore.QuickSource> {
        val baselineMap = savedSources.associateBy(HomepageQuickSourceStore::identity)
        val rawMap = rawItems.associateBy { HomepageQuickSourceStore.identity(it.source) }
        val checkedSet = draftChecked.toSet()
        val result = ArrayList<HomepageQuickSourceStore.QuickSource>()
        draftOrder.forEach { id ->
            if (id in checkedSet) {
                (baselineMap[id] ?: rawMap[id]?.source)?.let(result::add)
            }
        }
        rawItems.forEach { entry ->
            val id = HomepageQuickSourceStore.identity(entry.source)
            if (id in checkedSet && id !in draftOrder) {
                result.add(entry.source)
            }
        }
        return result
    }
    fun hasUnsavedChanges(rawItems: List<QuickSourceEntry>): Boolean =
        buildSaveResult(rawItems).map(HomepageQuickSourceStore::identity) !=
            savedSources.map(HomepageQuickSourceStore::identity)
    fun saveDraft(rawItems: List<QuickSourceEntry>) {
        val result = buildSaveResult(rawItems)
        savedSources = result
        draftOrder.clear()
        draftOrder.addAll(result.map(HomepageQuickSourceStore::identity))
        draftChecked.clear()
        draftChecked.addAll(result.map(HomepageQuickSourceStore::identity))
        onSaved(result)
    }
    fun requestExit(rawItems: List<QuickSourceEntry>) {
        if (hasUnsavedChanges(rawItems)) {
            showExitConfirm = true
        } else {
            onDismiss()
        }
    }
    var exitHandler: () -> Unit = { onDismiss() }
    Dialog(
        onDismissRequest = { exitHandler() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        LegadoComposeTheme {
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
            exitHandler = { requestExit(rawItems) }
            val checkedKeySet = draftChecked.toSet()
            val savedKeySet = savedSources.map(HomepageQuickSourceStore::identity).toSet()
            var selectedTab by rememberSaveable { mutableStateOf("ALL") }
            var selectedGroup by rememberSaveable { mutableStateOf("全部") }
            var query by rememberSaveable { mutableStateOf("") }

            fun toggle(source: HomepageQuickSourceStore.QuickSource, checked: Boolean? = null) {
                val identity = HomepageQuickSourceStore.identity(source)
                val nextChecked = checked ?: (identity !in checkedKeySet)
                if (nextChecked) {
                    if (identity !in checkedKeySet) draftChecked.add(identity)
                } else {
                    draftChecked.remove(identity)
                }
            }

            val draftRank = draftOrder.withIndex().associate { it.value to it.index }
            val sortedItems = rawItems.sortedBy { entry ->
                draftRank[HomepageQuickSourceStore.identity(entry.source)] ?: Int.MAX_VALUE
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
            val allCurrentSelected = currentKeys.isNotEmpty() && currentKeys.all { it in checkedKeySet }
            val listState = rememberLazyListState()
            val reorderState = rememberReorderableLazyListState(listState) { from, to ->
                val fromKey = from.key as? String ?: return@rememberReorderableLazyListState
                val toKey = to.key as? String ?: return@rememberReorderableLazyListState
                val fromIndex = draftOrder.indexOf(fromKey)
                val toIndex = draftOrder.indexOf(toKey)
                if (fromIndex >= 0 && toIndex >= 0) {
                    draftOrder.add(toIndex, draftOrder.removeAt(fromIndex))
                }
            }

            val topBarColor = if (AppConfig.immersiveManageBar) {
                context.backgroundColor
            } else {
                context.primaryColor
            }
            val topBarContentColor = Color(context.titleTextColor)
            val view = LocalView.current
            DisposableEffect(view, topBarColor) {
                var parent: android.view.ViewParent? = view.parent
                var dialogWindow: android.view.Window? = null
                while (parent != null) {
                    if (parent is DialogWindowProvider) {
                        dialogWindow = parent.window
                        break
                    }
                    parent = parent.parent
                }
                dialogWindow?.let { w ->
                    WindowCompat.setDecorFitsSystemWindows(w, false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        w.attributes = w.attributes.apply { fitInsetsTypes = 0 }
                    }
                    w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                    w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    w.setDimAmount(0f)
                    @Suppress("DEPRECATION")
                    w.statusBarColor = topBarColor
                    @Suppress("DEPRECATION")
                    w.navigationBarColor = palette.settings.bottomBar
                    WindowCompat.getInsetsController(w, w.decorView).run {
                        isAppearanceLightStatusBars = ColorUtils.isColorLight(topBarColor)
                        isAppearanceLightNavigationBars =
                            ColorUtils.isColorLight(palette.settings.bottomBar)
                    }
                }
                onDispose { }
            }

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
                            IconButton(
                                onClick = { requestExit(rawItems) },
                                modifier = Modifier.size(maxOf(40.dp, AppIcons.iconSize.dp + 8.dp)),
                            ) {
                                // 与首页顶栏同源同尺寸：跟随图标管理页的「大小」设置并按同一基准归一化
                                AppIcons.Icon(
                                    id = "ic_arrow_back",
                                    contentDescription = "返回",
                                    tint = topBarContentColor,
                                    size = AppIcons.iconSize.dp,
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
                            IconButton(
                                onClick = { saveDraft(rawItems) },
                                modifier = Modifier.size(maxOf(40.dp, AppIcons.iconSize.dp + 8.dp)),
                            ) {
                                // 与首页顶栏同源同尺寸：跟随图标管理页的「大小」设置并按同一基准归一化
                                AppIcons.Icon(
                                    id = "ic_save",
                                    contentDescription = "保存",
                                    tint = topBarContentColor,
                                    size = AppIcons.iconSize.dp,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = AppIcons.painter("ic_image"),
                                contentDescription = null,
                                tint = topBarContentColor.copy(alpha = 0.78f),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "提示：在首页长按快捷入口图标，可自定义图标图片",
                                color = topBarContentColor.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                fontFamily = palette.settings.bodyFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        LegadoMiuixCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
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
                                    painter = AppIcons.painter("ic_search"),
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
                                            painter = AppIcons.painter("ic_baseline_close"),
                                            contentDescription = "清空搜索",
                                            tint = palette.settings.secondaryText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            quickSourceTabs.forEach { (key, label) ->
                                SearchPill(selectedTab == key, label) {
                                    selectedTab = key
                                    selectedGroup = "全部"
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 6.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            groups.forEach { group ->
                                SearchPill(activeGroup == group, group) {
                                    selectedGroup = group
                                }
                            }
                        }
                    }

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
                            state = listState,
                            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(
                                items = currentItems,
                                key = { HomepageQuickSourceStore.identity(it.source) },
                            ) { entry ->
                                val identity = HomepageQuickSourceStore.identity(entry.source)
                                val checked = identity in checkedKeySet
                                val canDrag = checked && identity in savedKeySet
                                ReorderableItem(reorderState, key = identity) { isDragging ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { toggle(entry.source) }
                                            .zIndex(if (isDragging) 1f else 0f)
                                            .then(
                                                if (canDrag) Modifier.longPressDraggableHandle()
                                                else Modifier
                                            )
                                            .padding(vertical = 8.dp),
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
                            text = "已选 ${draftChecked.size}/${rawItems.size} 项",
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
                                        currentKeys.forEach { key ->
                                            draftChecked.remove(key)
                                        }
                                    } else {
                                        currentItems.forEach { toggle(it.source, true) }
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
                                    toggle(it.source, identity !in checkedKeySet)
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
                                if (draftChecked.isEmpty()) {
                                    Toast.makeText(context, "暂无可清理的已选项", Toast.LENGTH_SHORT)
                                        .show()
                                } else {
                                    draftChecked.clear()
                                }
                            },
                            minWidth = 72.dp,
                            minHeight = 34.dp,
                            insidePadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }
            if (showExitConfirm) {
                AlertDialog(
                    onDismissRequest = { showExitConfirm = false },
                    title = { Text("尚未保存") },
                    text = { Text("快捷入口源已修改，是否保存？") },
                    confirmButton = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { showExitConfirm = false }) {
                                Text("继续编辑")
                            }
                            TextButton(
                                onClick = {
                                    showExitConfirm = false
                                    onDismiss()
                                }
                            ) {
                                Text("直接离开")
                            }
                            TextButton(
                                onClick = {
                                    showExitConfirm = false
                                    saveDraft(rawItems)
                                    onDismiss()
                                }
                            ) {
                                Text("保存并离开")
                            }
                        }
                    },
                )
            }
        }
    }
}
