package io.legado.app.ui.book.read

import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.legado.app.data.entities.Book
import io.legado.app.model.localBook.CustomContentStyle
import io.legado.app.model.localBook.GalleryTemplate
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.compose.ComposeDialogFragment
import kotlinx.coroutines.launch

/**
 * 图集阅读器模板编辑器：HTML / CSS / JS 三栏、手动保存、预览默认关闭。
 * 预览用 AndroidView 挂 GalleryReaderView.renderDemo，与正式阅读使用同一套运行时和 API。
 */
@Composable
fun GalleryTemplateEditorDialog(
    book: Book,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember(book.bookUrl) { GalleryTemplate.get(book) }
    var parts by remember(book.bookUrl) {
        mutableStateOf(
            if (initial.isBlank()) {
                val preset = GalleryTemplate.presetCode(context, GalleryTemplate.DEFAULT_PRESET_ID)
                GalleryTemplate.split(preset)
            } else GalleryTemplate.split(initial)
        )
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var previewEnabled by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }
    var showUnsaved by remember { mutableStateOf(false) }
    var previewRevision by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val code = GalleryTemplate.importFromUri(context, uri)
            if (GalleryTemplate.isValid(code)) {
                parts = GalleryTemplate.split(code)
                dirty = true
                previewRevision++
                errorMessage = null
            } else {
                errorMessage = GalleryTemplate.validate(code)
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            GalleryTemplate.exportToUri(context, uri, GalleryTemplate.assemble(parts.first, parts.second, parts.third))
        }
    }

    fun save() {
        val code = GalleryTemplate.assemble(parts.first, parts.second, parts.third)
        val error = GalleryTemplate.validate(code)
        if (error != null) {
            errorMessage = error
            return
        }
        GalleryTemplate.set(book, code)
        dirty = false
        onSaved(code)
        onDismiss()
    }

    Dialog(
        onDismissRequest = {
            if (dirty) showUnsaved = true else onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "图集阅读器模板",
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { previewEnabled = !previewEnabled }) {
                        Icon(
                            if (previewEnabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "预览",
                        )
                    }
                    IconButton(onClick = { save() }) {
                        Icon(Icons.Default.Save, contentDescription = "保存")
                    }
                    Box {
                        IconButton(onClick = { showMore = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                            DropdownMenuItem(
                                text = { Text("选择预设模板") },
                                onClick = { showMore = false; showPresets = true },
                            )
                            DropdownMenuItem(
                                text = { Text("导入模板 HTML") },
                                onClick = { showMore = false; importLauncher.launch(arrayOf("text/html", "*/*")) },
                            )
                            DropdownMenuItem(
                                text = { Text("导出当前模板") },
                                onClick = {
                                    showMore = false
                                    exportLauncher.launch("gallery-template.html")
                                },
                            )
                        }
                    }
                }
                if (previewEnabled) {
                    val demoImages = remember { buildDemoImages() }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("图集预览（演示图片）", style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { previewRevision++ }) { Text("刷新预览") }
                    }
                    key(previewRevision) {
                        val previewCode = remember {
                            GalleryTemplate.assemble(parts.first, parts.second, parts.third)
                        }
                        AndroidView(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            factory = { ctx ->
                                GalleryReaderView(ctx).apply { visibility = android.view.View.VISIBLE }
                            },
                            update = { view ->
                                view.renderDemo(
                                    template = previewCode,
                                    demoImages = demoImages,
                                    theme = GalleryTheme("#101418", "#ECEFF1", "#FF5A5F", true),
                                )
                            },
                            onRelease = { it.destroy() },
                        )
                    }
                }
                TabRow(selectedTabIndex = selectedTab) {
                    listOf("HTML", "CSS", "JS").forEachIndexed { index, label ->
                        Tab(selected = selectedTab == index, onClick = { selectedTab = index }) {
                            Text(label, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
                val (value, onChange) = when (selectedTab) {
                    0 -> parts.first to { v: String -> parts = Triple(v, parts.second, parts.third); dirty = true }
                    1 -> parts.second to { v: String -> parts = Triple(parts.first, v, parts.third); dirty = true }
                    else -> parts.third to { v: String -> parts = Triple(parts.first, parts.second, v); dirty = true }
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = onChange,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(8.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    singleLine = false,
                )
                errorMessage?.let { msg ->
                    Text(
                        msg,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }

    if (showPresets) {
        AlertDialog(
            onDismissRequest = { showPresets = false },
            title = { Text("选择预设模板 / 未保存提示") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    GalleryTemplate.PRESETS.forEach { preset ->
                        TextButton(onClick = {
                            parts = GalleryTemplate.split(GalleryTemplate.presetCode(context, preset.id))
                            dirty = false
                            previewRevision++
                            errorMessage = null
                            showPresets = false
                        }) {
                            Text("${preset.name} — ${preset.desc}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPresets = false }) { Text("关闭") } },
        )
    }

    if (showUnsaved) {
        AlertDialog(
            onDismissRequest = { showUnsaved = false },
            title = { Text("模板尚未保存") },
            text = { Text("当前修改不会自动保存，是否放弃并退出？") },
            confirmButton = {
                TextButton(onClick = { showUnsaved = false; onDismiss() }) { Text("放弃并退出") }
            },
            dismissButton = {
                TextButton(onClick = { showUnsaved = false }) { Text("继续编辑") }
            },
        )
    }
}

private fun buildDemoImages(): List<GalleryDemoImage> = listOf(
    demoSvg("PAGE 01", "#1b2a4a", "#78d6ff", "星海夜航 · 序", 720, 1080),
    demoSvg("PAGE 02", "#2a1b3d", "#ffb86c", "信号来自远方", 720, 960),
    demoSvg("PAGE 03", "#12332b", "#8be9b0", "启航之前", 720, 1200),
)

private fun demoSvg(page: String, bg: String, accent: String, caption: String, w: Int, h: Int): GalleryDemoImage {
    val svg = """
        <svg xmlns="http://www.w3.org/2000/svg" width="$w" height="$h" viewBox="0 0 $w $h">
          <rect width="$w" height="$h" fill="$bg"/>
          <circle cx="${w * 0.72}" cy="${h * 0.22}" r="${w * 0.18}" fill="$accent" opacity="0.25"/>
          <circle cx="${w * 0.24}" cy="${h * 0.16}" r="4" fill="#fff" opacity="0.8"/>
          <circle cx="${w * 0.55}" cy="${h * 0.12}" r="3" fill="#fff" opacity="0.7"/>
          <circle cx="${w * 0.82}" cy="${h * 0.38}" r="3" fill="#fff" opacity="0.6"/>
          <rect x="48" y="48" width="${w - 96}" height="${h * 0.42}" rx="18" fill="#ffffff" opacity="0.08" stroke="$accent" stroke-opacity="0.55" stroke-width="3"/>
          <text x="${w / 2}" y="${h * 0.28}" text-anchor="middle" font-size="86" font-weight="700" fill="$accent" font-family="sans-serif">$page</text>
          <rect x="48" y="${h * 0.52}" width="${w - 96}" height="${h * 0.34}" rx="18" fill="#000000" opacity="0.24"/>
          <text x="${w / 2}" y="${h * 0.70}" text-anchor="middle" font-size="42" fill="#ffffff" font-family="sans-serif">$caption</text>
        </svg>
    """.trimIndent()
    val encoded = Base64.encodeToString(svg.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    return GalleryDemoImage("data:image/svg+xml;base64,$encoded", w, h, "$page.svg")
}


class GalleryTemplateEditorDialogFragment : ComposeDialogFragment() {
    var book: Book? = null
    var onSaved: (() -> Unit)? = null

    override val dialogWidth: Int = ViewGroup.LayoutParams.MATCH_PARENT
    override val dialogHeight: Int = ViewGroup.LayoutParams.MATCH_PARENT
    override val dialogGravity: Int = Gravity.CENTER

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                LegadoTheme {
                    val currentBook = book
                    if (currentBook != null) {
                        GalleryTemplateEditorDialog(
                            book = currentBook,
                            onDismiss = { dismissAllowingStateLoss() },
                            onSaved = { onSaved?.invoke() },
                        )
                    }
                }
            }
        }
    }
}
