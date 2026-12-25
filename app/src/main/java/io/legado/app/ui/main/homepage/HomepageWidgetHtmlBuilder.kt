package io.legado.app.ui.main.homepage

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser

object HomepageWidgetHtmlBuilder {

    const val BASE_URL = "https://appassets.androidplatform.net/"
    private const val RUNTIME_ASSET = "web/homepage-widget/runtime.html"
    private val gson = Gson()

    fun build(context: Context, files: HomepageWidgetFiles, contextJson: String): String {
        val runtime = runCatching {
            context.assets.open(RUNTIME_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault(fallbackRuntime())
        val boot = JsonObject().apply {
            addProperty("css", files.css)
            addProperty("html", files.html)
            addProperty("js", files.js)
            val parsed = runCatching { JsonParser.parseString(contextJson) }.getOrNull()
            if (parsed != null && parsed.isJsonObject) add("context", parsed) else add("context", JsonObject())
        }
        val bootJson = escapeScriptJson(gson.toJson(boot))
        return runtime.replace("__HP_BOOT_SCRIPT__", "window.__HP_BOOT__ = $bootJson;")
    }

    /** 统一转义注入到 <script> 的 JSON，防止提前闭合标签或破坏 JS 语法 */
    fun escapeScriptJson(json: String): String = json
        .replace("</", "<\\/")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

    fun buildStandalone(files: HomepageWidgetFiles): String {
        val css = files.css.replace("</style", "<\\/style", ignoreCase = true)
        val js = files.js.replace("</script", "<\\/script", ignoreCase = true)
        return """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>$css</style>
</head>
<body>
${files.html}
<script>$js</script>
</body>
</html>"""
    }

    private fun fallbackRuntime(): String = """<!DOCTYPE html><html><head><meta charset="utf-8"><script>__HP_BOOT_SCRIPT__</script></head><body><div id="hp-root"></div></body></html>"""
}
