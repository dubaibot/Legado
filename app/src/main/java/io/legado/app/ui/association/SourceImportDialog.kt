package io.legado.app.ui.association

import android.app.Application
import android.content.DialogInterface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jayway.jsonpath.JsonPath
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssSource
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.decompressed
import io.legado.app.help.http.newCallResponseBody
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.python.PyLoader
import io.legado.app.help.source.SourceHelp
import io.legado.app.model.RuleUpdate
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.compose.AppDialogFrame
import io.legado.app.ui.widget.compose.AppDialogSize
import io.legado.app.ui.widget.compose.AppDialogStyle
import io.legado.app.ui.widget.compose.ComposeDialogFragment
import io.legado.app.ui.widget.compose.LegadoMiuixActionButton
import io.legado.app.ui.widget.compose.LegadoMiuixCard
import io.legado.app.ui.widget.compose.LegadoMiuixPalette
import io.legado.app.ui.widget.compose.LegadoMiuixSwitch
import io.legado.app.ui.widget.compose.rememberAppDialogStyle
import io.legado.app.ui.widget.compose.toMiuixPalette
import io.legado.app.ui.widget.dialog.CodeDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.cnCompare
import io.legado.app.utils.fromJsonArrayOrObject
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.inputStream
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isJsonArray
import io.legado.app.utils.isJsonObject
import io.legado.app.utils.isUri
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SourceKind(val titleRes: Int) {
    BOOK_SOURCE(R.string.import_book_source),
    RSS_SOURCE(R.string.import_rss_source),
    PY_SOURCE(R.string.import_py_source)
}

private fun SourceKind.logName(): String = when (this) {
    SourceKind.BOOK_SOURCE -> "导入书源"
    SourceKind.RSS_SOURCE -> "导入RSS源"
    SourceKind.PY_SOURCE -> "导入py源"
}

data class PyImportRaw(
    val pluginId: String,
    val content: String,
    val meta: PyLoader.PyPluginMeta,
    val existingContent: String?,
)

enum class SourceStatus {
    NEW,
    UPDATE,
    EXIST
}

data class SourceDraft(
    val key: String,
    val name: String,
    val group: String,
    val comment: String?,
    val enabled: Boolean,
    val selected: Boolean,
    val status: SourceStatus,
    val localAvailable: Boolean,
    val localName: String?,
    val localGroup: String?,
    val localEnabled: Boolean?,
    val localLastUpdateTime: Long,
    val source: Any,
    val stateLabel: String? = null
)

data class SourceImportUiState(
    val loading: Boolean = false,
    val importing: Boolean = false,
    val error: String? = null,
    val drafts: List<SourceDraft> = emptyList(),
    val groups: List<String> = emptyList(),
    val showComment: Boolean = AppConfig.importShowComment,
    val keepName: Boolean = AppConfig.importKeepName,
    val keepGroup: Boolean = AppConfig.importKeepGroup,
    val keepEnable: Boolean = AppConfig.importKeepEnable,
    val enableLocate: Boolean = false,
    val bulkGroupName: String = "",
    val appendGroup: Boolean = false
)

class SourceImportViewModel(app: Application) : BaseViewModel(app) {

    private val _state = MutableStateFlow(SourceImportUiState())
    val state: StateFlow<SourceImportUiState> = _state.asStateFlow()

    private var kind: SourceKind = SourceKind.BOOK_SOURCE
    private var started = false

    fun start(kind: SourceKind, source: String) {
        if (started) return
        started = true
        this.kind = kind
        _state.update { it.copy(loading = true, error = null) }
        observeGroups(kind)
        execute {
            parseSources(kind, source).map { toDraft(kind, it) }
        }.onError {
            val message = "ImportError:${it.localizedMessage}"
            _state.update { it.copy(loading = false, error = message) }
            AppLog.put(
                message,
                it,
                dialogName = kind.logName()
            )
        }.onSuccess { drafts ->
            _state.update {
                it.copy(
                    loading = false,
                    error = if (drafts.isEmpty()) context.getString(R.string.wrong_format) else null,
                    drafts = drafts
                )
            }
        }
    }

    private fun observeGroups(kind: SourceKind) {
        viewModelScope.launch {
            if (kind == SourceKind.PY_SOURCE) {
                val groups = withContext(Dispatchers.IO) {
                    PyLoader.listInstalled()
                        .flatMap { plugin ->
                            plugin.meta.group.orEmpty()
                                .splitNotBlank(AppPattern.splitGroupRegex)
                                .toList()
                        }
                        .distinct()
                        .sortedWith { a, b -> a.cnCompare(b) }
                }
                _state.update { it.copy(groups = groups) }
                return@launch
            }
            val flow = if (kind == SourceKind.BOOK_SOURCE) {
                appDb.bookSourceDao.flowGroups()
            } else {
                appDb.rssSourceDao.flowGroups()
            }
            flow.catch { }.collect { groups ->
                _state.update { it.copy(groups = groups) }
            }
        }
    }

