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
