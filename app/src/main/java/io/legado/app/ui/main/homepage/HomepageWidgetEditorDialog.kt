package io.legado.app.ui.main.homepage

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import io.legado.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val widgetEditorTabs = listOf("HTML", "CSS", "JS")

private enum class MetaPolicy {
    KEEP_CURRENT,
    USE_IMPORTED,
    MERGE_PRESET,
    RESET,
}

/**
 * 首页组件编辑器：顶部「我的书架 ▼」可切换三组件（我的书架 / 快捷入口 / 推荐榜单）。
 */
@Composable
fun HomepageWidgetEditorScreen(
    initialWidget: HomepageWidget,
    buildContextJson: (HomepageWidget, HomepageWidgetMeta) -> String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    var currentWidget by remember { mutableStateOf(initialWidget) }
    val initialFiles = remember(currentWidget.id) { HomepageWidgetStore.loadFiles(context, currentWidget.id) }
    var draft by remember(currentWidget.id) { mutableStateOf(initialFiles) }
    var lastSaved by remember(currentWidget.id) { mutableStateOf(initialFiles) }
    var meta by remember(currentWidget.id) { mutableStateOf(initialFiles.meta) }
    var previewFiles by remember(currentWidget.id) { mutableStateOf(initialFiles) }
    var hotCodeJson by remember(currentWidget.id) { mutableStateOf<String?>(null) }
    var previewEnabled by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var editorTab by remember { mutableStateOf(0) }
    var showMore by remember { mutableStateOf(false) }
    var showWidgetMenu by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showPresets by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var pendingDismiss by remember { mutableStateOf(false) }
    var historyEntries by remember { mutableStateOf<List<HomepageWidgetHistoryEntry>>(emptyList()) }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }

    val presets = remember(context) { HomepageWidgetPresets.list(context) }
    val historyFormatter = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }
    val gson = remember { Gson() }

    fun encodeHotCode(files: HomepageWidgetFiles): String =
        gson.toJson(mapOf("css" to files.css, "html" to files.html, "js" to files.js))

    fun notify(message: String, toast: Boolean = true) {
        statusMessage = message
        if (toast) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    suspend fun persist(
        widgetId: String,
        files: HomepageWidgetFiles,
    ): Result<Unit> {
        val targetFiles = files.copy(meta = files.meta.copy(id = widgetId))
        HomepageWidgetStore.validateFiles(targetFiles)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        saving = true
        val result = withContext(Dispatchers.IO) {
            HomepageWidgetStore.saveFiles(context, widgetId, targetFiles)
        }.map { }
        saving = false
        if (result.isSuccess && widgetId == currentWidget.id) {
            lastSaved = targetFiles
            meta = targetFiles.meta
            if (draft != targetFiles) {
                statusMessage = "已保存，但你还有新的未保存修改"
            }
        }
        return result
    }

    fun inject(
        files: HomepageWidgetFiles,
        message: String? = null,
        saveImmediately: Boolean = true,
        metaPolicy: MetaPolicy = MetaPolicy.KEEP_CURRENT,
    ) {
        val widgetId = currentWidget.id
        val effectiveMeta = when (metaPolicy) {
            MetaPolicy.KEEP_CURRENT -> meta.copy(id = widgetId)
            MetaPolicy.USE_IMPORTED -> files.meta.copy(id = widgetId)
            MetaPolicy.MERGE_PRESET -> meta.copy(
                id = widgetId,
                sourcePresetId = files.meta.sourcePresetId,
            )
            MetaPolicy.RESET -> HomepageWidgetMeta(id = widgetId)
        }
        val next = files.copy(meta = effectiveMeta)
        meta = effectiveMeta
        draft = next
        previewFiles = next
        hotCodeJson = encodeHotCode(next)
        previewError = null
        if (saveImmediately) {
            scope.launch {
                persist(widgetId, next).onSuccess {
                    message?.let { notify(it) }
                }.onFailure { notify(it.message ?: "保存失败") }
            }
        } else {
            lastSaved = next
            message?.let { notify(it) }
        }
    }

    LaunchedEffect(currentWidget.id, statusMessage) {
        if (statusMessage != null) {
            delay(2500)
            statusMessage = null
        }
    }

    LaunchedEffect(previewEnabled) {
        if (previewEnabled) {
            previewFiles = draft
            hotCodeJson = encodeHotCode(draft)
        }
    }

    LaunchedEffect(draft, previewEnabled) {
        if (!previewEnabled) return@LaunchedEffect
        delay(600)
        if (draft.hasCustomFiles && !previewFiles.hasCustomFiles) {
            previewFiles = draft
        }
        hotCodeJson = encodeHotCode(draft)
    }

    fun saveDraft() {
        if (draft == lastSaved) {
            notify("没有需要保存的修改", toast = false)
            return
        }
        val widgetId = currentWidget.id
        val files = draft
        scope.launch {
            persist(widgetId, files).onSuccess {
                notify("已保存并应用")
            }.onFailure {
                notify(it.message ?: "保存失败")
            }
        }
    }

    fun requestBack() {
        if (draft != lastSaved) pendingDismiss = true else onBack()
    }

    BackHandler {
        requestBack()
    }

    fun switchWidget(target: HomepageWidget) {
        if (target.id == currentWidget.id || saving) return
        val widgetId = currentWidget.id
        val files = draft
        val dirty = draft != lastSaved
        val applySwitch = {
            statusMessage = null
            previewError = null
            previewEnabled = false
            editorTab = 0
            currentWidget = target
        }
        if (!dirty) {
            applySwitch()
            return
        }
        scope.launch {
            persist(widgetId, files).onSuccess {
                applySwitch()
            }.onFailure {
                notify(it.message ?: "保存失败")
            }
        }
    }

    val currentCode = when (editorTab) {
        1 -> draft.css
        2 -> draft.js
        else -> draft.html
    }

    fun updateCurrentCode(value: String) {
        draft = when (editorTab) {
            1 -> draft.copy(css = value)
            2 -> draft.copy(js = value)
            else -> draft.copy(html = value)
        }
    }

    val importHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                HomepageWidgetImportExport.readUriBytes(context, uri).mapCatching { bytes ->
                    HomepageWidgetImportExport.parseHtml(bytes.toString(Charsets.UTF_8)).getOrThrow()
                }
            }
            result.onSuccess {
                inject(it, "已导入 HTML 并自动保存", metaPolicy = MetaPolicy.KEEP_CURRENT)
            }.onFailure { notify(it.message ?: "导入失败") }
        }
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val widgetId = currentWidget.id
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                HomepageWidgetImportExport.readUriBytes(context, uri).mapCatching { bytes ->
                    HomepageWidgetImportExport.parseZip(bytes, widgetId).getOrThrow()
                }
            }
            result.onSuccess { imported ->
                val hasMeta = imported.meta.title != null ||
                    imported.meta.columns != null ||
                    imported.meta.params.isNotEmpty() ||
                    imported.meta.sourcePresetId != null
                inject(
                    imported,
                    "已导入压缩包并自动保存",
                    metaPolicy = if (hasMeta) MetaPolicy.USE_IMPORTED else MetaPolicy.KEEP_CURRENT,
                )
            }.onFailure { notify(it.message ?: "导入失败") }
        }
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html"),
    ) { uri: Uri? ->
        val bytes = pendingExportBytes
        pendingExportBytes = null
        if (uri == null || bytes == null) return@rememberLauncherForActivityResult
        scope.launch {
            HomepageWidgetImportExport.writeUriBytes(context, uri, bytes)
                .onSuccess { notify("已导出 HTML") }
                .onFailure { notify(it.message ?: "导出失败") }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri: Uri? ->
        val bytes = pendingExportBytes
        pendingExportBytes = null
        if (uri == null || bytes == null) return@rememberLauncherForActivityResult
        scope.launch {
            HomepageWidgetImportExport.writeUriBytes(context, uri, bytes)
                .onSuccess { notify("已导出压缩包") }
                .onFailure { notify(it.message ?: "导出失败") }
        }
    }

    val contextJson = buildContextJson(currentWidget, meta)

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { requestBack() }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_back),
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Box(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showWidgetMenu = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = currentWidget.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "切换组件",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(
                    expanded = showWidgetMenu,
                    onDismissRequest = { showWidgetMenu = false },
                ) {
                    HomepageWidgetStore.allWidgets
                        .filter { it.id != currentWidget.id }
                        .forEach { widget ->
                            DropdownMenuItem(
                                text = { Text(widget.title) },
                                onClick = {
                                    showWidgetMenu = false
                                    switchWidget(widget)
                                },
                            )
                        }
                }
            }
            IconButton(onClick = { previewEnabled = !previewEnabled }) {
                Icon(
                    if (previewEnabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = "预览",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(onClick = { saveDraft() }, enabled = !saving) {
                Icon(
                    Icons.Default.Save,
                    contentDescription = "保存",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Box {
                IconButton(onClick = { showMore = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "更多",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                DropdownMenu(
                    expanded = showMore,
                    onDismissRequest = { showMore = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("选择预设") },
                        onClick = {
                            if (saving) return@DropdownMenuItem
                            showMore = false
                            showPresets = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("导入 HTML") },
                        onClick = {
                            if (saving) return@DropdownMenuItem
                            showMore = false
                            importHtmlLauncher.launch(arrayOf("text/html", "*/*"))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("导入压缩包") },
                        onClick = {
                            if (saving) return@DropdownMenuItem
                            showMore = false
                            importZipLauncher.launch(
                                arrayOf("application/zip", "application/x-zip-compressed", "*/*"),
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("导出 HTML") },
                        onClick = {
                            showMore = false
                            pendingExportBytes = HomepageWidgetImportExport.buildExportHtml(draft)
                            exportHtmlLauncher.launch("homepage_widget.html")
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("导出压缩包") },
                        onClick = {
                            showMore = false
                            pendingExportBytes = HomepageWidgetImportExport.buildExportZip(draft, meta)
                            exportZipLauncher.launch("homepage_widget.zip")
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("历史记录") },
                        onClick = {
                            showMore = false
                            historyEntries = HomepageWidgetStore.listHistory(context, currentWidget.id)
                            showHistory = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("恢复默认") },
                        onClick = {
                            if (saving) return@DropdownMenuItem
                            showMore = false
                            showResetConfirm = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("说明文档") },
                        onClick = {
                            showMore = false
                            showHomepageWidgetGuide(context)
                        },
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        statusMessage?.let { message ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = message,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val landscape = maxWidth > maxHeight || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            if (previewEnabled && landscape) {
                Row(Modifier.fillMaxSize()) {
                    WidgetCodeEditor(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        selectedTab = editorTab,
                        onTabChange = { editorTab = it },
                        code = currentCode,
                        onCodeChange = { updateCurrentCode(it) },
                        saving = saving,
                    )
                    Box(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState())) {
                        WidgetPreview(
                            widgetId = currentWidget.id,
                            files = previewFiles,
                            revision = 0,
                            hotCodeJson = hotCodeJson,
                            contextJson = contextJson,
                            onError = { previewError = it },
                        )
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    WidgetCodeEditor(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        selectedTab = editorTab,
                        onTabChange = { editorTab = it },
                        code = currentCode,
                        onCodeChange = { updateCurrentCode(it) },
                        saving = saving,
                    )
                    if (previewEnabled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            WidgetPreview(
                                widgetId = currentWidget.id,
                                files = previewFiles,
                                revision = 0,
                                hotCodeJson = hotCodeJson,
                                contextJson = contextJson,
                                onError = { previewError = it },
                            )
                        }
                    }
                }
            }
        }

        previewError?.let { error ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "预览脚本错误：$error",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = { previewError = null }) { Text("关闭") }
                }
            }
        }
    }

    if (showPresets) {
        val available = presets.filter { currentWidget.id in it.widgets || it.widgets.isEmpty() }
        AlertDialog(
            onDismissRequest = { showPresets = false },
            title = { Text("选择预设") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (available.isEmpty()) Text("暂无可用预设")
                    available.forEach { preset ->
                        Surface(
                            onClick = {
                                val loaded = HomepageWidgetPresets.loadFiles(context, preset.id)
                                if (loaded == null) {
                                    notify("预设加载失败")
                                } else {
                                    inject(
                                        loaded.copy(meta = loaded.meta.copy(sourcePresetId = preset.id)),
                                        "已应用预设：${preset.name}（已自动保存）",
                                        metaPolicy = MetaPolicy.MERGE_PRESET,
                                    )
                                }
                                showPresets = false
                            },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(preset.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                if (preset.description.isNotBlank()) {
                                    Text(
                                        preset.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPresets = false }) { Text("关闭") } },
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("历史记录") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (historyEntries.isEmpty()) Text("暂无历史版本")
                    historyEntries.forEachIndexed { index, entry ->
                        Surface(
                            onClick = {
                                val widgetId = currentWidget.id
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        HomepageWidgetStore.rollback(context, widgetId, entry.name)
                                    }
                                    result.onSuccess {
                                        val restored = HomepageWidgetStore.loadFiles(context, widgetId)
                                        inject(
                                            restored,
                                            "已回滚到历史版本",
                                            saveImmediately = false,
                                            metaPolicy = MetaPolicy.USE_IMPORTED,
                                        )
                                        historyEntries = HomepageWidgetStore.listHistory(context, widgetId)
                                    }.onFailure { notify(it.message ?: "回滚失败") }
                                }
                                showHistory = false
                            },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    "版本 ${index + 1} · ${historyFormatter.format(Date(entry.timestamp))}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    "HTML ${entry.files.html.length} · CSS ${entry.files.css.length} · JS ${entry.files.js.length} 字符",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistory = false }) { Text("关闭") } },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("恢复默认") },
            text = { Text("将清空「${currentWidget.title}」的自定义代码和参数，恢复原生样式。") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    val widgetId = currentWidget.id
                    HomepageWidgetStore.reset(context, widgetId)
                    val defaults = HomepageWidgetStore.loadFiles(context, widgetId)
                    inject(
                        defaults,
                        "已恢复默认",
                        saveImmediately = false,
                        metaPolicy = MetaPolicy.RESET,
                    )
                }) { Text("恢复默认") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消") }
            },
        )
    }

    if (pendingDismiss) {
        AlertDialog(
            onDismissRequest = { pendingDismiss = false },
            title = { Text("未保存的修改") },
            text = { Text("「${currentWidget.title}」还有未保存的修改，是否保存后再退出？") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDismiss = false
                    val widgetId = currentWidget.id
                    val files = draft
                    scope.launch {
                        persist(widgetId, files).onSuccess { onBack() }
                            .onFailure { notify(it.message ?: "保存失败") }
                    }
                }) { Text("保存并退出") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { pendingDismiss = false }) { Text("取消") }
                    TextButton(onClick = {
                        pendingDismiss = false
                        onBack()
                    }) { Text("放弃并退出") }
                }
            },
        )
    }
}

@Composable
private fun WidgetCodeEditor(
    modifier: Modifier,
    selectedTab: Int,
    onTabChange: (Int) -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    saving: Boolean,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            widgetEditorTabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { onTabChange(index) },
                    text = { Text(title) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "原生文本编辑 · ${code.length} 字符",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (saving) "保存中…" else "点顶栏保存图标应用",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedTextField(
            value = code,
            onValueChange = onCodeChange,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            placeholder = {
                Text(
                    when (selectedTab) {
                        1 -> "/* 在此输入 CSS，可留空 */"
                        2 -> "// 在此输入 JS，可留空"
                        else -> "<!-- 在此输入 HTML，可留空 -->"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            },
            singleLine = false,
            maxLines = Int.MAX_VALUE,
            shape = RoundedCornerShape(8.dp),
        )
    }
}

@Composable
private fun WidgetPreview(
    widgetId: String,
    files: HomepageWidgetFiles,
    revision: Int,
    contextJson: String,
    hotCodeJson: String? = null,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    if (!files.hasCustomFiles) {
        Box(
            modifier = Modifier.fillMaxWidth().height(140.dp).padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "当前使用原生组件（代码为空）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    CustomWidgetView(
        widgetId = widgetId,
        files = files,
        revision = revision,
        contextJson = contextJson,
        hotCodeJson = hotCodeJson,
        fallbackOnError = false,
        onOpenBook = { Toast.makeText(context, "预览模式：${it.name}", Toast.LENGTH_SHORT).show() },
        onOpenSource = { _, _ -> Toast.makeText(context, "预览模式", Toast.LENGTH_SHORT).show() },
        onOpenShelf = { Toast.makeText(context, "预览模式：书架", Toast.LENGTH_SHORT).show() },
        onOpenHistory = { Toast.makeText(context, "预览模式：阅读记录", Toast.LENGTH_SHORT).show() },
        onRefresh = { Toast.makeText(context, "预览模式：刷新", Toast.LENGTH_SHORT).show() },
        onToast = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
        onError = onError,
    )
}