    private suspend fun parseSources(kind: SourceKind, text: String): List<Any> {
        if (kind == SourceKind.PY_SOURCE) return parsePy(text)
        val mText = text.trim()
        return when {
            mText.isJsonObject() -> {
                val sourceUrls = kotlin.runCatching {
                    JsonPath.parse(mText).read<List<String>>("$.sourceUrls")
                }.getOrNull()
                if (sourceUrls != null) {
                    val result = arrayListOf<Any>()
                    sourceUrls.forEach { result.addAll(fetchUrl(kind, it)) }
                    result
                } else {
                    parseJson(kind, mText)
                }
            }

            mText.isJsonArray() -> parseJson(kind, mText)

            mText.isAbsUrl() -> fetchUrl(kind, mText)

            mText.isUri() -> {
                val uri = Uri.parse(mText)
                uri.inputStream(context).getOrThrow().use { input ->
                    val content = input.reader().readText()
                    parseJson(kind, content)
                }
            }

            else -> throw NoStackTraceException(context.getString(R.string.wrong_format))
        }
    }

    private fun parsePy(text: String): List<PyImportRaw> {
        val mText = text.trim()
        val isUri = mText.isUri()
        val content = if (isUri) {
            val uri = Uri.parse(mText)
            uri.inputStream(context).getOrThrow().use { input ->
                input.reader().readText()
            }
        } else {
            text.removePrefix("\uFEFF")
        }
        if (content.isBlank()) {
            throw NoStackTraceException(context.getString(R.string.wrong_format))
        }
        val fileName = if (isUri) resolvePyFileName(Uri.parse(mText)) else null
        val rawId = fileName?.substringBeforeLast('.')?.trim().orEmpty()
        val pluginId = rawId.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "plugin" }
        val localMeta = PyLoader.getMeta(pluginId)
        val existingContent = PyLoader.getContent(pluginId)
        val parsedName = parsePyCommentName(content) ?: pluginId
        val baseMeta = localMeta ?: PyLoader.PyPluginMeta(id = pluginId)
        val meta = baseMeta.copy(
            id = pluginId,
            name = parsedName,
            group = baseMeta.group.orEmpty()
        )
        return listOf(PyImportRaw(pluginId, content, meta, existingContent))
    }

    private fun resolvePyFileName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    private fun parsePyCommentName(content: String): String? {
        val regex = Regex(
            "^#\\s*(?:name|插件名称)\\s*[:：]\\s*(.+)$",
            RegexOption.IGNORE_CASE
        )
        content.lineSequence().take(100).forEach { line ->
            val name = regex.find(line.trim())?.groupValues?.getOrNull(1)?.trim()
            if (!name.isNullOrEmpty()) return name
        }
        return null
    }

    private fun parseJson(kind: SourceKind, json: String): List<Any> {
        return when (kind) {
            SourceKind.BOOK_SOURCE -> {
                val list = GSON.fromJsonArrayOrObject<BookSource>(json).getOrThrow()
                val first = list.firstOrNull() ?: return emptyList()
                if (first.bookSourceUrl.isEmpty()) {
                    throw NoStackTraceException("不是书源")
                }
                list
            }

            SourceKind.RSS_SOURCE -> {
                val list = GSON.fromJsonArrayOrObject<RssSource>(json).getOrThrow()
                val first = list.firstOrNull() ?: return emptyList()
                if (first.sourceUrl.isEmpty()) {
                    throw NoStackTraceException("不是订阅源")
                }
                list
            }

            SourceKind.PY_SOURCE -> throw NoStackTraceException("不是py源")
        }
    }

    private suspend fun fetchUrl(kind: SourceKind, url: String): List<Any> {
        val cached: List<Any>? = if (kind == SourceKind.BOOK_SOURCE) {
            RuleUpdate.cacheBookSourceMap.remove(url)
        } else {
            RuleUpdate.cacheRssSourceMap.remove(url)
        }
        if (cached != null) return cached
        val text = okHttpClient.newCallResponseBody {
            if (url.endsWith("#requestWithoutUA")) {
                url(url.substringBeforeLast("#requestWithoutUA"))
                header(AppConst.UA_NAME, "null")
            } else {
                url(url)
            }
        }.decompressed().byteStream().use { body ->
            body.reader().readText()
        }
        return parseJson(kind, text)
    }

    private fun toDraft(kind: SourceKind, source: Any): SourceDraft {
        return when (kind) {
            SourceKind.BOOK_SOURCE -> {
                val item = source as BookSource
                val local = appDb.bookSourceDao.getBookSourcePart(item.bookSourceUrl)
                val localTime = local?.lastUpdateTime ?: 0L
                val status = when {
                    local == null -> SourceStatus.NEW
                    item.lastUpdateTime > localTime -> SourceStatus.UPDATE
                    else -> SourceStatus.EXIST
                }
                SourceDraft(
                    key = item.bookSourceUrl,
                    name = if (AppConfig.importKeepName && local != null) {
                        local.bookSourceName
                    } else {
                        item.bookSourceName
                    },
                    group = if (AppConfig.importKeepGroup && local != null) {
                        local.bookSourceGroup.orEmpty()
                    } else {
                        item.bookSourceGroup.orEmpty()
                    },
                    comment = item.bookSourceComment,
                    enabled = if (AppConfig.importKeepEnable && local != null) {
                        local.enabled
                    } else {
                        item.enabled
                    },
                    selected = status != SourceStatus.EXIST,
                    status = status,
                    localAvailable = local != null,
                    localName = local?.bookSourceName,
                    localGroup = local?.bookSourceGroup,
                    localEnabled = local?.enabled,
                    localLastUpdateTime = localTime,
                    source = item
                )
            }

            SourceKind.RSS_SOURCE -> {
                val item = source as RssSource
                val local = appDb.rssSourceDao.getByKey(item.sourceUrl)
                val localTime = local?.lastUpdateTime ?: 0L
                val status = when {
                    local == null -> SourceStatus.NEW
                    item.lastUpdateTime > localTime -> SourceStatus.UPDATE
                    else -> SourceStatus.EXIST
                }
                SourceDraft(
                    key = item.sourceUrl,
                    name = if (AppConfig.importKeepName && local != null) {
                        local.sourceName
                    } else {
                        item.sourceName
                    },
                    group = if (AppConfig.importKeepGroup && local != null) {
                        local.sourceGroup.orEmpty()
                    } else {
                        item.sourceGroup.orEmpty()
                    },
                    comment = item.sourceComment,
                    enabled = if (AppConfig.importKeepEnable && local != null) {
                        local.enabled
                    } else {
                        item.enabled
                    },
                    selected = status != SourceStatus.EXIST,
                    status = status,
                    localAvailable = local != null,
                    localName = local?.sourceName,
                    localGroup = local?.sourceGroup,
                    localEnabled = local?.enabled,
                    localLastUpdateTime = localTime,
                    source = item
                )
            }

            SourceKind.PY_SOURCE -> {
                val raw = source as PyImportRaw
                val local = PyLoader.getMeta(raw.pluginId)
                val status = when {
                    local == null -> SourceStatus.NEW
                    raw.existingContent == raw.content -> SourceStatus.EXIST
                    else -> SourceStatus.UPDATE
                }
                val localName = local?.name?.takeIf { it.isNotBlank() }
                val stateLabel = when (status) {
                    SourceStatus.NEW -> "新增"
                    SourceStatus.UPDATE -> "更新"
                    SourceStatus.EXIST -> "已有"
                }
                SourceDraft(
                    key = raw.pluginId,
                    name = localName ?: raw.meta.name,
                    group = if (AppConfig.importKeepGroup && local != null) {
                        local.group.orEmpty()
                    } else {
                        raw.meta.group.orEmpty()
                    },
                    comment = null,
                    enabled = true,
                    selected = status != SourceStatus.EXIST,
                    status = status,
                    localAvailable = local != null,
                    localName = localName,
                    localGroup = local?.group,
                    localEnabled = true,
                    localLastUpdateTime = 0L,
                    source = raw,
                    stateLabel = stateLabel
                )
            }
        }
    }

    fun toggleSelect(index: Int) {
        updateDraft(index) { it.copy(selected = !it.selected) }
    }

    fun setAllSelected(selected: Boolean) {
        _state.update { state ->
            state.copy(drafts = state.drafts.map { it.copy(selected = selected) })
        }
    }

    fun setName(index: Int, name: String) {
        updateDraft(index) { it.copy(name = name) }
    }

    fun setGroup(index: Int, group: String) {
        updateDraft(index) { it.copy(group = group) }
    }

    fun setEnabled(index: Int, enabled: Boolean) {
        updateDraft(index) { it.copy(enabled = enabled) }
    }

    fun setShowComment(value: Boolean) {
        AppConfig.importShowComment = value
        _state.update { it.copy(showComment = value) }
    }

    fun setKeepName(value: Boolean) {
        context.putPrefBoolean(PreferKey.importKeepName, value)
        _state.update { state ->
            state.copy(
                keepName = value,
                drafts = state.drafts.map { draft ->
                    val originalName = when (val source = draft.source) {
                        is BookSource -> source.bookSourceName
                        is RssSource -> source.sourceName
                        is PyImportRaw -> source.meta.name
                        else -> draft.name
                    }
                    draft.copy(
                        name = if (value && draft.localAvailable) {
                            draft.localName ?: originalName
                        } else {
                            originalName
                        }
                    )
                }
            )
        }
    }

    fun setKeepGroup(value: Boolean) {
        context.putPrefBoolean(PreferKey.importKeepGroup, value)
        _state.update { state ->
            state.copy(
                keepGroup = value,
                drafts = state.drafts.map { draft ->
                    val originalGroup = when (val source = draft.source) {
                        is BookSource -> source.bookSourceGroup.orEmpty()
                        is RssSource -> source.sourceGroup.orEmpty()
                        is PyImportRaw -> source.meta.group.orEmpty()
                        else -> draft.group
                    }
                    draft.copy(
                        group = if (value && draft.localAvailable) {
                            draft.localGroup ?: originalGroup
                        } else {
                            originalGroup
                        }
                    )
                }
            )
        }
    }

    fun setKeepEnable(value: Boolean) {
        AppConfig.importKeepEnable = value
        _state.update { state ->
            state.copy(
                keepEnable = value,
                drafts = state.drafts.map { draft ->
                    val originalEnabled = when (val source = draft.source) {
                        is BookSource -> source.enabled
                        is RssSource -> source.enabled
                        is PyImportRaw -> true
                        else -> draft.enabled
                    }
                    draft.copy(
                        enabled = if (value && draft.localAvailable) {
                            draft.localEnabled ?: originalEnabled
                        } else {
                            originalEnabled
                        }
                    )
                }
            )
        }
    }

    fun setEnableLocate(value: Boolean) {
        _state.update { it.copy(enableLocate = value) }
    }

    fun setBulkGroupName(value: String) {
        _state.update { it.copy(bulkGroupName = value) }
    }

    fun setAppendGroup(value: Boolean) {
        _state.update { it.copy(appendGroup = value) }
    }

    fun applyBulkGroup() {
        val group = _state.value.bulkGroupName.trim()
        if (group.isEmpty()) return
        applyGroupToSelected(group)
    }

    fun applyGroupName(group: String) {
        _state.update { it.copy(bulkGroupName = group) }
        applyGroupToSelected(group)
    }

    private fun applyGroupToSelected(group: String) {
        _state.update { state ->
            val add = state.appendGroup
            state.copy(
                drafts = state.drafts.map { draft ->
                    if (!draft.selected) {
                        draft
                    } else {
                        val newGroup = if (add) {
                            val groups = linkedSetOf<String>()
                            draft.group.splitNotBlank(AppPattern.splitGroupRegex).let { groups.addAll(it) }
                            groups.add(group)
                            groups.joinToString(",")
                        } else {
                            group
                        }
                        draft.copy(group = newGroup)
                    }
                }
            )
        }
    }

    fun updateSourceCode(index: Int, code: String) {
        val current = _state.value.drafts.getOrNull(index) ?: return
        when (current.source) {
            is BookSource -> {
                val parsed = GSON.fromJsonObject<BookSource>(code).getOrNull() ?: return
                _state.update { state ->
                    state.copy(
                        drafts = state.drafts.mapIndexed { i, draft ->
                            if (i != index) draft else draft.copy(
                                source = parsed,
                                name = parsed.bookSourceName,
                                group = parsed.bookSourceGroup.orEmpty(),
                                comment = parsed.bookSourceComment,
                                enabled = parsed.enabled
                            )
                        }
                    )
                }
            }

            is RssSource -> {
                val parsed = GSON.fromJsonObject<RssSource>(code).getOrNull() ?: return
                _state.update { state ->
                    state.copy(
                        drafts = state.drafts.mapIndexed { i, draft ->
                            if (i != index) draft else draft.copy(
                                source = parsed,
                                name = parsed.sourceName,
                                group = parsed.sourceGroup.orEmpty(),
                                comment = parsed.sourceComment,
                                enabled = parsed.enabled
                            )
                        }
                    )
                }
            }

            is PyImportRaw -> {
                _state.update { state ->
                    state.copy(
                        drafts = state.drafts.mapIndexed { i, draft ->
                            if (i != index) draft else draft.copy(
                                source = (draft.source as PyImportRaw).copy(content = code)
                            )
                        }
                    )
                }
            }
        }
    }

    fun sourceJson(index: Int): String? {
        return _state.value.drafts.getOrNull(index)?.let { draft ->
            when (val source = draft.source) {
                is PyImportRaw -> source.content
                else -> GSON.toJson(source)
            }
        }
    }

    fun importSelected(onDone: () -> Unit) {
        if (_state.value.importing) return
        _state.update { it.copy(importing = true) }
        execute {
            val state = _state.value
            when (kind) {
                SourceKind.BOOK_SOURCE -> {
                    val sources = state.drafts.mapNotNull { draft ->
                        if (!draft.selected) return@mapNotNull null
                        val item = draft.source as? BookSource ?: return@mapNotNull null
                        val local = appDb.bookSourceDao.getBookSourcePart(item.bookSourceUrl)
                        item.bookSourceName = if (state.keepName && local != null) {
                            local.bookSourceName
                        } else {
                            draft.name
                        }
                        item.bookSourceGroup = if (state.keepGroup && local != null) {
                            local.bookSourceGroup
                        } else {
                            draft.group
                        }
                        if (state.keepEnable && local != null) {
                            item.enabled = local.enabled
                            item.enabledExplore = local.enabledExplore
                        } else {
                            item.enabled = draft.enabled
                        }
                        if (local != null) {
                            item.customOrder = local.customOrder
                        }
                        item
                    }
                    SourceHelp.insertBookSource(*sources.toTypedArray())
                    ContentProcessor.upReplaceRules()
                }

                SourceKind.RSS_SOURCE -> {
                    val sources = state.drafts.mapNotNull { draft ->
                        if (!draft.selected) return@mapNotNull null
                        val item = draft.source as? RssSource ?: return@mapNotNull null
                        val local = appDb.rssSourceDao.getByKey(item.sourceUrl)
                        item.sourceName = if (state.keepName && local != null) {
                            local.sourceName
                        } else {
                            draft.name
                        }
                        item.sourceGroup = if (state.keepGroup && local != null) {
                            local.sourceGroup
                        } else {
                            draft.group
                        }
                        item.enabled = if (state.keepEnable && local != null) {
                            local.enabled
                        } else {
                            draft.enabled
                        }
                        if (local != null) {
                            item.customOrder = local.customOrder
                        }
                        item
                    }
                    SourceHelp.insertRssSource(*sources.toTypedArray())
                }

                SourceKind.PY_SOURCE -> {
                    state.drafts.forEach { draft ->
                        if (!draft.selected) return@forEach
                        val raw = draft.source as? PyImportRaw ?: return@forEach
                        val local = PyLoader.getMeta(raw.pluginId)
                        val name = if (state.keepName && local != null) {
                            local.name
                        } else {
                            draft.name
                        }
                        val group = if (state.keepGroup && local != null) {
                            local.group.orEmpty()
                        } else {
                            draft.group
                        }
                        val meta = raw.meta.copy(id = raw.pluginId, name = name, group = group)
                        if (!PyLoader.install(raw.pluginId, raw.content, meta)) {
                            throw NoStackTraceException("Py源导入失败：${raw.pluginId}")
                        }
                    }
                }
            }
        }.onError {
            val message = "ImportError:${it.localizedMessage}"
            _state.update { it.copy(importing = false, error = message) }
            AppLog.put(
                message,
                it,
                dialogName = kind.logName()
            )
        }.onFinally {
            _state.update { it.copy(importing = false) }
            onDone()
        }
    }

    private fun updateDraft(index: Int, transform: (SourceDraft) -> SourceDraft) {
        _state.update { state ->
            state.copy(
                drafts = state.drafts.mapIndexed { i, draft ->
                    if (i == index) transform(draft) else draft
                }
            )
        }
    }
}

