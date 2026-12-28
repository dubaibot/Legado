package io.legado.app.ui.file

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.databinding.ActivityTranslucenceBinding
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.IntentData
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.ui.widget.text.AccentBgTextView
import io.legado.app.utils.ACache
import io.legado.app.utils.SelectImageContract
import io.legado.app.utils.checkWrite
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getJsonArray
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.PublicMediaDir
import io.legado.app.utils.launch
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import splitties.init.appCtx
import java.io.File

class HandleFileActivity :
    VMBaseActivity<ActivityTranslucenceBinding, HandleFileViewModel>(),
    FilePickerDialog.CallBack {

    override val binding by viewBinding(ActivityTranslucenceBinding::inflate)
    override val viewModel by viewModels<HandleFileViewModel>()
    private var mode = 0
    private var multiple = false
    private var inlineInputMode = HandleFileContract.INLINE_NONE
    private var currentSavePath: String? = null
    private var allowExtensions: Array<String>? = null

    private val selectDocTree =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let {
                if (uri.isContentScheme()) {
                    val modeFlags =
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    contentResolver.takePersistableUriPermission(uri, modeFlags)
                }
                onResult(Intent().setData(uri))
            } ?: finish()
        }

    private val selectDoc = registerForActivityResult(
        object : androidx.activity.result.contract.ActivityResultContract<Array<String>, Intent?>() {
            override fun createIntent(context: Context, input: Array<String>): Intent {
                return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    if (input.isNotEmpty()) {
                        type = "*/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, input)
                    } else {
                        type = "*/*"
                    }
                    if (multiple) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                }
            }

            override fun parseResult(resultCode: Int, intent: Intent?): Intent? {
                return intent
            }
        }
    ) { intent ->
        intent?.let {
            if (it.clipData != null) {
                val clipData = it.clipData!!
                val uris = (0 until clipData.itemCount).mapNotNull { i -> clipData.getItemAt(i).uri }
                uris.forEach { uri ->
                    if (uri.isContentScheme()) {
                        val modeFlags =
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        try {
                            contentResolver.takePersistableUriPermission(uri, modeFlags)
                        } catch (_: SecurityException) { }
                    }
                }
                onResult(Intent().apply { setClipData(clipData) })
            } else {
                val uri = it.data
                if (uri != null) {
                    if (uri.isContentScheme()) {
                        val modeFlags =
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        try {
                            contentResolver.takePersistableUriPermission(uri, modeFlags)
                        } catch (_: SecurityException) { }
                    }
                    onResult(Intent().setData(uri))
                }
            }
        } ?: finish()
    }

    private val selectImage = registerForActivityResult(SelectImageContract()) {
        it.uri?.let { uri ->
            onResult(Intent().setData(uri))
        } ?: finish()
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        mode = intent.getIntExtra("mode", 0)
        multiple = intent.getBooleanExtra("multiple", false)
        inlineInputMode = intent.getIntExtra("inlineInputMode", HandleFileContract.INLINE_NONE)
        currentSavePath = intent.getStringExtra("currentSavePath")
        viewModel.errorLiveData.observe(this) {
            toastOnUi(it)
            finish()
        }
        allowExtensions = intent.getStringArrayExtra("allowExtensions")
        val selectList: ArrayList<SelectItem<Int>> = when (mode) {
            HandleFileContract.DIR_SYS -> getDirActions(true)
            HandleFileContract.DIR -> getDirActions()
            HandleFileContract.FILE -> getFileActions()
            HandleFileContract.EXPORT -> arrayListOf(
                SelectItem(getString(R.string.upload_url), 111)
            ).apply {
                addAll(getDirActions())
            }

            HandleFileContract.IMAGE -> getImageActions()
            else -> arrayListOf()
        }
        intent.getJsonArray<SelectItem<Int>>("otherActions")?.let {
            selectList.addAll(it)
        }
        val title = intent.getStringExtra("title") ?: let {
            when (mode) {
                HandleFileContract.EXPORT -> return@let getString(R.string.export)
                HandleFileContract.DIR -> return@let getString(R.string.select_folder)
                HandleFileContract.IMAGE -> return@let getString(R.string.select_image)
                else -> return@let getString(R.string.select_file)
            }
        }
        if (inlineInputMode == HandleFileContract.INLINE_NONE) {
            alert(title) {
                items(selectList) { _, item, _ -> onSelectItem(item) }
                onCancelled {
                    finish()
                }
            }
        } else {
            showCustomFolderPicker(title, selectList)
        }
    }

    private fun onSelectItem(item: SelectItem<Int>) {
        when (item.value) {
            HandleFileContract.DIR -> kotlin.runCatching {
                selectDocTree.launch()
            }.onFailure {
                AppLog.put(getString(R.string.open_sys_dir_picker_error), it, true)
                checkPermissions {
                    FilePickerDialog.show(
                        supportFragmentManager,
                        mode = HandleFileContract.DIR
                    )
                }
            }

            HandleFileContract.FILE -> kotlin.runCatching {
                selectDoc.launch(typesOfExtensions(allowExtensions))
            }.onFailure {
                AppLog.put(getString(R.string.open_sys_dir_picker_error), it, true)
                checkPermissions {
                    FilePickerDialog.show(
                        supportFragmentManager,
                        mode = HandleFileContract.FILE,
                        allowExtensions = allowExtensions
                    )
                }
            }

            HandleFileContract.IMAGE -> {
                selectImage.launch()
            }

            10 -> checkPermissions {
                @Suppress("DEPRECATION")
                lifecycleScope.launchWhenResumed {
                    FilePickerDialog.show(
                        supportFragmentManager,
                        mode = HandleFileContract.DIR
                    )
                }
            }

            11 -> checkPermissions {
                @Suppress("DEPRECATION")
                lifecycleScope.launchWhenResumed {
                    FilePickerDialog.show(
                        supportFragmentManager,
                        mode = HandleFileContract.FILE,
                        allowExtensions = allowExtensions
                    )
                }
            }

            111 -> getFileData()?.let {
                viewModel.upload(it.first, it.second, it.third) { url ->
                    val uri = url.toUri()
                    setResult(RESULT_OK, Intent().setData(uri))
                    finish()
                }
            }

            112 -> checkPermissions { // 手动输入目录路径（仅非 inline 模式，点击只聚焦输入框）
                showInputDirectoryDialog()
            }

            113 -> checkPermissions { // 手动输入图片链接
                showInputImgSrcDialog()
            }

            else -> {
                val path = item.title
                val uri = if (path.isContentScheme()) {
                    path.toUri()
                } else {
                    Uri.fromFile(File(path))
                }
                onResult(Intent().setData(uri))
            }
        }
    }

    /** 订阅源图片保存专用弹窗：INLINE_SET_FOLDER 设默认路径；INLINE_BATCH_SAVE 批量保存 */
    private fun showCustomFolderPicker(
        title: String,
        selectList: ArrayList<SelectItem<Int>>
    ) {
        val isBatch = inlineInputMode == HandleFileContract.INLINE_BATCH_SAVE
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        fun rowParams() = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        // 只保留「系统文件夹选择器」「自带文件夹选择器」两项
        selectList.filter { it.value == HandleFileContract.DIR || it.value == 10 }
            .forEach { item ->
                val row = layoutInflater.inflate(
                    android.R.layout.simple_list_item_1, container, false
                )
                row.findViewById<TextView>(android.R.id.text1).text = item.title
                row.setOnClickListener { onSelectItem(item) }
                container.addView(row, rowParams())
            }
        if (isBatch) {
            val currentRow = layoutInflater.inflate(
                android.R.layout.simple_list_item_1, container, false
            )
            currentRow.findViewById<TextView>(android.R.id.text1).text = "当前保存路径"
            currentRow.setOnClickListener {
                val path = currentSavePath
                if (path.isNullOrEmpty()) {
                    toastOnUi("尚未设置保存路径")
                } else {
                    onResult(Intent().setData(path.toUri()))
                }
            }
            container.addView(currentRow, rowParams())
        }
        val inputBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
            editView.hint = if (isBatch) "请输入目录路径" else "点击输入本地目录路径"
            if (isBatch) {
                val last = ACache.get().getAsString(MANUAL_DIR_INPUT_KEY) ?: currentSavePath
                if (!last.isNullOrEmpty()) {
                    editView.setText(last)
                    editView.setSelection(last.length)
                }
            }
        }
        container.addView(inputBinding.root, rowParams())
        val bottomBar = FrameLayout(this).apply {
            setPadding(0, 0, 16, 12)
        }
        if (isBatch) {
            val saveView = AccentBgTextView(this).apply {
                text = "保存"
                gravity = Gravity.CENTER
                setPadding(32, 20, 32, 20)
            }
            saveView.setOnClickListener {
                val input = inputBinding.editView.text.toString().trim()
                val path = input.ifEmpty { currentSavePath }
                if (path.isNullOrEmpty()) {
                    toastOnUi("请输入目录路径")
                } else {
                    applyManualDirectory(path)
                }
            }
            bottomBar.addView(
                saveView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.END
                )
            )
        }
        container.addView(bottomBar, rowParams())
        alert(title) {
            customView { container }
            onCancelled {
                // 设默认文件夹模式：无确认按钮，关闭弹窗即把输入路径作为默认保存文件夹
                if (!isBatch) {
                    val input = inputBinding.editView.text.toString().trim()
                    if (input.isNotEmpty()) {
                        applyManualDirectory(input)
                        finish()
                        return@onCancelled
                    }
                }
                finish()
            }
        }
    }

    /**
     * 校验并创建手动输入目录，成功时缓存输入路径并返回 Uri。
     *
     * 位于公共存储标准目录（Pictures、DCIM、Download 等）下的路径不再要求 File 可直接写入：
     * Android 11+ 未授予「所有文件访问」时，其它应用创建的子目录无法直接建文件，
     * 这类目录统一交给 MediaStore 写入（见 PublicMediaDir.writeImage），目录不存在时由系统自动创建。
     */
    private fun applyManualDirectory(inputPath: String): Boolean {
        if (inputPath.isBlank()) {
            toastOnUi(getString(R.string.empty_directory_input))
            return false
        }
        val file = File(inputPath.trim())
        var ancestor = file.parentFile
        while (ancestor != null && !ancestor.exists()) {
            ancestor = ancestor.parentFile
        }
        if (ancestor == null || !isExternalStorage(ancestor)) {
            toastOnUi(getString(R.string.invalid_directory))
            return false
        }
        val inPublicMediaDir = PublicMediaDir.relativePath(file) != null
        if (file.exists() && !file.isDirectory) {
            toastOnUi(getString(R.string.invalid_directory))
            return false
        }
        if (!file.exists() && !file.mkdirs() && !inPublicMediaDir) {
            toastOnUi(getString(R.string.invalid_directory))
            return false
        }
        // 公共标准目录下允许暂不可直接写入；其它目录必须可写
        if (!inPublicMediaDir && !file.checkWrite()) {
            toastOnUi(getString(R.string.invalid_directory))
            return false
        }
        ACache.get().put(MANUAL_DIR_INPUT_KEY, file.absolutePath)
        onResult(Intent().setData(Uri.fromFile(file)))
        return true
    }

    companion object {
        private const val MANUAL_DIR_INPUT_KEY = "manual_dir_input_path"
    }

    private fun showInputDirectoryDialog() {
        val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
            editView.hint = getString(R.string.enter_directory_path)
        }

        alert(getString(R.string.manual_input)) {
            customView { alertBinding.root }
            okButton {
                val inputPath = alertBinding.editView.text.toString()
                if (inputPath.isBlank()) {
                    toastOnUi(getString(R.string.empty_directory_input))
                    return@okButton
                }
                val file = File(inputPath)
                if (file.exists() &&
                    file.isDirectory &&
                    isExternalStorage(file) &&
                    file.checkWrite()
                ) {
                    onResult(Intent().setData(Uri.fromFile(file)))
                } else {
                    toastOnUi(getString(R.string.invalid_directory))
                }
            }
            onDismiss {
                finish()
            }
            cancelButton()
        }
    }

    private fun showInputImgSrcDialog() {
        val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
            editView.hint = getString(R.string.enter_img_src_path)
        }

        alert(getString(R.string.manual_input)) {
            customView { alertBinding.root }
            okButton {
                val inputPath = alertBinding.editView.text.toString()
                if (inputPath.isBlank()) {
                    toastOnUi(getString(R.string.empty_img_src_input))
                    return@okButton
                }
                if (inputPath.startsWith("http", true)) {
                    onResult(Intent().setData(inputPath.toUri()))
                    return@okButton
                }
                val file = File(inputPath)
                if (file.exists() &&
                    file.isFile &&
                    isExternalStorage(file) &&
                    file.canRead()
                ) {
                    onResult(Intent().setData(Uri.fromFile(file)))
                } else {
                    toastOnUi(getString(R.string.invalid_file_path))
                }
            }
            onDismiss {
                finish()
            }
            cancelButton()
        }
    }

    private fun isExternalStorage(path: File): Boolean {
        if (path.canonicalPath.startsWith(appCtx.externalFiles.parent!!)) {
            return false
        }
        try {
            if (Environment.isExternalStorageEmulated(path)) {
                return true
            }
        } catch (_: IllegalArgumentException) {
        }
        try {
            if (Environment.isExternalStorageRemovable(path)) {
                return true
            }
        } catch (_: IllegalArgumentException) {
        }
        return false
    }

    private fun getFileData(): Triple<String, Any, String>? {
        val fileName = intent.getStringExtra("fileName")
        val file = intent.getStringExtra("fileKey")?.let {
            IntentData.get<Any>(it)
        }
        val contentType = intent.getStringExtra("contentType")
        if (fileName != null && file != null && contentType != null) {
            return Triple(fileName, file, contentType)
        }
        return null
    }

    private fun getDirActions(onlySys: Boolean = false): ArrayList<SelectItem<Int>> {
        return if (onlySys) {
            arrayListOf(
                SelectItem(getString(R.string.sys_folder_picker), HandleFileContract.DIR),
                SelectItem(getString(R.string.manual_input), 112) // 添加手动输入选项
            )
        } else {
            arrayListOf(
                SelectItem(getString(R.string.sys_folder_picker), HandleFileContract.DIR),
                SelectItem(getString(R.string.app_folder_picker), 10),
                SelectItem(getString(R.string.manual_input), 112) // 添加手动输入选项
            )
        }
    }

    private fun getFileActions(): ArrayList<SelectItem<Int>> {
        return arrayListOf(
            SelectItem(getString(R.string.sys_file_picker), HandleFileContract.FILE),
            SelectItem(getString(R.string.app_file_picker), 11)
        )
    }

    private fun getImageActions(): ArrayList<SelectItem<Int>> {
        return arrayListOf(
            SelectItem(getString(R.string.sys_image_picker), HandleFileContract.IMAGE)
        ).apply {
            addAll(getFileActions())
            add(SelectItem(getString(R.string.manual_input_img_src), 113)) //手动输入图片链接
        }
    }

    private fun checkPermissions(success: (() -> Unit)? = null) {
        PermissionsCompat.Builder()
            .addPermissions(*Permissions.Group.STORAGE)
            .rationale(R.string.tip_perm_request_storage)
            .onGranted {
                success?.invoke()
            }
            .onDenied {
                finish()
            }
            .onError {
                finish()
            }
            .request()
    }

    private fun typesOfExtensions(allowExtensions: Array<String>?): Array<String> {
        val types = hashSetOf<String>()
        if (allowExtensions.isNullOrEmpty()) {
            types.add("*/*")
        } else {
            allowExtensions.forEach {
                when (it) {
                    "*" -> types.add("*/*")
                    "txt", "xml" -> types.add("text/*")
                    else -> {
                        val mime = MimeTypeMap.getSingleton()
                            .getMimeTypeFromExtension(it)
                            ?: "application/octet-stream"
                        types.add(mime)
                    }
                }
            }
        }
        return types.toTypedArray()
    }

    override fun onResult(data: Intent) {
        if (mode == HandleFileContract.EXPORT) {
            val uri = data.data
            uri ?: let { finish(); return }
            getFileData()?.let { fileData ->
                viewModel.saveToLocal(uri, fileData.first, fileData.second) { savedUri ->
                    setResult(RESULT_OK, Intent().setData(savedUri))
                    finish()
                }
            }
        } else {
            data.putExtra("value", intent.getStringExtra("value"))
            setResult(RESULT_OK, data)
            finish()
        }
    }
}