package io.legado.app.ui.main.discovery

import io.legado.app.ui.widget.icons.AppIcons

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AlertDialog as AppAlertDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseComposeActivity
import io.legado.app.constant.AppPattern
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.RssSource
import io.legado.app.data.video.SourceType
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.DefaultData
import io.legado.app.help.DirectLinkUpload
import io.legado.app.lib.dialogs.alert
import io.legado.app.utils.StringUtils
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.sendToClip
import io.legado.app.model.CheckSource
import io.legado.app.model.Debug
import io.legado.app.ui.book.source.check.CheckSourceActivity
import io.legado.app.lib.theme.view.ThemeCheckBox
import io.legado.app.lib.theme.view.ThemeSwitch
import io.legado.app.ui.association.ImportedSourcePromptDialogFragment
import io.legado.app.ui.association.SourceConfirmImportDialog
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.search.SearchPill
import io.legado.app.ui.book.source.debug.BookSourceDebugActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.config.CheckSourceConfig
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.file.LocalSourceImport
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.main.homepage.HomeSourceManagementStore
import io.legado.app.ui.main.homepage.HomepageImportDialog
import io.legado.app.ui.main.homepage.HomepageQuickSourceStore
import io.legado.app.ui.main.homepage.ImportedSourceNotice
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.widget.compose.AppManagementAction
import io.legado.app.ui.widget.compose.AppManagementMenuAction
import io.legado.app.ui.widget.compose.AppManagementScaffold
import io.legado.app.utils.ACache
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.cnCompare
import io.legado.app.utils.normalizeFileName
import io.legado.app.utils.observeEvent
import io.legado.app.utils.share
import io.legado.app.utils.showHelp
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.SourceGroupName
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private const val ALL_TAB = "ALL"
private const val FILTER_ENABLED = "#enabled"
private const val FILTER_DISABLED = "#disabled"
private const val FILTER_LOGIN = "#login"
private const val FILTER_ENABLED_EXPLORE = "#enabledExplore"
private const val FILTER_DISABLED_EXPLORE = "#disabledExplore"
private const val IMPORT_BOOK_RECORD_KEY = "bookSourceRecordKey"
private const val IMPORT_RSS_RECORD_KEY = "rssSourceRecordKey"

class SourceManageActivity : BaseComposeActivity() {

    private enum class SourceTab(val labelRes: Int) {
        BOOK(R.string.book_source),
        RSS(R.string.rss_source),
        PY(R.string.py_source),
    }

    private data class SourceRow(
        val key: String,
        val name: String,
        val detail: String,
        /** 分类栏显示 / 匹配用的分组名（已清洗装饰符号） */
        val groups: List<String>,
        /** 源里实际保存的分组名，写回数据库时使用，避免顺带改动用户原有命名 */
        val rawGroups: List<String> = emptyList(),
        val enabled: Boolean,
        val hasLogin: Boolean = false,
        val updatedTime: Long = 0,
        val bookUrl: String? = null,
        val rssUrl: String? = null,
        val homeSource: HomeSourceManagementStore.Source? = null,
        val sourceComment: String = "",
        val weight: Int = 0,
        val respondTime: Long = 0,
        val hasExploreUrl: Boolean = false,
        val enabledExplore: Boolean = true,
        val host: String? = null,
        val bookPart: BookSourcePart? = null,
    )