class SourceImportDialog() : ComposeDialogFragment(), CodeDialog.Callback {

    private var onImportedCallback: (() -> Unit)? = null

    constructor(
        source: String,
        kind: SourceKind,
        finishOnDismiss: Boolean = false,
        onImported: (() -> Unit)? = null
    ) : this() {
        onImportedCallback = onImported
        arguments = Bundle().apply {
            putString(KEY_SOURCE, source)
            putString(KEY_KIND, kind.name)
            putBoolean(KEY_FINISH_ON_DISMISS, finishOnDismiss)
        }
    }

    fun setResultRequest(requestKey: String) {
        arguments?.putString(KEY_RESULT_REQUEST, requestKey)
    }

    private val viewModel by viewModels<SourceImportViewModel>()

    private val kind: SourceKind
        get() = arguments?.getString(KEY_KIND)
            ?.let { runCatching { SourceKind.valueOf(it) }.getOrNull() }
            ?: SourceKind.BOOK_SOURCE

    private val finishOnDismiss: Boolean
        get() = arguments?.getBoolean(KEY_FINISH_ON_DISMISS) == true

    private val canShowLocate: Boolean
        get() = !finishOnDismiss && kind != SourceKind.PY_SOURCE

    override val dialogSize: AppDialogSize = AppDialogSize.Wide

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val source = arguments?.getString(KEY_SOURCE)
        if (source.isNullOrEmpty()) {
            dismissAllowingStateLoss()
            return ComposeView(requireContext())
        }
        viewModel.start(kind, source)
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                LegadoTheme {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    SourceImportDialogContent(
                        kind = kind,
                        state = state,
                        canShowLocate = canShowLocate,
                        onDismiss = { dismissAllowingStateLoss() },
                        onImport = {
                            viewModel.importSelected {
                                onImportedCallback?.invoke()
                                dismissAllowingStateLoss()
                            }
                        },
                        onToggleSelect = viewModel::toggleSelect,
                        onSetAllSelected = viewModel::setAllSelected,
                        onShowCommentChange = viewModel::setShowComment,
                        onKeepNameChange = viewModel::setKeepName,
                        onKeepGroupChange = viewModel::setKeepGroup,
                        onKeepEnableChange = viewModel::setKeepEnable,
                        onLocateEnabledChange = viewModel::setEnableLocate,
                        onNameChange = viewModel::setName,
                        onGroupChange = viewModel::setGroup,
                        onEnabledChange = viewModel::setEnabled,
                        onBulkGroupChange = viewModel::setBulkGroupName,
                        onAppendGroupChange = viewModel::setAppendGroup,
                        onApplyBulkGroup = viewModel::applyBulkGroup,
                        onSelectGroup = viewModel::applyGroupName,
                        onOpenCode = { index ->
                            viewModel.sourceJson(index)?.let { json ->
                                showDialogFragment(
                                    CodeDialog(
                                        json,
                                        disableEdit = false,
                                        requestId = index.toString()
                                    )
                                )
                            }
                        },
                        onLocate = { _, url, name ->
                            when (kind) {
                                SourceKind.BOOK_SOURCE -> {
                                    AppLog.put("点击定位图标: url=$url, name=$name")
                                    startActivity<BookSourceActivity> {
                                        putExtra("locateSourceUrl", url)
                                        putExtra("locateSourceName", name)
                                    }
                                }

                                SourceKind.RSS_SOURCE -> {
                                    AppLog.put("点击定位订阅源图标: url=$url, name=$name")
                                    startActivity<RssSourceActivity> {
                                        putExtra("locateSourceUrl", url)
                                        putExtra("locateSourceName", name)
                                    }
                                }

                                SourceKind.PY_SOURCE -> Unit
                            }
                            dismissAllowingStateLoss()
                        }
                    )
                }
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (finishOnDismiss) {
            activity?.finish()
        }
        arguments?.getString(KEY_RESULT_REQUEST)?.let { requestKey ->
            parentFragmentManager.setFragmentResult(requestKey, Bundle.EMPTY)
        }
    }

    override fun onCodeSave(code: String, requestId: String?) {
        val index = requestId?.toIntOrNull() ?: return
        viewModel.updateSourceCode(index, code)
    }

    companion object {
        private const val KEY_SOURCE = "source"
        private const val KEY_KIND = "kind"
        private const val KEY_FINISH_ON_DISMISS = "finishOnDismiss"
        private const val KEY_RESULT_REQUEST = "resultRequest"
    }
}

