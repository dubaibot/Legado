package io.legado.app.ui.main.discovery

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import io.legado.app.help.python.PyLoader
import io.legado.app.model.CheckSource
import io.legado.app.ui.book.source.check.CheckSourceActivity
import io.legado.app.lib.theme.view.ThemeCheckBox
import io.legado.app.lib.theme.view.ThemeSwitch
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.main.homepage.HomeSourceManagementStore
import io.legado.app.ui.main.homepage.HomepageImportDialog
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.widget.compose.AppManagementAction
import io.legado.app.ui.widget.compose.AppManagementMenuAction
import io.legado.app.ui.widget.compose.AppManagementScaffold
import io.legado.app.utils.GSON
import io.legado.app.utils.normalizeFileName
import io.legado.app.utils.share
import io.legado.app.utils.showHelp
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private const val ALL_TAB = "ALL"
private const val FILTER_ENABLED = "#enabled"
private const val FILTER_DISABLED = "#disabled"
private const val FILTER_LOGIN = "#login"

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
        val groups: List<String>,
        val enabled: Boolean,
        val hasLogin: Boolean = false,
        val updatedTime: Long = 0,
        val bookUrl: String? = null,
        val rssUrl: String? = null,
        val homeSource: HomeSourceManagementStore.Source? = null,
    )

    // BookSourcePart.equals 仅比较 URL，必须接收启用状态和分组变化后的新快照。
    private var books by mutableStateOf<List<BookSourcePart>>(emptyList(), neverEqualPolicy())
    private var rssSources by mutableStateOf<List<RssSource>>(emptyList())
    private var bookGroups by mutableStateOf<List<String>>(emptyList())
    private var rssGroups by mutableStateOf<List<String>>(emptyList())
    private var homeSources by mutableStateOf<List<HomeSourceManagementStore.Source>>(emptyList())
    private var homeGroups by mutableStateOf<Map<SourceTab, HomeSourceManagementStore.Groups>>(emptyMap())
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
        result.uri?.let { uri ->
            lifecycleScope.launch {
                try {
                    val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                        ?.takeIf { it.isNotBlank() } ?: "imported"
                    val content = withContext(Dispatchers.IO) {
                        contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                    }
                    if (isPySource(name, content)) {
                        val ok = withContext(Dispatchers.IO) { PyLoader.installFromUri(uri, name) }
                        Toast.makeText(
                            this@SourceManageActivity,
                            if (ok) "py 源导入成功" else "py 源导入失败",
                            Toast.LENGTH_LONG,
                        ).show()
                        refreshHomeSources()
                    } else if (content.isNotBlank()) {
                        homepageImportInitialText = content
                        showHomepageImport = true
                    } else {
                        Toast.makeText(this@SourceManageActivity, "无法识别导入内容", Toast.LENGTH_SHORT).show()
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
                }
            }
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
                source.bookSourceGroup = (row.groups + groups).distinct().joinToString(",")
                appDb.bookSourceDao.update(source)
            }
            SourceTab.RSS -> rows.forEach { row ->
                val source = appDb.rssSourceDao.getByKey(row.rssUrl.orEmpty())
                    ?: error("订阅源已不存在")
                source.sourceGroup = (row.groups + groups).distinct().joinToString(",")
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
                        source.bookSourceGroup = row.groups.filterNot { it in groups }.joinToString(",")
                        appDb.bookSourceDao.update(source)
                    }
                }
                SourceTab.RSS -> targetRows.forEach { row ->
                    val source = appDb.rssSourceDao.getByKey(row.rssUrl.orEmpty())
                    if (source != null) {
                        source.sourceGroup = row.groups.filterNot { it in groups }.joinToString(",")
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
                SourceTab.BOOK -> appDb.bookSourceDao.getByGroup(oldGroup).forEach { source ->
                    source.bookSourceGroup = source.bookSourceGroup.groups()
                        .map { if (it == oldGroup) newGroup else it }.distinct().joinToString(",")
                    appDb.bookSourceDao.update(source)
                }
                SourceTab.RSS -> appDb.rssSourceDao.getByGroup(oldGroup).forEach { source ->
                    source.sourceGroup = source.sourceGroup.groups()
                        .map { if (it == oldGroup) newGroup else it }.distinct().joinToString(",")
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
        when (type) {
            0 -> showDialogFragment(ImportBookSourceDialog(text))
            1 -> showDialogFragment(ImportRssSourceDialog(text))
        }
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
            SourceTab.BOOK -> appDb.bookSourceDao.getByGroup(group).forEach { source ->
                source.bookSourceGroup = source.bookSourceGroup.groups().filterNot { it == group }.joinToString(",")
                appDb.bookSourceDao.update(source)
            }
            SourceTab.RSS -> appDb.rssSourceDao.getByGroup(group).forEach { source ->
                source.sourceGroup = source.sourceGroup.groups().filterNot { it == group }.joinToString(",")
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
        val selectedTab = selectedTabName.takeIf { it != ALL_TAB }?.let { SourceTab.valueOf(it) }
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
        val availableGroups = when (selectedTab) {
            SourceTab.BOOK -> bookGroups
            SourceTab.RSS -> rssGroups
            SourceTab.PY -> homeGroups[SourceTab.PY]?.names.orEmpty()
            null -> (
                bookGroups + rssGroups +
                    homeGroups[SourceTab.PY]?.names.orEmpty()
                ).distinct()
        }
        val groups = listOf("全部", "未分组") + availableGroups.filterNot { it == "未分组" }
        val specialFilters = setOf(FILTER_ENABLED, FILTER_DISABLED, FILTER_LOGIN)
        val visibleSelectedGroup = selectedGroup.takeIf { it in groups || it in specialFilters } ?: "全部"
        val allRows = sourceRows(selectedTab)
        val selectedRows = allRows.filter { it.key in selected }
        val selectedKeys = selectedRows.map { it.key }.toSet()
        val baseRows = allRows.filter { row ->
            val groupMatch = when (visibleSelectedGroup) {
                "全部" -> true
                FILTER_ENABLED -> row.enabled
                FILTER_DISABLED -> !row.enabled
                FILTER_LOGIN -> row.hasLogin
                "未分组" -> row.groups.isEmpty() || "未分组" in row.groups
                else -> visibleSelectedGroup in row.groups
            }
            groupMatch && (query.isBlank() || row.name.contains(query.trim(), true))
        }
        val rows = when (sortMode) {
            "name" -> baseRows.sortedBy { it.name.lowercase() }
            "url" -> baseRows.sortedBy { it.detail.lowercase() }
            "time" -> baseRows.sortedBy { it.updatedTime }
            "enabled" -> baseRows.sortedBy { it.enabled }
            else -> baseRows
        }.let { if (sortAscending) it else it.reversed() }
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
            searchHint = "搜索源名称",
            onSearchChange = { query = it },
            onBack = { if (!groupOperationBusy) finish() },
            topActions = listOf(
                AppManagementAction(
                    text = stringResource(R.string.sort),
                    iconRes = R.drawable.ic_sort,
                    menuActions = {
                        listOf(
                            AppManagementMenuAction(
                                text = "手动排序",
                                checked = sortMode == "manual",
                            ) { sortMode = "manual" },
                            AppManagementMenuAction(
                                text = "按名称",
                                checked = sortMode == "name",
                            ) { sortMode = "name" },
                            AppManagementMenuAction(
                                text = "按地址",
                                checked = sortMode == "url",
                            ) { sortMode = "url" },
                            AppManagementMenuAction(
                                text = "按更新时间",
                                checked = sortMode == "time",
                            ) { sortMode = "time" },
                            AppManagementMenuAction(
                                text = "按启用状态",
                                checked = sortMode == "enabled",
                            ) { sortMode = "enabled" },
                            AppManagementMenuAction(
                                text = "倒序排列",
                                checked = !sortAscending,
                            ) { sortAscending = !sortAscending },
                        )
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
                            add(AppManagementMenuAction(
                                text = "新建书源",
                                iconRes = R.drawable.ic_add,
                                enabled = !groupOperationBusy,
                            ) { startActivity<BookSourceEditActivity>() })
                            add(AppManagementMenuAction(
                                text = "新建订阅源",
                                iconRes = R.drawable.ic_add,
                                enabled = !groupOperationBusy,
                            ) { startActivity<RssSourceEditActivity>() })
                            add(AppManagementMenuAction(
                                text = "网络导入",
                                iconRes = R.drawable.ic_import,
                                enabled = !groupOperationBusy,
                            ) {
                                onlineImportUrl = ""
                                onlineImportType = when (selectedTab) {
                                    SourceTab.RSS -> 1
                                    else -> 0
                                }
                            })
                            add(AppManagementMenuAction(
                                text = "二维码导入",
                                iconRes = R.drawable.ic_import,
                                enabled = !groupOperationBusy,
                            ) {
                                homepageImportInitialText = ""
                                qrResult.launch(Unit)
                            })
                            add(AppManagementMenuAction(
                                text = "本地导入",
                                iconRes = R.drawable.ic_import,
                                enabled = !groupOperationBusy,
                            ) {
                                importDoc.launch {
                                    mode = HandleFileContract.FILE
                                    allowExtensions = arrayOf("txt", "json", "py")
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
                    moveRowsToEdge(selectedRows, true)
                }),
                AppManagementAction(stringResource(R.string.selection_to_bottom), onClick = wrapWithSelection {
                    moveRowsToEdge(selectedRows, false)
                }),
                AppManagementAction(stringResource(R.string.check_selected_interval), onClick = {
                    if (!groupOperationBusy) selected = ArrayList(expandSelection(rows, selectedKeys))
                }),
                AppManagementAction(stringResource(R.string.export_selection), onClick = wrapWithSelection {
                    exportRows(selectedRows, false)
                }),
                AppManagementAction(stringResource(R.string.share_selected_source), onClick = wrapWithSelection {
                    exportRows(selectedRows, true)
                }),
                AppManagementAction("校验所选源", onClick = {
                    if (!groupOperationBusy) {
                        val urls = selectedRows.mapNotNull { it.bookUrl }
                        if (urls.isEmpty()) {
                            Toast.makeText(context, "所选源暂不支持校验", Toast.LENGTH_SHORT).show()
                        } else {
                            CheckSource.start(context, urls)
                            Toast.makeText(context, "已开始校验所选书源", Toast.LENGTH_SHORT).show()
                        }
                    }
                }),
                AppManagementAction("校验全部（新界面）", onClick = {
                    if (!groupOperationBusy) context.startActivity<CheckSourceActivity>()
                }),
                AppManagementAction("删除", danger = true, onClick = wrapWithSelection {
                    if (!groupOperationBusy) deletion = selectedRows
                }),
            ),
        ) { _ ->
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                ChoiceBar(
                    items = listOf(ALL_TAB to "全部") + SourceTab.entries.map { it.name to stringResource(it.labelRes) },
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
                        if (selectedTab != null) {
                            dragRows = dragRows.toMutableList().apply {
                                val fromIndex = from.index.coerceIn(indices)
                                val toIndex = to.index.coerceIn(indices)
                                add(toIndex, removeAt(fromIndex))
                            }
                        }
                    }
                    LaunchedEffect(reorderState.isAnyItemDragging) {
                        if (selectedTab != null && !reorderState.isAnyItemDragging &&
                            dragRows.map { it.key } != rows.map { it.key }
                        ) {
                            persistOrder(selectedTab, dragRows)
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        items(dragRows, key = { it.key }) { row ->
                            ReorderableItem(reorderState, key = row.key) { dragging ->
                                var menuExpanded by remember(row.key) { mutableStateOf(false) }
                                Row(
                                    Modifier.fillMaxWidth().zIndex(if (dragging) 1f else 0f)
                                        .then(
                                            if (selectedTab != null) {
                                                Modifier.longPressDraggableHandle(
                                                    onDragStarted = { sortMode = "manual" },
                                                )
                                            } else Modifier
                                        )
                                        .padding(horizontal = 16.dp, vertical = 16.dp),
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
                                Text(row.name, Modifier.weight(1f).clickable(enabled = !groupOperationBusy) {
                                    when {
                                        row.bookUrl != null -> startActivity<BookSourceEditActivity> {
                                            putExtra("sourceUrl", row.bookUrl)
                                        }
                                        row.rssUrl != null -> startActivity<RssSourceEditActivity> {
                                            putExtra("sourceUrl", row.rssUrl)
                                        }
                                        else -> detailSource = row
                                    }
                                }, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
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
                                        IconButton(modifier = Modifier.size(36.dp), enabled = !groupOperationBusy, onClick = {
                                            if (row.bookUrl != null) startActivity<BookSourceEditActivity> {
                                                putExtra("sourceUrl", row.bookUrl)
                                            } else startActivity<RssSourceEditActivity> {
                                                putExtra("sourceUrl", row.rssUrl)
                                            }
                                        }) {
                                            Icon(
                                                painterResource(R.drawable.ic_edit),
                                                "编辑 ${row.name}",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    } else {
                                        IconButton(modifier = Modifier.size(36.dp), enabled = !groupOperationBusy, onClick = { deletion = listOf(row) }) {
                                            Icon(Icons.Default.Delete, "删除 ${row.name}", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    Box {
                                        IconButton(modifier = Modifier.size(36.dp), enabled = !groupOperationBusy, onClick = { menuExpanded = true }) {
                                            Icon(
                                                painterResource(R.drawable.ic_more_vert),
                                                stringResource(R.string.more_menu),
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                            DropdownMenuItem(text = { Text("置顶", style = MaterialTheme.typography.bodyMedium) }, onClick = {
                                                menuExpanded = false
                                                sortMode = "manual"
                                                moveRow(row.tab(), row.key, true)
                                            })
                                            DropdownMenuItem(text = { Text("置底", style = MaterialTheme.typography.bodyMedium) }, onClick = {
                                                menuExpanded = false
                                                sortMode = "manual"
                                                moveRow(row.tab(), row.key, false)
                                            })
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
                text = { Text(source.detail + "\n" + source.key) },
                confirmButton = {
                    TextButton(onClick = { detailSource = null }) { Text("关闭") }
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
                    OutlinedTextField(
                        value = onlineImportUrl,
                        onValueChange = { onlineImportUrl = it },
                        label = { Text("URL") },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = onlineImportUrl.isNotBlank(),
                        onClick = {
                            val url = onlineImportUrl.trim()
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
                onImported = { _, _, name, count ->
                    showHomepageImport = false
                    homepageImportInitialText = ""
                    Toast.makeText(
                        context,
                        if (count > 0) "已导入「$name」（$count 项）" else "已导入「$name」",
                        Toast.LENGTH_LONG,
                    ).show()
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
                enabled = source.enabled,
                hasLogin = source.hasLoginUrl,
                updatedTime = source.lastUpdateTime,
                bookUrl = source.bookSourceUrl,
            )
        }
        SourceTab.RSS -> rssSources.map { source ->
            SourceRow(
                key = "rss:${source.sourceUrl}",
                name = source.sourceName,
                detail = source.sourceUrl,
                groups = source.sourceGroup.groups(),
                enabled = source.enabled,
                hasLogin = !source.loginUrl.isNullOrBlank(),
                updatedTime = source.lastUpdateTime,
                rssUrl = source.sourceUrl,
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
                enabled = source.enabled,
                homeSource = source,
            )
        }
        null -> SourceTab.entries.flatMap { sourceRows(it) }
    }

    private fun String?.groups(): List<String> =
        this?.splitNotBlank(AppPattern.splitGroupRegex).orEmpty().toList()

    private fun isPySource(fileName: String, content: String): Boolean {
        if (fileName.endsWith(".py", ignoreCase = true)) return true
        if (content.isBlank()) return false
        return content.contains("def ") || content.contains("import ") || content.contains("class ") ||
            content.contains("@app") || content.contains("#!/usr/bin/env python") || content.startsWith("#!")
    }
}

@Composable
private fun ChoiceBar(
    items: List<Pair<String, String>>,
    selected: String,
    onSelected: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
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
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