    // BookSourcePart.equals 仅比较 URL，必须接收启用状态和分组变化后的新快照。
    private var books by mutableStateOf<List<BookSourcePart>>(emptyList(), neverEqualPolicy())
    private var rssSources by mutableStateOf<List<RssSource>>(emptyList())
    private var bookGroups by mutableStateOf<List<String>>(emptyList())
    private var rssGroups by mutableStateOf<List<String>>(emptyList())
    private var homeSources by mutableStateOf<List<HomeSourceManagementStore.Source>>(emptyList())
    private var homeGroups by mutableStateOf<Map<SourceTab, HomeSourceManagementStore.Groups>>(emptyMap())
    private var bookComments by mutableStateOf<Map<String, String>>(emptyMap())
    private var checkRunning by mutableStateOf(false)
    private var checkMessage by mutableStateOf<String?>(null)
    private var checkRefreshTick by mutableIntStateOf(0)
    private var pendingFailureFilter by mutableStateOf(false)
    private var checkRefreshJob: Job? = null
    private var groupOperationBusy by mutableStateOf(false)
    private var groupOperationError by mutableStateOf<String?>(null)
    private var showHomepageImport by mutableStateOf(false)
    private var homepageImportInitialText by mutableStateOf("")
    private val qrResult = registerForActivityResult(QrCodeResult()) { text ->
        text?.takeIf(String::isNotBlank)?.let {
            homepageImportInitialText = it
            showHomepageImport = true
        }
    }
    private val importDoc = registerForActivityResult(HandleFileContract()) { result ->
        val uris = (result.uris + listOfNotNull(result.uri)).distinct()
        if (uris.isEmpty()) return@registerForActivityResult
        lifecycleScope.launch {
            try {
                val prepared = LocalSourceImport.prepareUris(this@SourceManageActivity, uris)
                if (prepared.totalCount > 0) {
                    showDialogFragment(
                        SourceConfirmImportDialog(
                            contents = prepared.contents,
                            pyDrafts = prepared.pyDrafts,
                            onImported = { _, _, _, _ ->
                                lifecycleScope.launch { refreshHomeSources() }
                            },
                        )
                    )
                } else {
                    Toast.makeText(
                        this@SourceManageActivity,
                        if (prepared.failedCount > 0) {
                            "导入失败：${prepared.failedCount} 个文件无法识别"
                        } else {
                            "未选择有效文件"
                        },
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(
                    this@SourceManageActivity,
                    e.localizedMessage ?: "导入失败，请重试",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    private var lastExportIsRss: Boolean = false

    private val exportResult = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            alert(R.string.export_success) {
                val url = uri.toString()
                if (url.isAbsUrl()) {
                    setMessage(DirectLinkUpload.getSummary())
                    val time = System.currentTimeMillis()
                    shibboleth {
                        val shibbolethType = if (lastExportIsRss) StringUtils.RSS_SOURCE else StringUtils.BOOK_SOURCE
                        val shibbolethUrl = StringUtils.toShibboleth(url, shibbolethType, time)
                        alert(R.string.shibboleth) {
                            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                                editView.setText(shibbolethUrl)
                            }
                            customView { alertBinding.root }
                            okButton {
                                sendToClip(shibbolethUrl)
                            }
                        }
                    }
                }
                val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                    editView.hint = getString(R.string.path)
                    editView.setText(url)
                }
                customView { alertBinding.root }
                okButton {
                    sendToClip(url)
                }
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        lifecycleScope.launch {
            launch {
                combine(
                    appDb.bookSourceDao.flowAll(),
                    appDb.rssSourceDao.flowAll(),
                    appDb.bookSourceDao.flowGroups(),
                    appDb.rssSourceDao.flowGroups(),
                ) { bookList, rssList, bookGroupList, rssGroupList ->
                    SourceSnapshot(bookList, rssList, bookGroupList, rssGroupList)
                }.collect { snapshot ->
                    books = snapshot.books
                    rssSources = snapshot.rss
                    bookGroups = snapshot.bookGroups
                    rssGroups = snapshot.rssGroups
                    bookComments = withContext(Dispatchers.IO) {
                        appDb.bookSourceDao.getAllSources().associate {
                            it.bookSourceUrl to (it.bookSourceComment ?: "")
                        }
                    }
                }
            }
        }
        if (Debug.isChecking) {
            keepScreenOn(true)
            checkRunning = true
            CheckSource.resume(this)
            startCheckMessageRefresh()
        }
    }

    override fun observeLiveBus() {
        observeEvent<String>(EventBus.CHECK_SOURCE) { msg ->
            checkMessage = msg
            if (checkRunning) {
                startCheckMessageRefresh()
            }
        }
        observeEvent<Int>(EventBus.CHECK_SOURCE_DONE) {
            keepScreenOn(false)
            checkRunning = false
            checkMessage = null
            checkRefreshTick++
            pendingFailureFilter = bookGroups.any { it.contains("失效") }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!Debug.isChecking) {
            Debug.debugMessageMap.clear()
        }
    }

    private fun keepScreenOn(on: Boolean) {
        val isScreenOn =
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        if (on == isScreenOn) return
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun startCheckMessageRefresh() {
        checkRefreshJob?.cancel()
        checkRefreshJob = lifecycleScope.launch {
            while (isActive && checkRunning) {
                checkRefreshTick++
                delay(300L)
            }
            checkRefreshTick++
        }
    }

    private fun checkSource(urls: List<String>) {
        if (urls.isEmpty()) {
            Toast.makeText(this, "所选源暂不支持校验", Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = alert(titleResource = R.string.search_book_key) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "search word"
                editView.setText(CheckSource.keyword)
            }
            customView { alertBinding.root }
            okButton {
                keepScreenOn(true)
                alertBinding.editView.text?.toString()?.let {
                    if (it.isNotEmpty()) CheckSource.keyword = it
                }
                CheckSource.start(this@SourceManageActivity, urls)
                checkRunning = true
                checkMessage = null
                startCheckMessageRefresh()
            }
            neutralButton(R.string.check_source_config)
            cancelButton()
        }
        dialog.getButton(AppAlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
            showDialogFragment<CheckSourceConfig>()
        }
    }

    private fun importRecordKey(type: Int): String =
        if (type == 0) IMPORT_BOOK_RECORD_KEY else IMPORT_RSS_RECORD_KEY

    private fun getImportHistory(type: Int): List<String> =
        ACache.get(cacheDir = false)
            .getAsString(importRecordKey(type))
            ?.splitNotBlank(",")
            ?.filter { it.isNotBlank() }
            ?: emptyList()

    private fun addImportHistory(type: Int, url: String) {
        if (!url.isAbsUrl()) return
        val aCache = ACache.get(cacheDir = false)
        val key = importRecordKey(type)
        val urls = (aCache.getAsString(key)?.splitNotBlank(",")?.toMutableList() ?: mutableListOf())
        if (!urls.contains(url)) {
            urls.add(0, url)
            while (urls.size > 20) urls.removeAt(urls.lastIndex)
            aCache.put(key, urls.joinToString(","))
        }
    }

    private fun removeImportHistory(type: Int, url: String) {
        val aCache = ACache.get(cacheDir = false)
        val key = importRecordKey(type)
        val urls = aCache.getAsString(key)?.splitNotBlank(",")?.toMutableList() ?: return
        if (urls.remove(url)) {
            aCache.put(key, urls.joinToString(","))
        }
    }

    override fun onResume() {
        super.onResume()
        runOperation {}
    }

    private data class SourceSnapshot(
        val books: List<BookSourcePart>,
        val rss: List<RssSource>,
        val bookGroups: List<String>,
        val rssGroups: List<String>,
    )

    private suspend fun refreshHomeSources() {
        val snapshot = withContext(Dispatchers.IO) {
            HomeSourceManagementStore.sources() to listOf(SourceTab.PY).associateWith {
                HomeSourceManagementStore.groups(it.name)
            }
        }
        homeSources = snapshot.first
        homeGroups = snapshot.second
    }

    private fun runOperation(operation: () -> Unit) {
        if (groupOperationBusy) return
        groupOperationBusy = true
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { operation() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                groupOperationError = e.localizedMessage ?: "操作失败，请重试"
            } finally {
                try {
                    refreshHomeSources()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    groupOperationError = e.localizedMessage ?: "刷新失败，请重试"
                } finally {
                    groupOperationBusy = false
                }
            }
        }
    }

    private fun assignGroup(tab: SourceTab?, rows: List<SourceRow>, group: String?) = runOperation {
        val targets = tab?.let { listOf(it) } ?: SourceTab.entries.toList()
        targets.forEach { target ->
            val targetRows = rows.filter { it.tab() == target }
            if (targetRows.isNotEmpty() ||
                (target == SourceTab.PY && group != null)
            ) {
                assignGroupFor(target, targetRows, group)
            }
        }
    }

    private fun SourceRow.tab(): SourceTab = when {
        bookUrl != null -> SourceTab.BOOK
        rssUrl != null -> SourceTab.RSS
        homeSource?.type == SourceType.PY.name -> SourceTab.PY
        else -> SourceTab.PY
    }

    private fun assignGroupFor(tab: SourceTab, rows: List<SourceRow>, group: String?) {
        when (tab) {
            SourceTab.BOOK -> rows.forEach { row ->
                val source = appDb.bookSourceDao.getBookSource(row.bookUrl.orEmpty())
                    ?: error("书源已不存在")
                source.bookSourceGroup = group
                appDb.bookSourceDao.update(source)
            }
            SourceTab.RSS -> rows.forEach { row ->
                val source = appDb.rssSourceDao.getByKey(row.rssUrl.orEmpty())
                    ?: error("订阅源已不存在")
                source.sourceGroup = group
                appDb.rssSourceDao.update(source)
            }
            SourceTab.PY -> {
                val current = HomeSourceManagementStore.groups(tab.name)
                val names = if (group.isNullOrBlank()) current.names else (current.names + group).distinct()
                val keys = rows.map { it.key }.toSet()
                val assignments = (current.assignments - keys) +
                    rows.mapNotNull { row -> group?.let { row.key to it } }
                HomeSourceManagementStore.saveGroups(current.copy(names = names, assignments = assignments), tab.name)
            }
        }
    }

    private fun setEnabled(rows: List<SourceRow>, enabled: Boolean) = runOperation {
        rows.forEach { row ->
            when {
                row.bookUrl != null -> appDb.bookSourceDao.enable(row.bookUrl, enabled)
                row.rssUrl != null -> appDb.rssSourceDao.enable(row.rssUrl, enabled)
                else -> HomeSourceManagementStore.setEnabled(row.key, enabled)
            }
        }
    }

    private fun setQuickSources(rows: List<SourceRow>) {
        val existing = HomepageQuickSourceStore.load()
        val existingIds = existing.map(HomepageQuickSourceStore::identity).toSet()
        val additions = rows.mapNotNull { row ->
            when {
                row.bookUrl != null -> HomepageQuickSourceStore.QuickSource("book", row.bookUrl, row.name)
                row.rssUrl != null -> HomepageQuickSourceStore.QuickSource("rss", row.rssUrl, row.name)
                row.homeSource?.type == SourceType.PY.name ->
                    HomepageQuickSourceStore.QuickSource("py", row.homeSource.id, row.name)
                else -> null
            }
        }.filterNot { HomepageQuickSourceStore.identity(it) in existingIds }
            .distinctBy(HomepageQuickSourceStore::identity)
        if (additions.isEmpty()) {
            Toast.makeText(this, "所选源已在快捷入口中", Toast.LENGTH_SHORT).show()
        } else {
            HomepageQuickSourceStore.save(this, existing + additions)
            Toast.makeText(this, "已添加 ${additions.size} 个源到快捷入口", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setExploreEnabled(rows: List<SourceRow>, enabled: Boolean) = runOperation {
        rows.forEach { row ->
            row.bookUrl?.let { appDb.bookSourceDao.enableExplore(it, enabled) }
        }
    }

    private fun deleteRows(rows: List<SourceRow>) = runOperation {
        rows.forEach { row ->
            when {
                row.bookUrl != null -> appDb.bookSourceDao.delete(row.bookUrl)
                row.rssUrl != null -> appDb.rssSourceDao.delete(row.rssUrl)
                else -> HomeSourceManagementStore.delete(requireNotNull(row.homeSource))
            }
        }
    }

    private fun persistOrder(tab: SourceTab, orderedRows: List<SourceRow>) = runOperation {
        persistOrderFor(tab, orderedRows)
    }

    private fun persistOrderFor(tab: SourceTab, orderedRows: List<SourceRow>) {
        val allRows = sourceRows(tab).toMutableList()
        val visibleKeys = orderedRows.map { it.key }.toSet()
        val slots = allRows.indices.filter { allRows[it].key in visibleKeys }
        slots.forEachIndexed { index, slot -> allRows[slot] = orderedRows[index] }
        when (tab) {
            SourceTab.BOOK -> allRows.forEachIndexed { index, row ->
                appDb.bookSourceDao.upOrder(row.bookUrl.orEmpty(), index)
            }
            SourceTab.RSS -> allRows.forEachIndexed { index, row ->
                appDb.rssSourceDao.getByKey(row.rssUrl.orEmpty())?.let { source ->
                    source.customOrder = index
                    appDb.rssSourceDao.update(source)
                }
            }
            SourceTab.PY -> HomeSourceManagementStore.saveOrder(tab.name, allRows.map { it.key })
        }
    }

    private fun moveRowsToEdge(rows: List<SourceRow>, toTop: Boolean) = runOperation {
        rows.groupBy { it.tab() }.forEach { (tab, tabRows) ->
            val selectedKeys = tabRows.map { it.key }.toSet()
            if (selectedKeys.isEmpty()) return@forEach
            val all = sourceRows(tab)
            val selected = all.filter { it.key in selectedKeys }
            val remaining = all.filterNot { it.key in selectedKeys }
            val reordered = if (toTop) selected + remaining else remaining + selected
            persistOrderFor(tab, reordered)
        }
    }

    private fun addGroups(tab: SourceTab?, rows: List<SourceRow>, rawGroups: String) = runOperation {
        val groupNames = rawGroups.splitNotBlank(AppPattern.splitGroupRegex).toList()
            .ifEmpty { listOf(rawGroups.trim()) }
            .map { it.trim() }
            .filter { it.isNotBlank() && it !in listOf("全部", "未分组") }
        if (groupNames.isEmpty()) return@runOperation
        val targets = tab?.let { listOf(it) } ?: SourceTab.entries.toList()
        targets.forEach { target ->
            val targetRows = rows.filter { it.tab() == target }
            addGroupsFor(target, targetRows, groupNames)
        }
    }

    private fun addGroupsFor(tab: SourceTab, rows: List<SourceRow>, groups: List<String>) {
        when (tab) {
            SourceTab.BOOK -> rows.forEach { row ->
                val source = appDb.bookSourceDao.getBookSource(row.bookUrl.orEmpty())
                    ?: error("书源已不存在")
                source.bookSourceGroup = (row.rawGroups + groups).distinct().joinToString(",")
                appDb.bookSourceDao.update(source)
            }
            SourceTab.RSS -> rows.forEach { row ->
                val source = appDb.rssSourceDao.getByKey(row.rssUrl.orEmpty())
                    ?: error("订阅源已不存在")
                source.sourceGroup = (row.rawGroups + groups).distinct().joinToString(",")
                appDb.rssSourceDao.update(source)
            }
            SourceTab.PY -> {
                val current = HomeSourceManagementStore.groups(tab.name)
                val names = (current.names + groups).distinct()
                val keys = rows.map { it.key }.toSet()
                val assignments = if (keys.isEmpty()) {
                    current.assignments
                } else {
                    val group = groups.first()
                    (current.assignments - keys) + rows.associate { row ->
                        row.key to (row.groups.firstOrNull() ?: group)
                    }
                }
                HomeSourceManagementStore.saveGroups(current.copy(names = names, assignments = assignments), tab.name)
            }
        }
    }

    private fun removeGroups(tab: SourceTab?, rows: List<SourceRow>, groups: Set<String>) = runOperation {
        if (groups.isEmpty() || rows.isEmpty()) return@runOperation
        val targets = tab?.let { listOf(it) } ?: SourceTab.entries.toList()
        targets.forEach { target ->
            val targetRows = rows.filter { it.tab() == target }
            if (targetRows.isEmpty()) return@forEach
            when (target) {
                SourceTab.BOOK -> targetRows.forEach { row ->
                    val source = appDb.bookSourceDao.getBookSource(row.bookUrl.orEmpty())
                    if (source != null) {
                        source.bookSourceGroup = row.rawGroups
                            .filterNot { g -> SourceGroupName.clean(g)?.let(groups::contains) == true }.joinToString(",")
                        appDb.bookSourceDao.update(source)
                    }
                }
                SourceTab.RSS -> targetRows.forEach { row ->
                    val source = appDb.rssSourceDao.getByKey(row.rssUrl.orEmpty())
                    if (source != null) {
                        source.sourceGroup = row.rawGroups
                            .filterNot { g -> SourceGroupName.clean(g)?.let(groups::contains) == true }.joinToString(",")
                        appDb.rssSourceDao.update(source)
                    }
                }
                SourceTab.PY -> {
                    val current = HomeSourceManagementStore.groups(target.name)
                    val keys = targetRows.map { it.key }.toSet()
                    val assignments = current.assignments.filterNot { (key, value) ->
                        key in keys && value in groups
                    }
                    HomeSourceManagementStore.saveGroups(current.copy(assignments = assignments), target.name)
                }
            }
        }
    }

    private fun createGroup(tab: SourceTab?, rawGroup: String) = runOperation {
        val group = rawGroup.trim()
        if (group.isEmpty() || group in listOf("全部", "未分组")) return@runOperation
        val targets = tab?.let { listOf(it) } ?: SourceTab.entries.toList()
        targets.forEach { target ->
            when (target) {
                SourceTab.BOOK -> appDb.bookSourceDao.all
                    .filter { it.bookSourceGroup.isNullOrBlank() }
                    .forEach { source ->
                        source.bookSourceGroup = group
                        appDb.bookSourceDao.update(source)
                    }
                SourceTab.RSS -> appDb.rssSourceDao.all
                    .filter { it.sourceGroup.isNullOrBlank() }
                    .forEach { source ->
                        source.sourceGroup = group
                        appDb.rssSourceDao.update(source)
                    }
                SourceTab.PY -> {
                    val current = HomeSourceManagementStore.groups(target.name)
                    HomeSourceManagementStore.saveGroups(
                        current.copy(names = (current.names + group).distinct()), target.name
                    )
                }
            }
        }
    }

    private fun renameGroup(tab: SourceTab?, oldGroup: String, rawNewGroup: String) = runOperation {
        val newGroup = rawNewGroup.trim()
        if (newGroup.isEmpty() || newGroup == oldGroup || newGroup in listOf("全部", "未分组")) return@runOperation
        val targets = tab?.let { listOf(it) } ?: SourceTab.entries.toList()
        targets.forEach { target ->
            when (target) {
                SourceTab.BOOK -> appDb.bookSourceDao.all
                    .filter { source -> source.bookSourceGroup.groups().contains(oldGroup) }
                    .forEach { source ->
                    source.bookSourceGroup = source.bookSourceGroup.rawGroups()
                        .map { if (it.matchesGroup(oldGroup)) newGroup else it }.distinct().joinToString(",")
                    appDb.bookSourceDao.update(source)
                }
                SourceTab.RSS -> appDb.rssSourceDao.all
                    .filter { source -> source.sourceGroup.groups().contains(oldGroup) }
                    .forEach { source ->
                    source.sourceGroup = source.sourceGroup.rawGroups()
                        .map { if (it.matchesGroup(oldGroup)) newGroup else it }.distinct().joinToString(",")
                    appDb.rssSourceDao.update(source)
                }
                SourceTab.PY -> {
                    val current = HomeSourceManagementStore.groups(target.name)
                    val names = current.names.map { if (it == oldGroup) newGroup else it }.distinct()
                    val assignments = current.assignments.mapValues { (_, value) ->
                        if (value == oldGroup) newGroup else value
                    }
                    HomeSourceManagementStore.saveGroups(current.copy(names = names, assignments = assignments), target.name)
                }
            }
        }
    }

    private fun expandSelection(rows: List<SourceRow>, selectedKeys: Set<String>): List<String> {
        val positions = rows.mapIndexedNotNull { index, row -> index.takeIf { row.key in selectedKeys } }
        if (positions.isEmpty()) return emptyList()
        val range = positions.min()..positions.max()
        return rows.subList(range.first, range.last + 1).map { it.key }
    }

    private fun importSource(type: Int, text: String) {
        showDialogFragment(SourceConfirmImportDialog(source = text))
    }

    private fun exportRows(rows: List<SourceRow>, shareFile: Boolean) {
        if (rows.isEmpty() || groupOperationBusy) return
        lifecycleScope.launch {
            try {
                val (file, name) = withContext(Dispatchers.IO) {
                    val bookUrls = rows.mapNotNull { it.bookUrl }
                    val rssUrls = rows.mapNotNull { it.rssUrl }
                    require(!(bookUrls.isNotEmpty() && rssUrls.isNotEmpty())) { "请分别选择书源或订阅源导出" }
                    when {
                        bookUrls.isNotEmpty() -> {
                            lastExportIsRss = false
                            val sources = bookUrls.mapNotNull { appDb.bookSourceDao.getBookSource(it) }
                            val name = if (sources.size == 1) {
                                "bookSource_${sources.first().bookSourceName.normalizeFileName()}.json"
                            } else {
                                val timestamp = SimpleDateFormat("yyyyMMddHHmm", Locale.getDefault()).format(Date())
                                "bookSource_$timestamp.json"
                            }
                            val file = File(filesDir, "shareBookSource.json")
                            file.writeText(GSON.toJson(sources))
                            file to name
                        }
                        rssUrls.isNotEmpty() -> {
                            lastExportIsRss = true
                            val sources = rssUrls.mapNotNull { appDb.rssSourceDao.getByKey(it) }
                            val name = if (sources.size == 1) {
                                "rssSource_${sources.first().sourceName.normalizeFileName()}.json"
                            } else {
                                val timestamp = SimpleDateFormat("yyyyMMddHHmm", Locale.getDefault()).format(Date())
                                "rssSource_$timestamp.json"
                            }
                            val file = File(filesDir, "shareRssSource.json")
                            file.writeText(GSON.toJson(sources))
                            file to name
                        }
                        else -> error("暂不支持导出该类型源")
                    }
                }
                if (shareFile) {
                    share(file)
                } else {
                    exportResult.launch {
                        mode = HandleFileContract.EXPORT
                        fileData = HandleFileContract.FileData(name, file, "application/json")
                    }
                }
            } catch (e: Exception) {
                groupOperationError = e.localizedMessage ?: "导出失败，请重试"
            }
        }
    }

    private fun moveRow(tab: SourceTab, key: String, toTop: Boolean) {
        val current = sourceRows(tab).toMutableList()
        val index = current.indexOfFirst { it.key == key }
        if (index < 0) return
        val row = current.removeAt(index)
        if (toTop) current.add(0, row) else current.add(row)
        persistOrder(tab, current)
    }

    private fun removeGroup(tab: SourceTab?, group: String) = runOperation {
        val targets = tab?.let { listOf(it) } ?: SourceTab.entries.toList()
        targets.forEach { removeGroupFor(it, group) }
    }

    private fun removeGroupFor(tab: SourceTab, group: String) {
        when (tab) {
            SourceTab.BOOK -> appDb.bookSourceDao.all
                .filter { source -> source.bookSourceGroup.groups().contains(group) }
                .forEach { source ->
                source.bookSourceGroup = source.bookSourceGroup.rawGroups()
                    .filterNot { it.matchesGroup(group) }.joinToString(",")
                appDb.bookSourceDao.update(source)
            }
            SourceTab.RSS -> appDb.rssSourceDao.all
                .filter { source -> source.sourceGroup.groups().contains(group) }
                .forEach { source ->
                source.sourceGroup = source.sourceGroup.rawGroups()
                    .filterNot { it.matchesGroup(group) }.joinToString(",")
                appDb.rssSourceDao.update(source)
            }
            SourceTab.PY -> {
                val current = HomeSourceManagementStore.groups(tab.name)
                val keys = HomeSourceManagementStore.sources().filter {
                    (it.type == SourceType.PY.name) == (tab == SourceTab.PY)
                }.map { it.key }.toSet()
                HomeSourceManagementStore.saveGroups(current.copy(
                    names = current.names - group,
                    assignments = current.assignments.filterNot { (key, value) -> key in keys && value == group },
                ), tab.name)
            }
        }
    }

    @Composable
    override fun ComposeContent() {
        val context = LocalContext.current
        var selectedTabName by rememberSaveable { mutableStateOf(ALL_TAB) }
        var allSelectedGroup by rememberSaveable { mutableStateOf("全部") }
        var bookSelectedGroup by rememberSaveable { mutableStateOf("全部") }
        var rssSelectedGroup by rememberSaveable { mutableStateOf("全部") }
        var pySelectedGroup by rememberSaveable { mutableStateOf("全部") }
        BackHandler(enabled = groupOperationBusy) { }
        var showGroupManage by remember { mutableStateOf(false) }
        var manageNewGroup by remember { mutableStateOf("") }
        var groupTargets by remember { mutableStateOf<List<SourceRow>?>(null) }
        var addGroupTargets by remember { mutableStateOf<List<SourceRow>?>(null) }
        var removeGroupTargets by remember { mutableStateOf<List<SourceRow>?>(null) }
        var renamingGroup by remember { mutableStateOf<String?>(null) }
        var onlineImportType by remember { mutableStateOf<Int?>(null) }
        var onlineImportUrl by rememberSaveable { mutableStateOf("") }
        var deletion by remember { mutableStateOf<List<SourceRow>?>(null) }
        var deletingGroup by remember { mutableStateOf<String?>(null) }
        var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
        var query by rememberSaveable { mutableStateOf("") }
        var newGroup by rememberSaveable { mutableStateOf("") }
        var sortMode by rememberSaveable { mutableStateOf("manual") }
        var sortAscending by rememberSaveable { mutableStateOf(true) }
        var detailSource by remember { mutableStateOf<SourceRow?>(null) }
        var groupByDomain by rememberSaveable { mutableStateOf(false) }
        var onlineImportHistory by remember { mutableStateOf<List<String>>(emptyList()) }
        val selectedTab = selectedTabName.takeIf { it != ALL_TAB }?.let { SourceTab.valueOf(it) }
        fun openOnlineImport(type: Int) {
            onlineImportUrl = ""
            onlineImportHistory = getImportHistory(type)
            onlineImportType = type
        }
        val selectedGroup = when (selectedTab) {
            SourceTab.BOOK -> bookSelectedGroup
            SourceTab.RSS -> rssSelectedGroup
            SourceTab.PY -> pySelectedGroup
            null -> allSelectedGroup
        }
        fun updateSelectedGroup(value: String) {
            when (selectedTab) {
                SourceTab.BOOK -> bookSelectedGroup = value
                SourceTab.RSS -> rssSelectedGroup = value
                SourceTab.PY -> pySelectedGroup = value
                null -> allSelectedGroup = value
            }
        }
        // 分类栏名称统一清洗：去掉「★」「【】」「、」等装饰符号，过滤纯数字、单字母等无意义名称，并合并同名分组
        val availableGroups = SourceGroupName.cleanAll(
            when (selectedTab) {
                SourceTab.BOOK -> bookGroups
                SourceTab.RSS -> rssGroups
                SourceTab.PY -> homeGroups[SourceTab.PY]?.names.orEmpty()
                null -> bookGroups + rssGroups + homeGroups[SourceTab.PY]?.names.orEmpty()
            }
        )
        val allRows = sourceRows(selectedTab)
        // 分组栏只展示当前分类下确有源的分组，空分组不显示胶囊
        val populatedGroups = allRows.flatMap { it.groups }.toSet()
        val groups = buildList {
            add("全部")
            if ("未分组" in populatedGroups) add("未分组")
            addAll(availableGroups.filterNot { it == "未分组" }.filter { it in populatedGroups })
        }
        val specialFilters = setOf(
            FILTER_ENABLED,
            FILTER_DISABLED,
            FILTER_LOGIN,
            FILTER_ENABLED_EXPLORE,
            FILTER_DISABLED_EXPLORE,
        )
        val visibleSelectedGroup = selectedGroup.takeIf { it in groups || it in specialFilters } ?: "全部"
        val selectedRows = allRows.filter { it.key in selected }
        val selectedKeys = selectedRows.map { it.key }.toSet()
        val domainGrouping = groupByDomain && selectedTab == SourceTab.BOOK
        val baseRows = allRows.filter { row ->
            val groupMatch = when (visibleSelectedGroup) {
                "全部" -> true
                FILTER_ENABLED -> row.enabled
                FILTER_DISABLED -> !row.enabled
                FILTER_LOGIN -> row.hasLogin
                FILTER_ENABLED_EXPLORE -> row.bookUrl != null && row.enabledExplore
                FILTER_DISABLED_EXPLORE -> row.bookUrl != null && !row.enabledExplore
                "未分组" -> row.groups.isEmpty() || "未分组" in row.groups
                else -> visibleSelectedGroup in row.groups
            }
            val queryText = query.trim()
            val queryMatch = queryText.isEmpty() || listOf(
                row.name,
                row.detail,
                row.groups.joinToString(" "),
                row.sourceComment,
            ).any { it.contains(queryText, true) }
            groupMatch && queryMatch
        }
        val sortedRows = if (domainGrouping) {
            baseRows.sortedWith(
                compareBy<SourceRow> { it.host == null || it.host == "#" }
                    .thenBy { it.host ?: "" }
                    .thenByDescending { it.updatedTime }
            )
        } else {
            when (sortMode) {
                "weight" -> baseRows.sortedBy { it.weight }
                "name" -> baseRows.sortedWith { a, b -> a.name.cnCompare(b.name) }
                "url" -> baseRows.sortedBy { it.detail }
                "time" -> baseRows.sortedByDescending { it.updatedTime }
                "respond" -> baseRows.sortedBy { it.respondTime }
                "enabled" -> baseRows.sortedWith { a, b ->
                    val enabledSort = -a.enabled.compareTo(b.enabled)
                    if (enabledSort != 0) enabledSort else a.name.cnCompare(b.name)
                }
                else -> baseRows
            }
        }
        val rows = if (domainGrouping || sortAscending) sortedRows else sortedRows.reversed()
        val canDrag = selectedTab != null && sortMode == "manual" && !domainGrouping
        LaunchedEffect(selectedTab, pendingFailureFilter) {
            if (pendingFailureFilter) {
                pendingFailureFilter = false
                if ((selectedTab == null || selectedTab == SourceTab.BOOK) &&
                    query.isBlank() && bookGroups.any { it.contains("失效") }
                ) {
                    query = "失效"
                    Toast.makeText(context, "发现有失效书源，已为您自动筛选！", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val visibleKeys = rows.map { it.key }.toSet()
        val allVisibleSelected = visibleKeys.isNotEmpty() && visibleKeys.all { it in selectedKeys }
        val toggleVisibleSelection = {
            if (!groupOperationBusy) {
                selected = ArrayList(if (allVisibleSelected) selectedKeys - visibleKeys else selectedKeys + visibleKeys)
            }
        }

        val wrapWithSelection: (() -> Unit) -> () -> Unit = { action ->
            {
                if (selectedRows.isEmpty()) {
                    Toast.makeText(context, "请先勾选源（可点左下角全选）", Toast.LENGTH_SHORT).show()
                } else {
                    action()
                }
            }
        }
        AppManagementScaffold(
            title = stringResource(R.string.source_manage),
            alwaysShowSelectionBar = true,
            selectedCount = selectedRows.size,
            totalCount = rows.size,
            searchQuery = query,
            searchHint = "搜索名称、分组、地址或备注",
            onSearchChange = { query = it },
            onBack = { if (!groupOperationBusy) finish() },
            topActions = listOf(
                AppManagementAction(
                    text = stringResource(R.string.sort),
                    iconRes = R.drawable.ic_sort,
                    menuActions = {
                        buildList {
                            add(AppManagementMenuAction(
                                text = "手动排序",
                                checked = sortMode == "manual",
                            ) { sortMode = "manual" })
                            add(AppManagementMenuAction(
                                text = "智能排序（按权重）",
                                checked = sortMode == "weight",
                            ) { sortMode = "weight" })
                            add(AppManagementMenuAction(
                                text = "按名称",
                                checked = sortMode == "name",
                            ) { sortMode = "name" })
                            add(AppManagementMenuAction(
                                text = "按地址",
                                checked = sortMode == "url",
                            ) { sortMode = "url" })
                            add(AppManagementMenuAction(
                                text = "按更新时间",
                                checked = sortMode == "time",
                            ) { sortMode = "time" })
                            add(AppManagementMenuAction(
                                text = "按响应时间",
                                checked = sortMode == "respond",
                            ) { sortMode = "respond" })
                            add(AppManagementMenuAction(
                                text = "按启用状态",
                                checked = sortMode == "enabled",
                            ) { sortMode = "enabled" })
                            add(AppManagementMenuAction(
                                text = "倒序排列",
                                checked = !sortAscending,
                            ) { sortAscending = !sortAscending })
                            if (selectedTab == SourceTab.BOOK) {
                                add(AppManagementMenuAction(
                                    text = "按域名分组显示",
                                    checked = groupByDomain,
                                ) { groupByDomain = !groupByDomain })
                            }
                        }
                    },
                ),
                AppManagementAction(
                    text = stringResource(R.string.menu_action_group),
                    iconRes = R.drawable.ic_groups,
                    menuActions = {
                        buildList {
                            add(AppManagementMenuAction(
                                text = "分组管理",
                                enabled = !groupOperationBusy,
                                iconRes = R.drawable.ic_groups,
                            ) { showGroupManage = true })
                            add(AppManagementMenuAction(
                                text = "全部",
                                checked = visibleSelectedGroup == "全部",
                            ) { updateSelectedGroup("全部") })
                            add(AppManagementMenuAction(
                                text = "已启用",
                                checked = visibleSelectedGroup == FILTER_ENABLED,
                                iconRes = R.drawable.ic_check,
                            ) { updateSelectedGroup(FILTER_ENABLED) })
                            add(AppManagementMenuAction(
                                text = "已禁用",
                                checked = visibleSelectedGroup == FILTER_DISABLED,
                            ) { updateSelectedGroup(FILTER_DISABLED) })
                            add(AppManagementMenuAction(
                                text = "需要登录",
                                checked = visibleSelectedGroup == FILTER_LOGIN,
                            ) { updateSelectedGroup(FILTER_LOGIN) })
                            add(AppManagementMenuAction(
                                text = "未分组",
                                checked = visibleSelectedGroup == "未分组",
                            ) { updateSelectedGroup("未分组") })
                            if (selectedTab == null || selectedTab == SourceTab.BOOK) {
                                add(AppManagementMenuAction(
                                    text = "已启用发现",
                                    checked = visibleSelectedGroup == FILTER_ENABLED_EXPLORE,
                                ) { updateSelectedGroup(FILTER_ENABLED_EXPLORE) })
                                add(AppManagementMenuAction(
                                    text = "已禁用发现",
                                    checked = visibleSelectedGroup == FILTER_DISABLED_EXPLORE,
                                ) { updateSelectedGroup(FILTER_DISABLED_EXPLORE) })
                            }
                            availableGroups.forEach { group ->
                                add(AppManagementMenuAction(
                                    text = group,
                                    checked = visibleSelectedGroup == group,
                                ) { updateSelectedGroup(group) })
                            }
                        }
                    },
                ),
                AppManagementAction(
                    text = stringResource(R.string.more_menu),
                    menuActions = {
                        buildList {
                            if (selectedTab == null || selectedTab == SourceTab.BOOK) {
                                add(AppManagementMenuAction(
                                    text = "新建书源",
                                    iconRes = R.drawable.ic_add,
                                    enabled = !groupOperationBusy,
                                ) { startActivity<BookSourceEditActivity>() })
                            }
                            if (selectedTab == null || selectedTab == SourceTab.RSS) {
                                add(AppManagementMenuAction(
                                    text = "新建订阅源",
                                    iconRes = R.drawable.ic_add,
                                    enabled = !groupOperationBusy,
                                ) { startActivity<RssSourceEditActivity>() })
                            }
                            if (selectedTab == null) {
                                add(AppManagementMenuAction(
                                    text = "网络导入书源",
                                    iconRes = R.drawable.ic_import,
                                    enabled = !groupOperationBusy,
                                ) { openOnlineImport(0) })
                                add(AppManagementMenuAction(
                                    text = "网络导入订阅源",
                                    iconRes = R.drawable.ic_import,
                                    enabled = !groupOperationBusy,
                                ) { openOnlineImport(1) })
                            } else if (selectedTab == SourceTab.BOOK) {
                                add(AppManagementMenuAction(
                                    text = "网络导入书源",
                                    iconRes = R.drawable.ic_import,
                                    enabled = !groupOperationBusy,
                                ) { openOnlineImport(0) })
                            } else if (selectedTab == SourceTab.RSS) {
                                add(AppManagementMenuAction(
                                    text = "网络导入订阅源",
                                    iconRes = R.drawable.ic_import,
                                    enabled = !groupOperationBusy,
                                ) { openOnlineImport(1) })
                            }
                            if (selectedTab != SourceTab.PY) {
                                add(AppManagementMenuAction(
                                    text = "二维码导入",
                                    iconRes = R.drawable.ic_import,
                                    enabled = !groupOperationBusy,
                                ) {
                                    homepageImportInitialText = ""
                                    qrResult.launch(Unit)
                                })
                            }
                            add(AppManagementMenuAction(
                                text = "本地导入",
                                iconRes = R.drawable.ic_import,
                                enabled = !groupOperationBusy,
                            ) {
                                importDoc.launch {
                                    mode = HandleFileContract.FILE
                                    allowExtensions = LocalSourceImport.allowExtensions
                                    multiple = true
                                }
                            })
                            if (selectedTab == null || selectedTab == SourceTab.RSS) {
                                add(AppManagementMenuAction(
                                    text = "导入默认规则",
                                    iconRes = R.drawable.ic_import,
                                    enabled = !groupOperationBusy,
                                ) {
                                    runOperation { DefaultData.importDefaultRssSources() }
                                })
                            }
                            add(AppManagementMenuAction(
                                text = "帮助",
                                iconRes = R.drawable.ic_help,
                            ) {
                                showHelp(if (selectedTab == SourceTab.RSS) "SourceMRssHelp" else "SourceMBookHelp")
                            })
                        }
                    },
                ),
            ),
            onSelectAll = toggleVisibleSelection,
            onInvertSelection = {
                if (!groupOperationBusy) {
                    val keys = rows.map { it.key }.toSet()
                    selected = ArrayList((selectedKeys - keys) + (keys - selectedKeys))
                }
            },
            bottomActions = listOf(
                AppManagementAction("启用", onClick = wrapWithSelection { setEnabled(selectedRows, true) }),
                AppManagementAction("禁用", onClick = wrapWithSelection { setEnabled(selectedRows, false) }),
                AppManagementAction("启用发现", onClick = wrapWithSelection {
                    if (selectedRows.any { it.bookUrl != null }) {
                        setExploreEnabled(selectedRows, true)
                    } else {
                        Toast.makeText(context, "所选源没有书源发现", Toast.LENGTH_SHORT).show()
                    }
                }),
                AppManagementAction("禁用发现", onClick = wrapWithSelection {
                    if (selectedRows.any { it.bookUrl != null }) {
                        setExploreEnabled(selectedRows, false)
                    } else {
                        Toast.makeText(context, "所选源没有书源发现", Toast.LENGTH_SHORT).show()
                    }
                }),
                AppManagementAction("设置分组", onClick = wrapWithSelection {
                    if (!groupOperationBusy) { newGroup = ""; groupTargets = selectedRows }
                }),
                AppManagementAction("添加分组", onClick = wrapWithSelection {
                    if (!groupOperationBusy) { newGroup = ""; addGroupTargets = selectedRows }
                }),
                AppManagementAction("移除分组", onClick = wrapWithSelection {
                    if (!groupOperationBusy) removeGroupTargets = selectedRows
                }),
                AppManagementAction(stringResource(R.string.selection_to_top), onClick = wrapWithSelection {
                    if (groupByDomain) groupByDomain = false
                    moveRowsToEdge(selectedRows, true)
                }),
                AppManagementAction(stringResource(R.string.selection_to_bottom), onClick = wrapWithSelection {
                    if (groupByDomain) groupByDomain = false
                    moveRowsToEdge(selectedRows, false)
                }),
                AppManagementAction(stringResource(R.string.export_selection), onClick = wrapWithSelection {
                    exportRows(selectedRows, false)
                }),
                AppManagementAction(stringResource(R.string.share_selected_source), onClick = wrapWithSelection {
                    exportRows(selectedRows, true)
                }),
                AppManagementAction(stringResource(R.string.check_select_source), onClick = wrapWithSelection {
                    if (!groupOperationBusy) checkSource(selectedRows.mapNotNull { it.bookUrl })
                }),
                AppManagementAction(stringResource(R.string.check_source_compose), onClick = {
                    if (!groupOperationBusy) context.startActivity<CheckSourceActivity>()
                }),
                AppManagementAction(stringResource(R.string.check_selected_interval), onClick = {
                    if (!groupOperationBusy) selected = ArrayList(expandSelection(rows, selectedKeys))
                }),
                AppManagementAction("删除", danger = true, onClick = wrapWithSelection {
                    if (!groupOperationBusy) deletion = selectedRows
                }),
                AppManagementAction("设为快捷入口", onClick = wrapWithSelection {
                    if (!groupOperationBusy) setQuickSources(selectedRows)
                }),
            ),
        ) { _ ->
            fun switchTabByStep(step: Int) {
                if (groupOperationBusy) return
                val tabs = listOf(ALL_TAB) + SourceTab.entries.map { it.name }
                val currentIndex = tabs.indexOf(selectedTabName).takeIf { it >= 0 } ?: 0
                val nextIndex = (currentIndex + step).coerceIn(0, tabs.lastIndex)
                if (nextIndex != currentIndex) {
                    selectedTabName = tabs[nextIndex]
                    selected = arrayListOf()
                }
            }
            val swipeThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
            Column(
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(selectedTabName, groupOperationBusy, swipeThresholdPx) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                totalDrag += dragAmount
                            },
                            onDragEnd = {
                                if (abs(totalDrag) >= swipeThresholdPx) {
                                    switchTabByStep(if (totalDrag < 0f) 1 else -1)
                                }
                            },
                            onDragCancel = { totalDrag = 0f },
                        )
                    },
            ) {
                ChoiceBar(
                    items = listOf(ALL_TAB to "全部") + SourceTab.entries.map { tab ->
                        tab.name to if (tab == SourceTab.PY) "Py" else stringResource(tab.labelRes)
                    },
                    selected = selectedTabName,
                    onSelected = {
                        if (!groupOperationBusy) {
                            selectedTabName = it
                            selected = arrayListOf()
                        }
                    },
                )
                ChoiceBar(
                    items = groups.map { it to it },
                    selected = visibleSelectedGroup,
                    onSelected = ::updateSelectedGroup,
                    showOverflowMenu = true,
                )
                if (groupOperationBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (rows.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无源", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    val listState = rememberLazyListState()
                    var dragRows by remember(rows) { mutableStateOf(rows) }
                    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
                        if (selectedTab != null && sortMode == "manual" && !groupByDomain) {
                            dragRows = dragRows.toMutableList().apply {
                                val fromIndex = from.index.coerceIn(indices)
                                val toIndex = to.index.coerceIn(indices)
                                add(toIndex, removeAt(fromIndex))
                            }
                        }
                    }
                    // 行内操作按钮跟随图标管理页的「大小」设置；图标上限 32dp 以适配行高
                    val rowActionIcon = maxOf(24f, minOf(AppIcons.iconSize, 32f)).dp
                    val rowActionContainer = maxOf(36f, rowActionIcon.value + 12f).dp
                    LaunchedEffect(reorderState.isAnyItemDragging) {
                        if (selectedTab != null && sortMode == "manual" && !groupByDomain &&
                            !reorderState.isAnyItemDragging &&
                            dragRows.map { it.key } != rows.map { it.key }
                        ) {
                            persistOrder(selectedTab, dragRows)
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        itemsIndexed(dragRows, key = { _, item -> item.key }) { index, row ->
                            val showDomainHeader = domainGrouping &&
                                (index == 0 || dragRows[index - 1].host != row.host)
                            Column(Modifier.fillMaxWidth()) {
                                if (showDomainHeader) {
                                    Text(
                                        text = row.host?.takeIf { it.isNotBlank() && it != "#" } ?: "其他域名",
                                        modifier = Modifier.fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ReorderableItem(reorderState, key = row.key) { dragging ->
                                    var menuExpanded by remember(row.key) { mutableStateOf(false) }
                                    Row(
                                        Modifier.fillMaxWidth().zIndex(if (dragging) 1f else 0f)
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AndroidView(
                                            factory = { context ->
                                                ThemeCheckBox(context, null).apply {
                                                    setOnUserCheckedChangeListener { checked ->
                                                        val current = selected.toSet()
                                                        selected = ArrayList(if (checked) current + row.key else current - row.key)
                                                    }
                                                }
                                            },
                                            update = {
                                                it.isChecked = row.key in selectedKeys
                                                it.isEnabled = !groupOperationBusy
                                            },
                                        )
                                        Column(
                                            Modifier.weight(1f)
                                                .clickable(enabled = !groupOperationBusy) {
                                                    when {
                                                        row.bookUrl != null -> startActivity<BookSourceEditActivity> {
                                                            putExtra("sourceUrl", row.bookUrl)
                                                        }
                                                        row.rssUrl != null -> startActivity<RssSourceEditActivity> {
                                                            putExtra("sourceUrl", row.rssUrl)
                                                        }
                                                        else -> detailSource = row
                                                    }
                                                }
                                                .then(
                                                    if (canDrag) {
                                                        Modifier.longPressDraggableHandle(
                                                            onDragStarted = { sortMode = "manual" },
                                                        )
                                                    } else Modifier
                                                )
                                        ) {
                                            Text(
                                                text = row.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val meta = buildList {
                                                if (row.groups.isNotEmpty()) add(row.groups.joinToString("、"))
                                                if (row.bookUrl != null) {
                                                    if (row.weight != 0) add("权重 ${row.weight}")
                                                    if (row.respondTime > 0 && row.respondTime != 180000L) {
                                                        add("响应 ${row.respondTime}ms")
                                                    }
                                                    if (row.hasExploreUrl && !row.enabledExplore) add("发现已禁用")
                                                }
                                            }.joinToString(" · ")
                                            if (meta.isNotEmpty()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        AndroidView(
                                            factory = { context ->
                                                ThemeSwitch(context, null).apply {
                                                    setOnUserCheckedChangeListener { checked ->
                                                        setEnabled(listOf(row), checked)
                                                    }
                                                }
                                            },
                                            update = {
                                                it.isChecked = row.enabled
                                                it.isEnabled = !groupOperationBusy
                                            },
                                            modifier = Modifier.padding(end = 6.dp),
                                        )
                                        if (row.bookUrl != null || row.rssUrl != null) {
                                            IconButton(modifier = Modifier.size(rowActionContainer), enabled = !groupOperationBusy, onClick = {
                                                if (row.bookUrl != null) startActivity<BookSourceEditActivity> {
                                                    putExtra("sourceUrl", row.bookUrl)
                                                } else startActivity<RssSourceEditActivity> {
                                                    putExtra("sourceUrl", row.rssUrl)
                                                }
                                            }) {
                                                Icon(
                                                    AppIcons.painter("ic_edit"),
                                                    "编辑 ${row.name}",
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(rowActionIcon),
                                                )
                                            }
                                        } else {
                                            IconButton(modifier = Modifier.size(rowActionContainer), enabled = !groupOperationBusy, onClick = { deletion = listOf(row) }) {
                                                Icon(
                                                    AppIcons.Delete,
                                                    "删除 ${row.name}",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(rowActionIcon),
                                                )
                                            }
                                        }
                                        Box {
                                            IconButton(modifier = Modifier.size(rowActionContainer), enabled = !groupOperationBusy, onClick = { menuExpanded = true }) {
                                                Icon(
                                                    AppIcons.painter("ic_more_vert"),
                                                    stringResource(R.string.more_menu),
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(rowActionIcon),
                                                )
                                            }
                                            if (row.bookUrl != null && row.hasExploreUrl) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (row.enabledExplore) Color.Green else Color.Red,
                                                        ),
                                                )
                                            }
                                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                                DropdownMenuItem(text = { Text("置顶", style = MaterialTheme.typography.bodyMedium) }, onClick = {
                                                    menuExpanded = false
                                                    sortMode = "manual"
                                                    groupByDomain = false
                                                    moveRow(row.tab(), row.key, true)
                                                })
                                                DropdownMenuItem(text = { Text("置底", style = MaterialTheme.typography.bodyMedium) }, onClick = {
                                                    menuExpanded = false
                                                    sortMode = "manual"
                                                    groupByDomain = false
                                                    moveRow(row.tab(), row.key, false)
                                                })
                                                if (row.hasLogin) {
                                                    DropdownMenuItem(text = { Text("登录", style = MaterialTheme.typography.bodyMedium) }, onClick = {
                                                        menuExpanded = false
                                                        val isBook = row.bookUrl != null
                                                        startActivity<SourceLoginActivity> {
                                                            putExtra("type", if (isBook) "bookSource" else "rssSource")
                                                            putExtra("key", row.bookUrl ?: row.rssUrl.orEmpty())
                                                        }
                                                    })
                                                }
                                                if (row.bookUrl != null) {
                                                    DropdownMenuItem(text = { Text("搜索", style = MaterialTheme.typography.bodyMedium) }, onClick = {
                                                        menuExpanded = false
                                                        row.bookPart?.let { SearchActivity.start(context, it) }
                                                    })
                                                    DropdownMenuItem(text = { Text("调试", style = MaterialTheme.typography.bodyMedium) }, onClick = {
                                                        menuExpanded = false
                                                        startActivity<BookSourceDebugActivity> {
                                                            putExtra("key", row.bookUrl)
                                                        }
                                                    })
                                                    if (row.hasExploreUrl) {
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    if (row.enabledExplore) "禁用发现" else "启用发现",
                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                )
                                                            },
                                                            onClick = {
                                                                menuExpanded = false
                                                                setExploreEnabled(listOf(row), !row.enabledExplore)
                                                            },
                                                        )
                                                    }
                                                }
                                                if (row.bookUrl != null || row.rssUrl != null) {
                                                    DropdownMenuItem(text = { Text("删除", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }, onClick = {
                                                        menuExpanded = false
                                                        deletion = listOf(row)
                                                    })
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        deletion?.takeIf { it.isNotEmpty() }?.let { targets ->
            AlertDialog(onDismissRequest = { deletion = null }, title = { Text("删除 ${targets.size} 个源？") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("仅删除以下所选源；Python 插件将卸载，请先确认不再需要。")
                        targets.forEach { Text(it.name, Modifier.padding(top = 8.dp)) }
                    }
                },
                confirmButton = { TextButton(enabled = !groupOperationBusy, onClick = {
                    deletion = null
                    deleteRows(targets)
                }) { Text("删除", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton(onClick = { deletion = null }) { Text("取消") } })
        }
        deletingGroup?.let { group ->
            AlertDialog(onDismissRequest = { deletingGroup = null }, title = { Text("删除分组「$group」？") },
                text = { Text("源及其其他分组保留，仅移除此分组。") },
                confirmButton = { TextButton(enabled = !groupOperationBusy, onClick = {
                    deletingGroup = null
                    removeGroup(selectedTab, group)
                    updateSelectedGroup("全部")
                }) { Text("删除分组") } },
                dismissButton = { TextButton(onClick = { deletingGroup = null }) { Text("取消") } })
        }
        detailSource?.let { source ->
            AlertDialog(
                onDismissRequest = { detailSource = null },
                title = { Text(source.name) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(source.detail)
                        Text(source.key)
                        if (source.groups.isNotEmpty()) Text("分组：${source.groups.joinToString("、")}")
                        if (source.sourceComment.isNotBlank()) Text("备注：${source.sourceComment}")
                        if (source.bookUrl != null) {
                            Text("权重：${source.weight}")
                            Text("响应时间：${source.respondTime}ms")
                            if (source.hasExploreUrl) {
                                Text(if (source.enabledExplore) "发现：已启用" else "发现：已禁用")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { detailSource = null }) { Text("关闭") }
                },
            )
        }
        if (checkRunning) {
            val refreshTick = checkRefreshTick
            val checkItems = remember(refreshTick, books) {
                Debug.debugMessageMap.entries.map { (url, message) ->
                    val name = books.firstOrNull { it.bookSourceUrl == url }?.bookSourceName ?: url
                    name to message
                }.sortedBy { it.first }
            }
            AlertDialog(
                onDismissRequest = {},
                title = { Text("正在校验书源") },
                text = {
                    Column(Modifier.heightIn(max = 360.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = checkMessage ?: "校验进行中...",
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                        if (checkItems.isNotEmpty()) {
                            Column(
                                modifier = Modifier.padding(top = 10.dp).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                checkItems.forEach { (name, message) ->
                                    Text(
                                        text = "$name：$message",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        CheckSource.stop(context)
                        Debug.finishChecking()
                        keepScreenOn(false)
                        checkRunning = false
                        checkMessage = null
                    }) { Text("停止校验") }
                },
            )
        }
        groupTargets?.let { targets ->
            AlertDialog(
                onDismissRequest = { if (!groupOperationBusy) groupTargets = null },
                title = { Text(if (targets.isEmpty()) "新增分组" else "设置分组（${targets.size} 个源）") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (targets.isNotEmpty()) Text("所选源的分组将替换为单个分组")
                        OutlinedTextField(
                            value = newGroup,
                            onValueChange = { newGroup = it },
                            label = { Text("新分组名称") },
                            singleLine = true,
                        )
                        if (targets.isNotEmpty()) {
                            TextButton(enabled = !groupOperationBusy, onClick = {
                                assignGroup(selectedTab, targets, null)
                                groupTargets = null
                            }) { Text("移至未分组") }
                        }
                        availableGroups.forEach { group ->
                            TextButton(enabled = !groupOperationBusy, onClick = {
                                assignGroup(selectedTab, targets, group)
                                groupTargets = null
                            }) { Text(group) }
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = newGroup.isNotBlank() && newGroup.trim() !in listOf("全部", "未分组") &&
                        !groupOperationBusy, onClick = {
                        assignGroup(selectedTab, targets, newGroup.trim())
                        groupTargets = null
                    }) { Text("保存") }
                },
                dismissButton = {
                    TextButton(enabled = !groupOperationBusy, onClick = { groupTargets = null }) { Text("取消") }
                },
            )
        }
        addGroupTargets?.let { targets ->
            AlertDialog(
                onDismissRequest = { if (!groupOperationBusy) addGroupTargets = null },
                title = { Text("添加分组（${targets.size} 个源）") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("所选源将追加到填写的分组，原分组保留")
                        OutlinedTextField(
                            value = newGroup,
                            onValueChange = { newGroup = it },
                            label = { Text("分组名称（可用逗号分隔多个）") },
                            singleLine = true,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = newGroup.isNotBlank() && !groupOperationBusy,
                        onClick = {
                            addGroups(selectedTab, targets, newGroup)
                            addGroupTargets = null
                        },
                    ) { Text("保存") }
                },
                dismissButton = {
                    TextButton(enabled = !groupOperationBusy, onClick = { addGroupTargets = null }) { Text("取消") }
                },
            )
        }
        removeGroupTargets?.let { targets ->
            val targetGroups = targets.flatMap { it.groups }.distinct()
            AlertDialog(
                onDismissRequest = { if (!groupOperationBusy) removeGroupTargets = null },
                title = { Text("移除分组（${targets.size} 个源）") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (targetGroups.isEmpty()) {
                            Text("所选源暂无分组")
                        } else {
                            Text("点击分组即可从所选源中移除")
                            targetGroups.forEach { group ->
                                TextButton(
                                    enabled = !groupOperationBusy,
                                    onClick = {
                                        removeGroups(selectedTab, targets, setOf(group))
                                        removeGroupTargets = null
                                    },
                                ) { Text(group) }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { removeGroupTargets = null }) { Text("关闭") }
                },
            )
        }
        renamingGroup?.let { oldGroup ->
            AlertDialog(
                onDismissRequest = { if (!groupOperationBusy) renamingGroup = null },
                title = { Text("重命名分组「$oldGroup」") },
                text = {
                    OutlinedTextField(
                        value = newGroup,
                        onValueChange = { newGroup = it },
                        label = { Text("新的分组名称") },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = newGroup.isNotBlank() && newGroup.trim() != oldGroup && !groupOperationBusy,
                        onClick = {
                            renameGroup(selectedTab, oldGroup, newGroup)
                            if (visibleSelectedGroup == oldGroup) updateSelectedGroup(newGroup.trim())
                            renamingGroup = null
                        },
                    ) { Text("保存") }
                },
                dismissButton = {
                    TextButton(enabled = !groupOperationBusy, onClick = { renamingGroup = null }) { Text("取消") }
                },
            )
        }
        onlineImportType?.let { type ->
            AlertDialog(
                onDismissRequest = { onlineImportType = null },
                title = { Text(if (type == 0) "网络导入书源" else "网络导入订阅源") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = onlineImportUrl,
                            onValueChange = { onlineImportUrl = it },
                            label = { Text("URL") },
                            singleLine = true,
                        )
                        if (onlineImportHistory.isNotEmpty()) {
                            Text(
                                text = "导入历史",
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(
                                Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                            ) {
                                onlineImportHistory.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item,
                                            modifier = Modifier.weight(1f)
                                                .clickable { onlineImportUrl = item }
                                                .padding(vertical = 8.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        TextButton(onClick = {
                                            removeImportHistory(type, item)
                                            onlineImportHistory = getImportHistory(type)
                                        }) { Text("删除") }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = onlineImportUrl.isNotBlank(),
                        onClick = {
                            val url = onlineImportUrl.trim()
                            addImportHistory(type, url)
                            onlineImportType = null
                            importSource(type, url)
                        },
                    ) { Text("导入") }
                },
                dismissButton = {
                    TextButton(onClick = { onlineImportType = null }) { Text("取消") }
                },
            )
        }
        groupOperationError?.let { message ->
            AlertDialog(
                onDismissRequest = { groupOperationError = null },
                title = { Text("操作提示") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = { groupOperationError = null }) { Text("关闭") } },
            )
        }
        if (showGroupManage) {
            AlertDialog(
                onDismissRequest = { showGroupManage = false },
                title = { Text("分组管理") },
                text = {
                    Column(
                        modifier = Modifier.heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            availableGroups.forEach { group ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = group,
                                        modifier = Modifier.weight(1f),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TextButton(
                                        enabled = !groupOperationBusy,
                                        onClick = {
                                            newGroup = group
                                            renamingGroup = group
                                        },
                                    ) { Text("重命名") }
                                    TextButton(
                                        enabled = !groupOperationBusy,
                                        onClick = { deletingGroup = group },
                                    ) { Text("删除", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = manageNewGroup,
                                onValueChange = { manageNewGroup = it },
                                modifier = Modifier.weight(1f),
                                label = { Text("新分组") },
                                singleLine = true,
                            )
                            TextButton(
                                enabled = manageNewGroup.isNotBlank() && !groupOperationBusy,
                                onClick = {
                                    createGroup(selectedTab, manageNewGroup)
                                    manageNewGroup = ""
                                },
                            ) { Text("添加") }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showGroupManage = false }) { Text("完成") }
                },
            )
        }
        if (showHomepageImport) {
            val context = LocalContext.current
            HomepageImportDialog(
                onDismiss = {
                    showHomepageImport = false
                    homepageImportInitialText = ""
                },
                onImported = { type, key, name, count ->
                    showHomepageImport = false
                    homepageImportInitialText = ""
                    ImportedSourcePromptDialogFragment.show(
                        supportFragmentManager,
                        ImportedSourceNotice(type, key, name, count),
                    )
                },
                onLocalImportRequested = {
                    importDoc.launch {
                        mode = HandleFileContract.FILE
                        allowExtensions = LocalSourceImport.allowExtensions
                        multiple = true
                    }
                },
                initialText = homepageImportInitialText,
            )
        }
    }

    private fun sourceRows(tab: SourceTab?): List<SourceRow> = when (tab) {
        SourceTab.BOOK -> books.map { source ->
            SourceRow(
                key = "book:${source.bookSourceUrl}",
                name = source.bookSourceName,
                detail = source.bookSourceUrl,
                groups = source.bookSourceGroup.groups(),
                rawGroups = source.bookSourceGroup.rawGroups(),
                enabled = source.enabled,
                hasLogin = source.hasLoginUrl,
                updatedTime = source.lastUpdateTime,
                bookUrl = source.bookSourceUrl,
                sourceComment = bookComments[source.bookSourceUrl].orEmpty(),
                weight = source.weight,
                respondTime = source.respondTime,
                hasExploreUrl = source.hasExploreUrl,
                enabledExplore = source.enabledExplore,
                host = NetworkUtils.getSubDomainOrNull(source.bookSourceUrl) ?: "#",
                bookPart = source,
            )
        }
        SourceTab.RSS -> rssSources.map { source ->
            SourceRow(
                key = "rss:${source.sourceUrl}",
                name = source.sourceName,
                detail = source.sourceUrl,
                groups = source.sourceGroup.groups(),
                rawGroups = source.sourceGroup.rawGroups(),
                enabled = source.enabled,
                hasLogin = !source.loginUrl.isNullOrBlank(),
                updatedTime = source.lastUpdateTime,
                rssUrl = source.sourceUrl,
                sourceComment = source.sourceComment.orEmpty(),
                host = NetworkUtils.getSubDomainOrNull(source.sourceUrl) ?: "#",
            )
        }
        SourceTab.PY -> homeSources.filter { source ->
            source.type == SourceType.PY.name
        }.map { source ->
            SourceRow(
                key = source.key,
                name = source.name,
                detail = source.type,
                groups = listOfNotNull(homeGroups[tab]?.assignments?.get(source.key)),
                rawGroups = listOfNotNull(homeGroups[tab]?.assignments?.get(source.key)),
                enabled = source.enabled,
                homeSource = source,
            )
        }
        null -> SourceTab.entries.flatMap { sourceRows(it) }
    }

    /** 源的分组字段 → 分类栏使用的分组名（去除装饰符号与无意义名称） */
    private fun String?.groups(): List<String> = SourceGroupName.parse(this)

    /** 源的分组字段 → 原始分组名，仅用于写回数据库 */
    private fun String?.rawGroups(): List<String> =
        this?.splitNotBlank(AppPattern.splitGroupRegex).orEmpty().map { it.trim() }.filter { it.isNotEmpty() }

    /** 原始分组名按清洗后的名称归类，用于重命名 / 移除分组时匹配 */
    private fun String.matchesGroup(group: String): Boolean = SourceGroupName.clean(this) == group
}

@Composable
private fun ChoiceBar(
    items: List<Pair<String, String>>,
    selected: String,
    onSelected: (String) -> Unit,
    showOverflowMenu: Boolean = false,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var viewportWidth by remember { mutableIntStateOf(0) }
    var contentWidth by remember { mutableIntStateOf(0) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f)
                .onGloballyPositioned { viewportWidth = it.size.width }
                .horizontalScroll(rememberScrollState())
                .onGloballyPositioned { contentWidth = it.size.width },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { (key, label) ->
                SearchPill(selected = key == selected, title = label) { onSelected(key) }
            }
        }
        if (showOverflowMenu && viewportWidth > 0 && contentWidth > viewportWidth) {
            Box {
                IconButton(
                    modifier = Modifier.size(36.dp),
                    onClick = { menuExpanded = true },
                ) {
                    Icon(
                        AppIcons.painter("ic_more_vert"),
                        stringResource(R.string.more_menu),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    items.forEach { (key, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                menuExpanded = false
                                onSelected(key)
                            },
                        )
                    }
                }
            }
        }
    }
}