private const val PY_IMPORT_REQUEST_PREFIX = "confirm_py_imports_result"

fun Fragment.confirmPyImports(uris: List<Uri>, onImported: () -> Unit = {}) {
    val pending = uris.filter { it.toString().isNotBlank() }
    if (pending.isEmpty()) {
        onImported()
        return
    }
    val requestKey = "${PY_IMPORT_REQUEST_PREFIX}_${System.nanoTime()}"
    var index = 0
    fun showNext() {
        if (!isAdded) {
            childFragmentManager.clearFragmentResultListener(requestKey)
            onImported()
            return
        }
        if (index >= pending.size) {
            childFragmentManager.clearFragmentResultListener(requestKey)
            onImported()
            return
        }
        val uri = pending[index++]
        val dialog = SourceImportDialog(uri.toString(), SourceKind.PY_SOURCE).apply {
            setResultRequest(requestKey)
        }
        dialog.show(childFragmentManager, "SourceImportDialog_py_${index}")
    }
    childFragmentManager.setFragmentResultListener(requestKey, this) { _, _ ->
        Handler(Looper.getMainLooper()).post { showNext() }
    }
    showNext()
}

fun AppCompatActivity.confirmPyImports(uris: List<Uri>, onImported: () -> Unit = {}) {
    val pending = uris.filter { it.toString().isNotBlank() }
    if (pending.isEmpty()) {
        onImported()
        return
    }
    val requestKey = "${PY_IMPORT_REQUEST_PREFIX}_${System.nanoTime()}"
    var index = 0
    fun showNext() {
        if (isFinishing || isDestroyed) {
            supportFragmentManager.clearFragmentResultListener(requestKey)
            onImported()
            return
        }
        if (index >= pending.size) {
            supportFragmentManager.clearFragmentResultListener(requestKey)
            onImported()
            return
        }
        val uri = pending[index++]
        val dialog = SourceImportDialog(uri.toString(), SourceKind.PY_SOURCE).apply {
            setResultRequest(requestKey)
        }
        dialog.show(supportFragmentManager, "SourceImportDialog_py_${index}")
    }
    supportFragmentManager.setFragmentResultListener(requestKey, this) { _, _ ->
        Handler(Looper.getMainLooper()).post { showNext() }
    }
    showNext()
}

