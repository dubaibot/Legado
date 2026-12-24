package io.legado.app.ui.main.homepage

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.gson.JsonParser
import io.legado.app.constant.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class WidgetEditorBridge(
    private val handler: Handler,
    private val onReady: () -> Unit,
    private val onChange: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    @Volatile
    private var destroyed = false

    fun destroy() { destroyed = true }

    @JavascriptInterface
    fun onReady() {
        if (destroyed) return
        handler.post { if (!destroyed) onReady() }
    }

    @JavascriptInterface
    fun onChange(base64: String?) {
        if (destroyed || base64.isNullOrBlank()) return
        handler.post { if (!destroyed) onChange(base64) }
    }

    @JavascriptInterface
    fun onError(message: String?) {
        if (destroyed) return
        val text = message.orEmpty().take(500)
        handler.post { if (!destroyed) onError(text) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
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
    val meta = remember(widget.id) { initialFiles.meta }
    var previewFiles by remember(widget.id) { mutableStateOf(initialFiles) }
    var previewRevision by remember(widget.id) { mutableStateOf(0) }
    var previewEnabled by remember { mutableStateOf(true) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var showMore by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var historyEntries by remember { mutableStateOf<List<HomepageWidgetHistoryEntry>>(emptyList()) }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }

    var editorReady by remember(widget.id) { mutableStateOf(false) }
    var editorLoadRevision by remember(widget.id) { mutableStateOf(0) }
    var injectVersion by remember(widget.id) { mutableStateOf(0) }
    var editorWebView by remember(widget.id) { mutableStateOf<WebView?>(null) }
    val editorHandler = remember { Handler(Looper.getMainLooper()) }
    val currentDraft by rememberUpdatedState(draft)

    fun inject(files: HomepageWidgetFiles) {
        draft = files
        injectVersion++
    }

    fun retryEditorLoad() {
        previewError = null
        editorReady = false
        editorLoadRevision++
        editorWebView?.stopLoading()
        editorWebView?.loadUrl("file:///android_asset/web/homepage-widget/editor.html")
    }

    LaunchedEffect(draft) {
        delay(300)
        previewFiles = draft
        previewRevision++
    }

    LaunchedEffect(injectVersion, editorReady) {
        if (editorReady) {
            val payload = "{ \"html\":${quote(draft.html)},\"css\":${quote(draft.css)},\"js\":${quote(draft.js)} }"
            val json = Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            editorWebView?.evaluateJavascript("window.__HPE_setDocs('$json');", null)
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
                inject(it.copy(meta = meta))
                previewError = null
                onMessage("已导入 HTML")
            }.onFailure { onMessage(it.message ?: "导入失败") }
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
                inject(it)
                previewError = null
                onMessage("已导入压缩包")
            }.onFailure { onMessage(it.message ?: "导入失败") }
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
                .onSuccess { onMessage("已导出 HTML") }
                .onFailure { onMessage(it.message ?: "导出失败") }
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
                .onSuccess { onMessage("已导出压缩包") }
                .onFailure { onMessage(it.message ?: "导出失败") }
        }
    }

    fun save() {
        HomepageWidgetStore.validateFiles(draft)?.let {
            onMessage(it)
            return
        }
        saving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                HomepageWidgetStore.saveFiles(context, widget.id, draft.copy(meta = meta))
            }
            saving = false
            result.onSuccess {
                onWidgetChanged()
                onDismiss()
            }.onFailure { onMessage(it.message ?: "保存失败") }
        }
    }

    val bridge = remember(widget.id) {
        WidgetEditorBridge(
            handler = editorHandler,
            onReady = {
                editorReady = true
                injectVersion++
                if (previewError?.startsWith("代码编辑器加载超时") == true) {
                    previewError = null
                }
            },
            onChange = { base64 ->
                runCatching {
                    val json = String(Base64.decode(base64, Base64.DEFAULT), Charsets.UTF_8)
                    val obj = JsonParser.parseString(json).asJsonObject
                    fun str(name: String) = obj.get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                    draft = currentDraft.copy(
                        html = str("html"),
                        css = str("css"),
                        js = str("js"),
                    )
                }.onFailure { previewError = it.message }
            },
            onError = { previewError = it },
        )
    }

    val editorWebViewInstance = remember(widget.id) {
        WebView(context).apply {
            // 与官方规则编辑器 CodeEditorWebViewPool 对齐：使用 file:///android_asset 本地加载，
            // 禁用缓存防止 APK 升级后仍命中旧版 editor.html；保持 allowFileAccess 默认开启以读取本地子脚本。
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowContentAccess = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.textZoom = 100
            setBackgroundColor(android.graphics.Color.WHITE)
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    consoleMessage?.let {
                        if (it.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            AppLog.put(
                                "首页组件编辑器 JS 错误: ${it.message()} " +
                                    "(${it.sourceId()}:${it.lineNumber()})"
                            )
                        }
                    }
                    return super.onConsoleMessage(consoleMessage)
                }
            }
            addJavascriptInterface(bridge, "Android")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean = true

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    super.onReceivedError(view, request, error)
                    val description = error?.description?.toString().orEmpty()
                    when {
                        request?.isForMainFrame == true -> {
                            previewError = "编辑器页面加载失败：$description"
                        }
                        request?.url?.toString()?.contains("codemirror.bundle.js") == true -> {
                            previewError = "CodeMirror 内核加载失败：$description"
                        }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    // editor.html 内联脚本会主动调用 Android.onReady() 触发 __HPE_setDocs。
                }
            }
        }
    }

    LaunchedEffect(editorWebViewInstance) {
        editorWebView = editorWebViewInstance
        editorWebViewInstance.loadUrl("file:///android_asset/web/homepage-widget/editor.html")
    }

    LaunchedEffect(editorReady, editorLoadRevision) {
        if (!editorReady) {
            // 首次创建 WebView 在部分机型上需要初始化 Chromium 进程，6 秒容易误报；
            // 真正的资源/脚本错误会由 onReceivedError / Android.onError 直接给出，不被超时覆盖。
            delay(12000)
            if (!editorReady && previewError == null) {
                previewError = "代码编辑器加载超时：请点右侧重试，或升级 Android System WebView 后重开编辑页"
            }
        }
    }

    DisposableEffect(widget.id) {
        onDispose {
            bridge.destroy()
            editorReady = false
            runCatching {
                editorWebViewInstance.stopLoading()
                editorWebViewInstance.removeJavascriptInterface("Android")
                editorWebViewInstance.destroy()
            }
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
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                    Text(
                        text = "编辑「${widget.title}」",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
                    TextButton(onClick = { save() }, enabled = !saving) {
                        Text(if (saving) "保存中" else "保存")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val landscape = maxWidth > maxHeight || configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    if (previewEnabled && landscape) {
                        Row(Modifier.fillMaxSize()) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                            ) {
                                AndroidView(
                                    factory = { editorWebViewInstance },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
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
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                            ) {
                                AndroidView(
                                    factory = { editorWebViewInstance },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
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
                                text = "脚本错误：$error",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (error.contains("编辑器") || error.contains("CodeMirror")) {
                                TextButton(onClick = { retryEditorLoad() }) { Text("重试") }
                            }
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
                                    onMessage("预设加载失败")
                                } else {
                                    inject(loaded.copy(meta = meta))
                                    previewError = null
                                    onMessage("已应用预设：${preset.name}")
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
                                        inject(restored.copy(meta = meta))
                                        previewError = null
                                        onWidgetChanged()
                                        historyEntries = HomepageWidgetStore.listHistory(context, widget.id)
                                        onMessage("已回滚到历史版本")
                                    }.onFailure { onMessage(it.message ?: "回滚失败") }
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
                    onWidgetChanged()
                    onDismiss()
                }) { Text("恢复默认") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消") }
            },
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

private fun quote(text: String): String = com.google.gson.Gson().toJson(text)
