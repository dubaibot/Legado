package io.legado.app.ui.main.homepage

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val widgetEditorTabs = listOf("HTML", "CSS", "JS")

@Composable
fun HomepageWidgetEditorDialog(
    widget: HomepageWidget,
    contextJson: String,
    onDismiss: () -> Unit,
    onWidgetChanged: () -> Unit,
    onMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val initialFiles = remember(widget.id) { HomepageWidgetStore.loadFiles(context, widget.id) }
    var draft by remember(widget.id) { mutableStateOf(initialFiles) }
    var lastSaved by remember(widget.id) { mutableStateOf(initialFiles) }
    val meta = remember(widget.id) { initialFiles.meta }
    var previewFiles by remember(widget.id) { mutableStateOf(initialFiles) }
    var previewRevision by remember(widget.id) { mutableStateOf(0) }
    var previewEnabled by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var editorTab by remember { mutableStateOf(0) }
    var showMore by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showPresets by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var historyEntries by remember { mutableStateOf<List<HomepageWidgetHistoryEntry>>(emptyList()) }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }

    fun notify(message: String, toast: Boolean = true) {
        statusMessage = message
        onMessage(message)
        if (toast) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    suspend fun persist(files: HomepageWidgetFiles): Result<Unit> {
        HomepageWidgetStore.validateFiles(files)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        saving = true
        val result = withContext(Dispatchers.IO) {
            HomepageWidgetStore.saveFiles(context, widget.id, files.copy(meta = meta))
        }.map { }
        saving = false
        if (result.isSuccess) {
            lastSaved = files
            previewFiles = files
            previewRevision++
            previewError = null
            onWidgetChanged()
        }
        return result
    }

    fun inject(
        files: HomepageWidgetFiles,
        message: String? = null,
        saveImmediately: Boolean = true,
    ) {
        draft = files
        previewFiles = files
        previewRevision++
        if (saveImmediately) {
            scope.launch {
                persist(files).onSuccess {
                    message?.let { notify(it) }
                }.onFailure { notify(it.message ?: "保存失败") }
            }
        } else {
            lastSaved = files
            previewError = null
            onWidgetChanged()
            message?.let { notify(it) }
        }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2500)
            statusMessage = null
        }
    }

    LaunchedEffect(draft) {
        delay(300)
        previewFiles = draft
        previewRevision++
    }

    fun saveDraft() {
        if (draft == lastSaved) {
            notify("没有需要保存的修改", toast = false)
            return
        }
        scope.launch {
            persist(draft).onSuccess {
                notify("已保存并应用")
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
                inject(it.copy(meta = meta), "已导入 HTML 并自动保存")
            }.onFailure { notify(it.message ?: "导入失败") }
        }
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                HomepageWidgetImportExport.readUriBytes(context, uri).mapCatching { bytes ->
                    HomepageWidgetImportExport.parseZip(bytes, widget.id).getOrThrow()
                }
            }
            result.onSuccess {
                inject(it, "已导入压缩包并自动保存")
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "编辑「${widget.title}」",
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { saveDraft() }, enabled = !saving) {
                        Icon(Icons.Default.Save, contentDescription = "保存")
                    }
                    IconButton(onClick = { previewEnabled = !previewEnabled }) {
                        Icon(
                            if (previewEnabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "预览",
                        )
                    }
                    Box {
                        IconButton(onClick = { showMore = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(
                            expanded = showMore,
                            onDismissRequest = { showMore = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("选择预设") },
                                onClick = {
                                    showMore = false
                                    showPresets = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("导入 HTML") },
                                onClick = {
                                    showMore = false
                                    importHtmlLauncher.launch(arrayOf("text/html", "*/*"))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("导入压缩包") },
                                onClick = {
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
                                    historyEntries = HomepageWidgetStore.listHistory(context, widget.id)
                                    showHistory = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("恢复默认") },
                                onClick = {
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
                    val landscape = maxWidth > maxHeight || configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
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
                                    widgetId = widget.id,
                                    files = previewFiles,
                                    revision = previewRevision,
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
                                        widgetId = widget.id,
                                        files = previewFiles,
                                        revision = previewRevision,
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
        }
    }

    if (showPresets) {
        val presets = remember { HomepageWidgetPresets.list(context) }
        val available = presets.filter { widget.id in it.widgets || it.widgets.isEmpty() }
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
                                    inject(loaded.copy(meta = meta), "已应用预设：${preset.name}（已自动保存）")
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
        val formatter = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("历史记录") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (historyEntries.isEmpty()) Text("暂无历史版本")
                    historyEntries.forEachIndexed { index, entry ->
                        Surface(
                            onClick = {
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        HomepageWidgetStore.rollback(context, widget.id, entry.name)
                                    }
                                    result.onSuccess {
                                        val restored = HomepageWidgetStore.loadFiles(context, widget.id)
                                        inject(restored.copy(meta = meta), "已回滚到历史版本", saveImmediately = false)
                                        historyEntries = HomepageWidgetStore.listHistory(context, widget.id)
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
                                    "版本 ${index + 1} · ${formatter.format(Date(entry.timestamp))}",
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
            text = { Text("将清空「${widget.title}」的自定义代码和参数，恢复原生样式。") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    HomepageWidgetStore.reset(context, widget.id)
                    val defaults = HomepageWidgetStore.loadFiles(context, widget.id)
                    inject(defaults.copy(meta = meta), "已恢复默认", saveImmediately = false)
                }) { Text("恢复默认") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消") }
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
