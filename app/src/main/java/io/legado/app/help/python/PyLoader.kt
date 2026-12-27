package io.legado.app.help.python

import android.net.Uri
import androidx.annotation.Keep
import com.chaquo.python.PyObject
import com.google.gson.Gson
import io.legado.app.utils.LogUtils
import splitties.init.appCtx
import java.io.File

/**
 * Python 插件加载器：管理用户安装的插件模块。
 *
 * 插件目录结构：filesDir/plugins/<pluginId>/plugin.py + meta.json
 *
 * 安装流程：SAF 读取 -> 规范化 -> 冲突检测 -> 复制 -> py_compile -> reload
 * 重载流程：clear sys.modules -> 重新导入 -> 注册解析器
 * 卸载流程：删除目录 -> reload
 */
object PyLoader {

    private const val TAG = "PyLoader"

    private val pluginsDir: File by lazy {
        File(appCtx.filesDir, "plugins").apply { mkdirs() }
    }

    private val gson = Gson()

    /** 插件元信息 */
    @Keep
    data class PyPluginMeta(
        val id: String = "",
        val name: String = "",
        val group: String = "",
        val version: String = "1.0.0",
        val type: String = "video",
        val author: String = "",
        val desc: String = "",
        val permissions: List<String> = emptyList(),
        /** TVBox 站点扩展参数（Spider.init 的 extend） */
        val extend: String = "",
    )

    /** 插件完整信息（元信息 + 是否已加载） */
    @Keep
    data class PyPlugin(
        val meta: PyPluginMeta,
        val loaded: Boolean,
    )

    /**
     * 安装插件：从内容字符串写入插件文件并 reload。
     * 返回是否成功。
     */
    fun install(pluginId: String, pyContent: String, metaJson: String): Boolean {
        return try {
            val pluginDir = File(pluginsDir, pluginId)
            pluginDir.mkdirs()

            File(pluginDir, "plugin.py").writeText(pyContent)
            File(pluginDir, "meta.json").writeText(metaJson)

            compilePlugin(pluginDir)
            reload()
        } catch (e: Exception) {
            LogUtils.d(TAG, "install failed: $pluginId: ${e.message}")
            false
        }
    }

    /**
     * 安装插件：按元信息对象写入 meta.json 并 reload。
     */
    fun install(pluginId: String, pyContent: String, meta: PyPluginMeta): Boolean {
        val normalized = meta.copy(id = pluginId)
        return install(pluginId, pyContent, gson.toJson(normalized))
    }

    /**
     * 从 SAF Uri 安装插件。
     * 文件名作为 pluginId（去除 .py 扩展名）。
     * 自定义显示名称写入 meta.json。
     */
    fun installFromUri(uri: Uri, displayName: String? = null): Boolean {
        return try {
            val name = uri.lastPathSegment?.substringAfterLast('/')
                ?: displayName?.ifBlank { null }
                ?: "plugin.py"
            val pluginId = name.substringBeforeLast('.').ifBlank { "plugin" }
            val pyContent = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: return false

            val meta = PyPluginMeta(
                id = pluginId,
                name = displayName?.ifBlank { pluginId } ?: pluginId,
                type = "video"
            )

            // 如果 uri 指向一个目录（rar/zip），需要解压后读取 plugin.py
            // 简化实现：仅支持单个 .py 文件
            install(pluginId, pyContent, meta)
        } catch (e: Exception) {
            LogUtils.d(TAG, "installFromUri failed: ${e.message}")
            false
        }
    }

    /**
     * 重载所有插件。
     * 返回是否成功。
     */
    fun reload(): Boolean {
        return try {
            // 暂停任务队列，等当前任务完成
            PyTaskQueue.pause()

            val helper = PythonEnv.module("pyloader")
            if (helper == null) {
                LogUtils.d(TAG, "pyloader module not available")
                PyTaskQueue.resume()
                return false
            }

            LogUtils.d(TAG, "reloading plugins from: ${pluginsDir.absolutePath}")
            val result = helper.callAttr("reload_all", pluginsDir.absolutePath)
            LogUtils.d(TAG, "reload result: ${result?.size ?: 0} plugins")

            // 注册插件解析器到 PythonEnv
            PythonEnv.setPluginResolver { pluginId ->
                helper.callAttr("get_plugin", pluginId) as? PyObject
            }

            // 清空队列中的过期任务
            PyTaskQueue.clearPending()

            // 恢复任务队列
            PyTaskQueue.resume()

            true
        } catch (e: Exception) {
            LogUtils.d(TAG, "reload failed: ${e.message}")
            PyTaskQueue.resume()
            false
        }
    }

