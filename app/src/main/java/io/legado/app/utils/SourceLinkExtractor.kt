package io.legado.app.utils

/**
 * 从任意粘贴文本中提取书源 / 订阅源 / py 源的网络链接。
 *
 * 在基础正则之上补充了这些真实场景的处理：
 * - 中文标点、全角引号、括号、书名号紧贴链接时不再被算进链接；
 * - 链接尾部夹带说明文字（中英文混排）时自动截断；
 * - 括号 / 方括号按配对关系保留，Markdown、HTML、JSON 里的链接都能正确取出；
 * - hxxp / hxxps 等防屏蔽写法自动还原，常见代码托管 / CDN 域名的无协议地址自动补全 https；
 * - github / gitee 的网页地址自动转换为可直接下载的 raw 地址；
 * - 解码 HTML 实体并清理零宽字符。
 */
object SourceLinkExtractor {

    private val schemeUrlRegex = Regex(
        """(?i)(?:h[txx]{2}ps?|https?)://[^\s\u0000-\u001F\u007F"'<>\u2018-\u201F\u3000-\u303F\uFF00-\uFFEF\u4E00-\u9FFF\u3400-\u4DBF\u3040-\u30FF\uAC00-\uD7AF]+""",
    )
    private const val cdnHosts =
        """(?:githubusercontent\.com|jsdelivr\.net|gitee\.com|gitcode\.com|ghproxy\.com|gh-proxy\.com|""" +
            """staticfile\.org|unpkg\.com|gitlab\.com|bitbucket\.org|npmmirror\.com|fastgit\.org)"""
    private val bareHostRegex = Regex(
        """(?i)(?:www\.(?:[a-z0-9-]+\.)+[a-z]{2,}|(?:[a-z0-9-]+\.)*$cdnHosts)/[^\s\u0000-\u001F\u007F"'<>\u2018-\u201F\u3000-\u303F\uFF00-\uFFEF\u4E00-\u9FFF\u3400-\u4DBF\u3040-\u30FF\uAC00-\uD7AF]+""",
    )
    private val trailingPunctuation = ".,;:!?。，；：！？、…\"'`’”*_~|\\^".toSet()
    private val fullAngleSet = "「」『』【】《》（）“”‘’、，；：！？".toSet()
    private val lineAnchorRegex = Regex("""#L\d+(?:-L\d+)?$""", RegexOption.IGNORE_CASE)
    private val htmlLikeRegex = Regex("""^\s*(?:<!doctype\s+html|<html|<\?xml|<head|<body)""", RegexOption.IGNORE_CASE)

    private fun Char.isCJK(): Boolean =
        this in '\u4E00'..'\u9FFF' || this in '\u3400'..'\u4DBF' ||
            this in '\u3040'..'\u30FF' || this in '\uAC00'..'\uD7AF'

    /** 提取全部链接（已清洗、补全协议、转换网页地址），保持出现顺序并去重 */
    fun extract(text: String): List<String> {
        val normalized = normalize(text)
        if (normalized.isBlank()) return emptyList()
        val found = LinkedHashSet<String>()
        schemeUrlRegex.findAll(normalized).forEach { clean(it.value)?.let { url -> found.add(url) } }
        bareHostRegex.findAll(normalized).forEach { clean(it.value)?.let { url -> found.add(url) } }
        return found.map { convertPageLink(it) }.distinct()
    }

    /** 提取并按「json → txt → py → 其它」排序，直链优先 */
    fun extractSorted(text: String): List<String> = extract(text).sortedBy { priority(it) }

    /** 是否为可直接当作源内容的直链 */
    fun isDirectSourceLink(url: String): Boolean = priority(url) < 3

    /** 内容是否像网页而不是源内容 */
    fun looksLikeHtml(content: String): Boolean = htmlLikeRegex.containsMatchIn(content)

    private fun priority(url: String): Int {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".json") -> 0
            path.endsWith(".txt") -> 1
            path.endsWith(".py") -> 2
            else -> 3
        }
    }

    private fun normalize(text: String): String {
        var out = text.replace("\uFEFF", "")
            .replace(Regex("[\\u200B-\\u200D\\u2060]"), "")
            .replace('\u00A0', ' ')
            .replace('\u3000', ' ')
        out = out.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        return out
    }

    private fun clean(raw: String): String? {
        var url = raw.trim()
        // 合法链接中不会出现中文与全角字符，遇到即截断（处理链接后紧跟说明文字的情况）
        val cut = url.indexOfFirst { it.isCJK() || it in fullAngleSet }
        if (cut >= 0) url = url.substring(0, cut)
        url = stripUnbalancedTail(url)
        url = url.trim { it in trailingPunctuation || it.isWhitespace() }
        url = stripUnbalancedTail(url)
        if (url.isEmpty()) return null
        url = fixScheme(url)
        url = lineAnchorRegex.replace(url, "")
        return url.takeIf { hasValidHost(it) }
    }

    /** 去掉尾部不配对的闭合括号 / 方括号 / 花括号 */
    private fun stripUnbalancedTail(url: String): String {
        var out = url
        while (true) {
            val last = out.lastOrNull() ?: break
            val open = when (last) {
                ')' -> '('
                ']' -> '['
                '}' -> '{'
                else -> null
            } ?: break
            if (out.count { it == open } < out.count { it == last }) out = out.dropLast(1) else break
        }
        return out
    }

    private fun fixScheme(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.startsWith("hxxp://") -> "http://" + url.substring(7)
            lower.startsWith("hxxps://") -> "https://" + url.substring(8)
            lower.startsWith("http://") || lower.startsWith("https://") -> url
            else -> "https://$url"
        }
    }

    private fun hasValidHost(url: String): Boolean {
        val host = url.substringAfter("://", "").substringBefore('/').substringBefore('?')
            .substringBefore(':').substringBefore('#')
        if (host.isEmpty()) return false
        return host == "localhost" || host.contains('.') || host.contains('[')
    }

    /** github / gitee 网页地址转换为可直接下载的 raw 地址 */
    private fun convertPageLink(url: String): String {
        val query = url.substringAfter('?', "")
        val queryKeep = if (query.isNotEmpty() && queryKeepAllowed(query)) "?$query" else ""
        val base = url.substringBefore('#').substringBefore('?')
        val lower = base.lowercase()
        fun rebuild(host: String, prefix: String, marker: String, rawHost: String, rawMarker: String): String? {
            if (!lower.contains("$host/")) return null
            val after = base.substringAfter(host, "").substringAfter('/')
            val parts = after.split(marker)
            if (parts.size < 2) return null
            val repo = parts[0].trim('/')
            if (repo.count { it == '/' } != 1) return null
            val path = parts.drop(1).joinToString(marker)
            if (path.isBlank()) return null
            return "https://$rawHost/$repo/$rawMarker$path"
        }
        rebuild("github.com/", "github.com/", "/blob/", "raw.githubusercontent.com", "")
            ?.let { return it + queryKeep }
        rebuild("github.com/", "github.com/", "/raw/", "raw.githubusercontent.com", "")
            ?.let { return it + queryKeep }
        rebuild("gitee.com/", "gitee.com/", "/blob/", "gitee.com", "raw/")
            ?.let { return it + queryKeep }
        return base + queryKeep + url.substringAfter('#', "").let { if (it.isEmpty()) "" else "#$it" }
    }

    private fun queryKeepAllowed(query: String): Boolean {
        val lower = query.lowercase()
        return lower.contains("raw=true") || lower.startsWith("token=") || lower.startsWith("access_token=") ||
            lower.startsWith("key=") || lower.startsWith("sign=")
    }
}
