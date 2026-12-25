package io.legado.app.model.localBook

import android.text.InputFilter
import android.text.Spanned
import io.legado.app.data.entities.Book
import io.legado.app.utils.GSON

object CustomContentStyle {
    private const val KEY = "customContentStyle"
    const val MAX_LENGTH = 512 * 1024
    const val MAX_LABEL = "512 KB"

    val DEFAULT_TEMPLATE: String = """
<style>
.rd-page { padding: 16px; font-family: sans-serif; color: var(--rd-text, #222); }
.rd-card { max-width: 900px; margin: 0 auto; }
.rd-title { font-size: 20px; font-weight: 700; margin: 0 0 10px; }
.rd-meta { font-size: 13px; color: #888; margin-bottom: 14px; }
.rd-content { font-size: 18px; line-height: 1.8; }
.rd-content p { margin: 0 0 14px; }
.rd-images img { display: block; width: 100%; height: auto; margin: 0 auto 12px; border-radius: 6px; }
.rd-actions { display: flex; gap: 10px; justify-content: center; margin: 20px 0 8px; }
.rd-actions button { flex: 1; padding: 12px 8px; border: 0; border-radius: 8px; background: var(--rd-accent, #E53935); color: #fff; font-size: 15px; }
</style>
<div class="rd-page">
  <div class="rd-card">
    <div class="rd-title">{{title}}</div>
    <div class="rd-meta">{{book}} · {{author}} · {{chapter}} · {{index}}/{{total}}</div>
    <div class="rd-content">{{content}}</div>
    <div class="rd-images">{{images}}</div>
    <div class="rd-actions">
      <button id="rd-prev" type="button">上一章</button>
      <button id="rd-menu" type="button">菜单</button>
      <button id="rd-next" type="button">下一章</button>
    </div>
  </div>
</div>
<script>
(function () {
  function bind() {
    var ctx = window.__RD && window.__RD.getContext ? window.__RD.getContext() : {};
    var content = document.querySelector(".rd-content");
    if (content) content.style.display = ctx && ctx.imageBook ? "none" : "";
    var prev = document.getElementById("rd-prev");
    var menu = document.getElementById("rd-menu");
    var next = document.getElementById("rd-next");
    if (prev) prev.onclick = function () { window.__RD.prev(); };
    if (menu) menu.onclick = function () { window.__RD.toggleMenu(); };
    if (next) next.onclick = function () { window.__RD.next(); };
  }
  if (window.__RD) {
    window.__RD.on("data", bind);
    bind();
  }
})();
</script>
""".trimIndent()

    fun get(book: Book?): String = book?.variableMap?.get(KEY).orEmpty()

    fun set(book: Book, code: String?) {
        val value = code.orEmpty()
        if (value.isBlank()) {
            book.variableMap.remove(KEY)
        } else {
            book.variableMap[KEY] = value
        }
        book.variable = GSON.toJson(book.variableMap)
    }

    fun isEnabled(book: Book?): Boolean = get(book).isNotBlank()

    fun utf8Length(value: CharSequence?): Int {
        if (value == null) return 0
        var bytes = 0
        var index = 0
        val length = value.length
        while (index < length) {
            val ch = value[index]
            val code = ch.code
            when {
                code < 0x80 -> bytes += 1
                code < 0x800 -> bytes += 2
                Character.isHighSurrogate(ch) &&
                    index + 1 < length &&
                    Character.isLowSurrogate(value[index + 1]) -> {
                    bytes += 4
                    index++
                }
                else -> bytes += 3
            }
            index++
        }
        return bytes
    }

    fun truncateToUtf8(value: String, maxBytes: Int): String {
        if (utf8Length(value) <= maxBytes) return value
        if (maxBytes <= 0) return ""
        var bytes = 0
        val builder = StringBuilder(value.length)
        var index = 0
        val length = value.length
        while (index < length) {
            val codePoint = value.codePointAt(index)
            val charCount = Character.charCount(codePoint)
            val size = when {
                codePoint <= 0x7F -> 1
                codePoint <= 0x7FF -> 2
                codePoint <= 0xFFFF -> 3
                else -> 4
            }
            if (bytes + size > maxBytes) break
            bytes += size
            builder.appendCodePoint(codePoint)
            index += charCount
        }
        return builder.toString()
    }

    fun isValid(code: String?): Boolean = utf8Length(code) <= MAX_LENGTH

    fun validate(code: String?): String? {
        return if (isValid(code)) null else "正文内容样式不能超过 $MAX_LABEL"
    }

    class Utf8LengthFilter(private val maxBytes: Int = MAX_LENGTH) : InputFilter {
        override fun filter(
            source: CharSequence?,
            start: Int,
            end: Int,
            dest: Spanned?,
            dstart: Int,
            dend: Int,
        ): CharSequence? {
            if (source == null || start >= end) return null
            val inserted = source.subSequence(start, end).toString()
            val destLength = dest?.length ?: 0
            val from = dstart.coerceIn(0, destLength)
            val to = dend.coerceIn(from, destLength)
            val baseBytes = utf8Length(dest?.subSequence(0, from)) +
                utf8Length(dest?.subSequence(to, destLength))
            val allowed = (maxBytes - baseBytes).coerceAtLeast(0)
            if (utf8Length(inserted) <= allowed) return null
            if (allowed == 0) return ""
            val cut = truncateToUtf8(inserted, allowed)
            return if (cut == inserted) null else cut
        }
    }
}