    /**
     * 卸载插件。
     */
    fun uninstall(pluginId: String): Boolean {
        return try {
            val pluginDir = File(pluginsDir, pluginId)
            if (pluginDir.exists()) {
                if (!pluginDir.deleteRecursively()) return false
            }
            reload()
        } catch (e: Exception) {
            LogUtils.d(TAG, "uninstall failed: $pluginId: ${e.message}")
            false
        }
    }

    /**
     * 读取已安装插件元信息。
     */
    fun getMeta(pluginId: String): PyPluginMeta? {
        return try {
            val metaFile = File(File(pluginsDir, pluginId), "meta.json")
            if (!metaFile.exists()) return null
            val meta = gson.fromJson(metaFile.readText(), PyPluginMeta::class.java) ?: return null
            meta.copy(id = meta.id.ifBlank { pluginId }, group = meta.group.orEmpty())
        } catch (e: Exception) {
            LogUtils.d(TAG, "getMeta failed: $pluginId: ${e.message}")
            null
        }
    }

    /**
     * 读取已安装插件源码。
     */
    fun getContent(pluginId: String): String? {
        return try {
            val pluginFile = File(File(pluginsDir, pluginId), "plugin.py")
            if (!pluginFile.exists()) null else pluginFile.readText()
        } catch (e: Exception) {
            LogUtils.d(TAG, "getContent failed: $pluginId: ${e.message}")
            null
        }
    }

    /**
     * 列出已安装插件。
     */
    fun listInstalled(): List<PyPlugin> {
        return pluginsDir.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { dir ->
                val metaFile = File(dir, "meta.json")
                if (!metaFile.exists()) return@mapNotNull null
                val meta = gson.fromJson(metaFile.readText(), PyPluginMeta::class.java)
                    ?.let { it.copy(id = dir.name, group = it.group.orEmpty()) }
                    ?: return@mapNotNull null
                PyPlugin(meta, isLoaded(dir.name))
            }
            ?: emptyList()
    }

    /**
     * 检查插件是否已加载。
     */
    fun isLoaded(pluginId: String): Boolean {
        return try {
            val helper = PythonEnv.module("pyloader") ?: return false
            helper.callAttr("is_plugin_loaded", pluginId).toBoolean()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 获取插件模块。
     */
    fun getModule(pluginId: String): PyObject? {
        return try {
            val helper = PythonEnv.module("pyloader") ?: return null
            val module = helper.callAttr("get_plugin", pluginId)
            if (module == null) {
                LogUtils.d(TAG, "getModule: plugin not loaded: $pluginId")
            }
            module
        } catch (e: Exception) {
            LogUtils.d(TAG, "getModule failed: $pluginId: ${e.message}")
            null
        }
    }

    /**
     * 获取插件加载错误信息（如 ModuleNotFoundError 等），无错误返回 null。
     */
    fun getLoadError(pluginId: String): String? {
        return try {
            val helper = PythonEnv.module("pyloader") ?: return null
            val result = helper.callAttr("get_load_error", pluginId)?.toString()
            if (result == null || result == "None") null else result
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 编译插件为字节码（py_compile）。
     */
    private fun compilePlugin(pluginDir: File): Boolean {
        return try {
            val pyCompile = PythonEnv.get()?.getModule("py_compile")
            val pluginFile = File(pluginDir, "plugin.py").absolutePath
            pyCompile?.callAttr("compile", pluginFile)
            true
        } catch (e: Exception) {
            LogUtils.d(TAG, "compile failed: ${e.message}")
            false
        }
    }
}