@Composable
private fun SourceImportDialogContent(
    kind: SourceKind,
    state: SourceImportUiState,
    canShowLocate: Boolean,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
    onToggleSelect: (Int) -> Unit,
    onSetAllSelected: (Boolean) -> Unit,
    onShowCommentChange: (Boolean) -> Unit,
    onKeepNameChange: (Boolean) -> Unit,
    onKeepGroupChange: (Boolean) -> Unit,
    onKeepEnableChange: (Boolean) -> Unit,
    onLocateEnabledChange: (Boolean) -> Unit,
    onNameChange: (Int, String) -> Unit,
    onGroupChange: (Int, String) -> Unit,
    onEnabledChange: (Int, Boolean) -> Unit,
    onBulkGroupChange: (String) -> Unit,
    onAppendGroupChange: (Boolean) -> Unit,
    onApplyBulkGroup: () -> Unit,
    onSelectGroup: (String) -> Unit,
    onOpenCode: (Int) -> Unit,
    onLocate: (Int, String, String) -> Unit
) {
    val style = rememberAppDialogStyle()
    val palette = style.toMiuixPalette()
    val title = stringResource(kind.titleRes)
    val selectedCount = state.drafts.count { it.selected }
    val allSelected = state.drafts.isNotEmpty() && selectedCount == state.drafts.size
    AppDialogFrame(
        title = title,
        scrollContent = false,
        content = {
            when {
                state.loading || state.importing -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                }

                state.error != null -> {
                    Text(
                        text = state.error.orEmpty(),
                        color = palette.danger,
                        fontSize = 13.sp
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.multi_select_selected_count,
                                        selectedCount,
                                        state.drafts.size
                                    ),
                                    color = style.primaryText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                LegadoMiuixActionButton(
                                    text = if (allSelected) {
                                        stringResource(
                                            R.string.select_cancel_count,
                                            selectedCount,
                                            state.drafts.size
                                        )
                                    } else {
                                        stringResource(R.string.select_all)
                                    },
                                    palette = palette,
                                    onClick = { onSetAllSelected(!allSelected) },
                                    cornerRadius = style.actionRadius,
                                    minWidth = 64.dp,
                                    minHeight = 34.dp
                                )
                            }
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                OptionSwitchRow(
                                    label = stringResource(R.string.show_source_comment),
                                    checked = state.showComment,
                                    onCheckedChange = onShowCommentChange,
                                    style = style,
                                    palette = palette
                                )
                                OptionSwitchRow(
                                    label = stringResource(R.string.keep_original_name),
                                    checked = state.keepName,
                                    onCheckedChange = onKeepNameChange,
                                    style = style,
                                    palette = palette
                                )
                                OptionSwitchRow(
                                    label = stringResource(R.string.keep_group),
                                    checked = state.keepGroup,
                                    onCheckedChange = onKeepGroupChange,
                                    style = style,
                                    palette = palette
                                )
                                OptionSwitchRow(
                                    label = stringResource(R.string.keep_enable),
                                    checked = state.keepEnable,
                                    onCheckedChange = onKeepEnableChange,
                                    style = style,
                                    palette = palette
                                )
                                if (canShowLocate) {
                                    OptionSwitchRow(
                                        label = stringResource(R.string.enable_locate),
                                        checked = state.enableLocate,
                                        onCheckedChange = onLocateEnabledChange,
                                        style = style,
                                        palette = palette
                                    )
                                }
                            }
                        }
                        item {
                            BulkGroupSection(
                                state = state,
                                style = style,
                                palette = palette,
                                onBulkGroupChange = onBulkGroupChange,
                                onAppendGroupChange = onAppendGroupChange,
                                onApplyBulkGroup = onApplyBulkGroup,
                                onSelectGroup = onSelectGroup
                            )
                        }
                        itemsIndexed(
                            items = state.drafts,
                            key = { index, draft -> "${draft.key}#$index" }
                        ) { index, draft ->
                            DraftItemCard(
                                index = index,
                                draft = draft,
                                kind = kind,
                                showComment = state.showComment,
                                enableLocate = state.enableLocate,
                                canShowLocate = canShowLocate,
                                style = style,
                                palette = palette,
                                onToggleSelect = onToggleSelect,
                                onNameChange = onNameChange,
                                onGroupChange = onGroupChange,
                                onEnabledChange = onEnabledChange,
                                onOpenCode = onOpenCode,
                                onLocate = onLocate
                            )
                        }
                    }
                }
            }
        },
        actions = {
            LegadoMiuixActionButton(
                text = stringResource(R.string.cancel),
                palette = palette,
                onClick = onDismiss,
                cornerRadius = style.actionRadius
            )
            if (!state.loading && !state.importing && state.drafts.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                LegadoMiuixActionButton(
                    text = stringResource(R.string.import_str),
                    palette = palette,
                    onClick = onImport,
                    primary = true,
                    cornerRadius = style.actionRadius
                )
            }
        }
    )
}

