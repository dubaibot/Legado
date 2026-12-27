package io.legado.app.ui.association

import android.content.Context
import android.content.Intent
import android.content.ContextWrapper
import io.legado.app.ui.main.MainActivity
import io.legado.app.utils.startActivity

/**
 * 「打开刚导入源」的统一分发入口。
 *
 * - `book` / `py`：切到发现页并选中对应源（复用 HomeFragment 原有逻辑）
 * - `rss`：通过 [io.legado.app.ui.main.rss.RssSourceLauncher] 打开订阅源
 *
 * 当调用方不是 MainActivity 时，先回到 MainActivity 并携带目标参数，由其完成跳转。
 */
object SourceOpenDispatcher {

    const val EXTRA_SOURCE_TYPE = "readubai_imported_source_type"
    const val EXTRA_SOURCE_KEY = "readubai_imported_source_key"

    fun open(context: Context, type: String, key: String) {
        if (type.isBlank() || key.isBlank()) return
        val host = findActivity(context)
        if (host is MainActivity) {
            host.openImportedSource(type, key)
        } else if (host != null) {
            host.startActivity<MainActivity> {
                putExtra(EXTRA_SOURCE_TYPE, type)
                putExtra(EXTRA_SOURCE_KEY, key)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
    }

    private fun findActivity(context: Context): android.app.Activity? {
        var current: Context? = context
        while (current != null) {
            if (current is android.app.Activity) return current
            current = (current as? ContextWrapper)?.baseContext
        }
        return null
    }
}
