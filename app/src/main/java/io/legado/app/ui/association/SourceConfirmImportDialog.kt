package io.legado.app.ui.association

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.constant.AppConst
import io.legado.app.help.http.okHttpClient
import io.legado.app.ui.main.homepage.HomepageImportDialog
import io.legado.app.ui.main.homepage.ImportSourceDraft
import io.legado.app.ui.main.homepage.ImportedSourceNotice
import io.legado.app.ui.main.homepage.buildPyDraft
import io.legado.app.ui.main.homepage.isPySourceText
import io.legado.app.ui.widget.components.dialog.AppAdaptiveDialog
import io.legado.app.ui.widget.components.dialog.BaseComposeDialogFragment
import io.legado.app.utils.isAbsUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 书源 / 订阅源 / py 源统一导入确认弹窗。
 *
 * 与首页「网络导入」使用同一套确认界面 [HomepageImportDialog]：展示待导入的草稿列表，
 * 可修改名称和分组。导入成功后统一显示「打开刚导入源」提示（3 秒自动取消、连续导入仅提示最后一个）。
 */
class SourceConfirmImportDialog(
    contents: List<String> = emptyList(),
    pyDrafts: List<ImportSourceDraft> = emptyList(),
    source: String? = null,
    finishOnDismiss: Boolean = false,
    private val useHostPrompt: Boolean = false,
    private val onImported: ((String, String, String, Int) -> Unit)? = null,
    private val onClosed: (() -> Unit)? = null,
) : BaseComposeDialogFragment() {

    init {
        arguments = Bundle().apply {
            putStringArrayList(ARG_CONTENTS, ArrayList(contents))
            putStringArrayList(ARG_PY_CONTENTS, ArrayList(pyDrafts.map { it.code }))
            putStringArrayList(ARG_PY_PLUGIN_IDS, ArrayList(pyDrafts.map { it.pluginId }))
            putString(ARG_SOURCE, source)
            putBoolean(ARG_FINISH_ON_DISMISS, finishOnDismiss)
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
    }

    @Composable
    override fun DialogContent() {
        val args = arguments ?: return
        val initialContents = remember {
            args.getStringArrayList(ARG_CONTENTS).orEmpty()
        }
        val initialPyDrafts = remember(args) {
            val codes = args.getStringArrayList(ARG_PY_CONTENTS).orEmpty()
            val ids = args.getStringArrayList(ARG_PY_PLUGIN_IDS).orEmpty()
            codes.mapIndexed { index, code ->
                buildPyDraft(code, ids.getOrNull(index).orEmpty(), "", index)
            }
        }
        val source = args.getString(ARG_SOURCE)
        val finishOnDismiss = args.getBoolean(ARG_FINISH_ON_DISMISS)
        var resolvedContents by remember { mutableStateOf(initialContents) }
        var resolvedPyDrafts by remember { mutableStateOf(initialPyDrafts) }
        var parsing by remember { mutableStateOf(!source.isNullOrBlank()) }

        LaunchedEffect(source) {
            val ctx = context ?: return@LaunchedEffect
            if (source.isNullOrBlank()) return@LaunchedEffect
            val resolved = resolveImportSource(ctx, source)
            resolvedContents = resolved.first
            resolvedPyDrafts = resolved.second
            parsing = false
        }

        if (parsing) {
            AppAdaptiveDialog(
                title = "导入",
                onDismiss = {
                    dismissAllowingStateLoss()
                    if (finishOnDismiss) activity?.finish()
                },
                buttons = {
                    TextButton(onClick = {
                        dismissAllowingStateLoss()
                        if (finishOnDismiss) activity?.finish()
                    }) { Text("取消") }
                },
            ) {
                Text("正在解析源内容…", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
            }
            return
        }

        fun closeOnCancel() {
            onClosed?.invoke()
            dismissAllowingStateLoss()
            if (finishOnDismiss) {
                activity?.finish()
            }
        }

        fun finishAfterPrompt(notice: ImportedSourceNotice) {
            onImported?.invoke(notice.type, notice.key, notice.name, notice.count)
            if (useHostPrompt) {
                ImportedSourcePromptStore.show(notice.type, notice.key, notice.name, notice.count)
            } else {
                dismissAllowingStateLoss()
                ImportedSourcePromptDialogFragment.show(
                    parentFragmentManager,
                    notice,
                    onFinished = { if (finishOnDismiss) activity?.finish() },
                )
            }
        }

        if (resolvedContents.isEmpty() && resolvedPyDrafts.isEmpty()) {
            AppAdaptiveDialog(
                title = "导入",
                onDismiss = { closeOnCancel() },
                buttons = {
                    TextButton(onClick = { closeOnCancel() }) { Text("取消") }
                },
            ) {
                Text(
                    text = "未识别到书源、订阅源或 py 源",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            return
        }

        HomepageImportDialog(
            onDismiss = { closeOnCancel() },
            onImported = { type, key, name, count ->
                finishAfterPrompt(ImportedSourceNotice(type, key, name, count))
            },
            initialContents = resolvedContents,
            initialPyDrafts = resolvedPyDrafts,
            confirmOnly = true,
        )
    }

    companion object {
        private const val ARG_CONTENTS = "contents"
        private const val ARG_PY_CONTENTS = "pyContents"
        private const val ARG_PY_PLUGIN_IDS = "pyPluginIds"
        private const val ARG_SOURCE = "source"
        private const val ARG_FINISH_ON_DISMISS = "finishOnDismiss"
    }
}

/**
 * 将任意导入输入（URL / content/file Uri / JSON / 含 sourceUrls 的订阅索引 / py 源码）
 * 解析为统一确认弹窗所需的 JSON 文本与 py 草稿。
 */
private suspend fun resolveImportSource(
    context: Context,
    source: String,
): Pair<List<String>, List<ImportSourceDraft>> = withContext(Dispatchers.IO) {
    val raw = source.trim()
    if (raw.isBlank()) return@withContext emptyList<String>() to emptyList()

    suspend fun parseText(text: String, pluginId: String? = null): Pair<List<String>, List<ImportSourceDraft>> {
        val mText = text.trim().removePrefix("\uFEFF")
        if (mText.isBlank()) return emptyList<String>() to emptyList<ImportSourceDraft>()
        if (isPySourceText(mText)) {
            return emptyList<String>() to listOf(buildPyDraft(mText, pluginId ?: "plugin", "", 0))
        }
        val element = runCatching { JsonParser.parseString(mText) }.getOrNull()
        if (element is JsonObject || element is JsonArray) {
            val sourceUrls = if (element is JsonObject) {
                runCatching { element.getAsJsonArray("sourceUrls") }
                    .getOrNull()
                    ?.mapNotNull { runCatching { it.asString }.getOrNull() }
                    .orEmpty()
            } else {
                emptyList<String>()
            }
            if (sourceUrls.isNotEmpty()) {
                val fetched = sourceUrls.mapNotNull { url ->
                    runCatching { fetchImportText(url) }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                }
                return fetched to emptyList<ImportSourceDraft>()
            }
            return listOf(mText) to emptyList<ImportSourceDraft>()
        }
        return emptyList<String>() to emptyList<ImportSourceDraft>()
    }

    when {
        raw.isAbsUrl() -> {
            val text = fetchImportText(raw)
            parseText(text, pluginIdFromUrl(raw))
        }

        raw.startsWith("content://") || raw.startsWith("file://") -> {
            val uri = Uri.parse(raw)
            val name = runCatching {
                context.contentResolver.query(
                    uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    it.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull() ?: runCatching {
                uri.path?.let { java.io.File(it).readText(Charsets.UTF_8) }
            }.getOrNull().orEmpty()
            val pluginId = name?.substringBeforeLast('.')
                ?.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                ?.takeIf { it.isNotBlank() }
            parseText(text, pluginId)
        }

        else -> parseText(raw)
    }
}

private fun pluginIdFromUrl(url: String): String? {
    val path = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
    if (!path.endsWith(".py", ignoreCase = true)) return null
    return path.substringBeforeLast('.')
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .ifBlank { "plugin" }
}

private suspend fun fetchImportText(url: String): String = withContext(Dispatchers.IO) {
    val actualUrl = url.removeSuffix("#requestWithoutUA")
    val noUa = actualUrl != url
    okHttpClient.newBuilder()
        .callTimeout(8, TimeUnit.SECONDS)
        .build()
        .newCall(
            Request.Builder().url(actualUrl).apply {
                if (noUa) header(AppConst.UA_NAME, "null")
            }.build()
        ).execute().use { resp ->
            resp.body?.string().orEmpty()
        }
}