@Composable
private fun OptionSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    style: AppDialogStyle,
    palette: LegadoMiuixPalette
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = style.primaryText,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        LegadoMiuixSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette
        )
    }
}

@Composable
private fun BulkGroupSection(
    state: SourceImportUiState,
    style: AppDialogStyle,
    palette: LegadoMiuixPalette,
    onBulkGroupChange: (String) -> Unit,
    onAppendGroupChange: (Boolean) -> Unit,
    onApplyBulkGroup: () -> Unit,
    onSelectGroup: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ImportTextField(
                value = state.bulkGroupName,
                onValueChange = onBulkGroupChange,
                label = stringResource(R.string.group_name),
                style = style,
                modifier = Modifier.weight(1f)
            )
            LegadoMiuixActionButton(
                text = stringResource(R.string.apply),
                palette = palette,
                onClick = onApplyBulkGroup,
                cornerRadius = style.actionRadius,
                minWidth = 60.dp,
                minHeight = 40.dp
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.add_group),
                    color = style.primaryText,
                    fontSize = 12.sp
                )
                Text(
                    text = stringResource(R.string.custom_group_summary),
                    color = style.secondaryText,
                    fontSize = 10.sp
                )
            }
            LegadoMiuixSwitch(
                checked = state.appendGroup,
                onCheckedChange = onAppendGroupChange,
                palette = palette
            )
        }
        if (state.groups.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.groups.forEach { group ->
                    LegadoMiuixActionButton(
                        text = group,
                        palette = palette,
                        onClick = { onSelectGroup(group) },
                        cornerRadius = style.actionRadius,
                        minWidth = 48.dp,
                        minHeight = 32.dp,
                        insidePadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DraftItemCard(
    index: Int,
    draft: SourceDraft,
    kind: SourceKind,
    showComment: Boolean,
    enableLocate: Boolean,
    canShowLocate: Boolean,
    style: AppDialogStyle,
    palette: LegadoMiuixPalette,
    onToggleSelect: (Int) -> Unit,
    onNameChange: (Int, String) -> Unit,
    onGroupChange: (Int, String) -> Unit,
    onEnabledChange: (Int, Boolean) -> Unit,
    onOpenCode: (Int) -> Unit,
    onLocate: (Int, String, String) -> Unit
) {
    var commentExpanded by remember(draft.key) { mutableStateOf(false) }
    LegadoMiuixCard(
        modifier = Modifier.fillMaxWidth(),
        color = style.fieldSurface,
        contentColor = style.primaryText,
        cornerRadius = style.actionRadius,
        insidePadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Checkbox(
                checked = draft.selected,
                onCheckedChange = { onToggleSelect(index) },
                colors = CheckboxDefaults.colors(
                    checkedColor = palette.accent,
                    uncheckedColor = palette.secondaryText,
                    checkmarkColor = palette.onAccent
                )
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val statusRes = when (draft.status) {
                        SourceStatus.NEW -> R.string.import_status_new
                        SourceStatus.UPDATE -> R.string.import_status_update
                        SourceStatus.EXIST -> R.string.import_status_exist
                    }
                    val statusColor = when (draft.status) {
                        SourceStatus.NEW, SourceStatus.UPDATE -> style.accent
                        SourceStatus.EXIST -> style.secondaryText
                    }
                    Text(
                        text = draft.stateLabel ?: stringResource(statusRes),
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .background(
                                color = statusColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (canShowLocate && enableLocate && draft.localAvailable) {
                        val localName = draft.localName?.ifBlank { draft.name } ?: draft.name
                        IconButton(
                            onClick = { onLocate(index, draft.key, localName) }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_locate),
                                contentDescription = stringResource(R.string.enable_locate),
                                tint = style.accent
                            )
                        }
                    }
                    LegadoMiuixActionButton(
                        text = stringResource(R.string.open),
                        palette = palette,
                        onClick = { onOpenCode(index) },
                        cornerRadius = style.actionRadius,
                        minWidth = 52.dp,
                        minHeight = 32.dp,
                        insidePadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                ImportTextField(
                    value = draft.name,
                    onValueChange = { onNameChange(index, it) },
                    label = stringResource(R.string.source_name),
                    style = style
                )
                ImportTextField(
                    value = draft.group,
                    onValueChange = { onGroupChange(index, it) },
                    label = stringResource(R.string.group_name),
                    style = style
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.enabled),
                        color = style.secondaryText,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    LegadoMiuixSwitch(
                        checked = draft.enabled,
                        onCheckedChange = { onEnabledChange(index, it) },
                        palette = palette
                    )
                }
                if (showComment && !draft.comment.isNullOrBlank()) {
                    Text(
                        text = draft.comment,
                        color = style.secondaryText,
                        fontSize = 12.sp,
                        maxLines = if (commentExpanded) 39 else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { commentExpanded = !commentExpanded }
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    style: AppDialogStyle,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                fontSize = 12.sp
            )
        },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = style.accent,
            unfocusedBorderColor = style.stroke,
            focusedTextColor = style.primaryText,
            unfocusedTextColor = style.primaryText,
            cursorColor = style.accent,
            focusedLabelColor = style.secondaryText,
            unfocusedLabelColor = style.secondaryText
        )
    )
}
