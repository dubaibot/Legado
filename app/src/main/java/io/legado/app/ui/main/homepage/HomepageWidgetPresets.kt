package io.legado.app.ui.main.homepage

import android.content.Context
import com.google.gson.Gson

data class HomepageWidgetPreset(
    val id: String,
    val name: String,
    val description: String = "",
    val widgets: List<String> = emptyList(),
)

object HomepageWidgetPresets {

    private const val PRESETS_INDEX = "web/homepage-widget/presets.json"
    private const val PRESETS_DIR = "web/homepage-widget/presets"
    private val gson = Gson()

    fun list(context: Context): List<HomepageWidgetPreset> {
        return runCatching {
            val json = context.assets.open(PRESETS_INDEX)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            gson.fromJson(json, Array<HomepageWidgetPreset>::class.java).orEmpty().toList()
        }.getOrDefault(emptyList())
    }

    fun loadFiles(context: Context, presetId: String): HomepageWidgetFiles? {
        val id = presetId.takeIf { it.matches(Regex("[a-z0-9-]{1,40}")) } ?: return null
        return runCatching {
            val base = "$PRESETS_DIR/$id"
            HomepageWidgetFiles(
                html = readAsset(context, "$base/index.html"),
                css = readAsset(context, "$base/style.css"),
                js = readAsset(context, "$base/app.js"),
            )
        }.getOrNull()
    }

    private fun readAsset(context: Context, path: String): String =
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
}
