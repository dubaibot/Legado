package io.legado.app.ui.main.homepage

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

object HomepageWidgetResourceRegistry {

    private val HOST = Uri.parse(HomepageWidgetHtmlBuilder.BASE_URL).host
        ?: "appassets.androidplatform.net"
    private const val PREFIX = "/homepage-widget/res/"
    private const val MAX_ENTRIES = 512
    private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    private const val HASH_REGEX = "[0-9a-f]{16}"
    private const val SNIFF_BYTES = 512
    private val hashRegex = Regex(HASH_REGEX)
    private val extRegex = Regex("[a-zA-Z0-9]{1,5}")

    private val uriByHash = LinkedHashMap<String, String>(64, 0.75f, true)

    @Synchronized
    private fun remember(hash: String, raw: String) {
        uriByHash[hash] = raw
        while (uriByHash.size > MAX_ENTRIES) {
            uriByHash.remove(uriByHash.keys.first())
        }
    }

    @Synchronized
    private fun lookup(hash: String): String? = uriByHash[hash]

    fun toProxyUrl(raw: String): String {
        if (raw.isBlank()) return raw
        val trimmed = raw.trim()
        val isLocal = trimmed.startsWith("file://") ||
            trimmed.startsWith("content://") ||
            trimmed.startsWith("/")
        if (!isLocal) return trimmed
        val hash = sha256Hex(trimmed).take(16)
        remember(hash, trimmed)
        val ext = trimmed.substringBefore('?').substringAfterLast('.', "")
            .takeIf { extRegex.matches(it) }?.lowercase() ?: "png"
        return "https://$HOST$PREFIX$hash.$ext"
    }

    fun restore(url: String?): String? {
        if (url.isNullOrBlank()) return url
        val marker = "https://$HOST$PREFIX"
        if (!url.startsWith(marker)) return url
        val hash = url.removePrefix(marker)
            .substringBefore('?')
            .substringBefore('/')
            .substringBefore('.')
        return if (hashRegex.matches(hash)) lookup(hash) ?: url else url
    }

    fun intercept(context: Context, uri: Uri?): WebResourceResponse? {
        if (uri == null || uri.host != HOST) return null
        val segments = uri.pathSegments ?: return null
        if (segments.size < 3 || segments[0] != "homepage-widget" || segments[1] != "res") {
            return null
        }
        val hash = segments[2].substringBefore('.')
        if (!hashRegex.matches(hash)) return notFound()
        val raw = lookup(hash) ?: return notFound()
        val stream = openLocalStream(context, raw) ?: return notFound()
        return runCatching {
            val buffered = BufferedInputStream(stream, SNIFF_BYTES * 2)
            val mime = sniffImageMime(buffered, context, raw)
            val limited = LimitedInputStream(buffered, MAX_IMAGE_BYTES)
            WebResourceResponse(mime, null, limited).apply {
                setStatusCodeAndReasonPhrase(200, "OK")
                setResponseHeaders(
                    mapOf(
                        "Cache-Control" to "no-store",
                        "X-Content-Type-Options" to "nosniff",
                    ),
                )
            }
        }.getOrElse {
            runCatching { stream.close() }
            notFound()
        }
    }

    private fun openLocalStream(context: Context, raw: String): InputStream? {
        if (raw.startsWith("content://")) {
            return runCatching {
                context.contentResolver.openInputStream(Uri.parse(raw))
            }.getOrNull()
        }
        val path = if (raw.startsWith("file://")) {
            Uri.parse(raw).path
        } else {
            raw
        } ?: return null
        return runCatching {
            val file = File(path)
            val canonical = file.canonicalPath
            val allowedRoots = listOf(
                context.filesDir.canonicalPath,
                context.cacheDir.canonicalPath,
            )
            val allowed = allowedRoots.any { root ->
                canonical == root || canonical.startsWith(root + File.separator)
            }
            if (!allowed || !file.isFile || !file.canRead()) return null
            FileInputStream(file)
        }.getOrNull()
    }

    private fun sniffImageMime(
        stream: BufferedInputStream,
        context: Context,
        raw: String,
    ): String {
        stream.mark(SNIFF_BYTES + 1)
        val header = ByteArray(SNIFF_BYTES)
        val count = stream.read(header)
        stream.reset()
        if (count >= 8) {
            val h = header
            if (h[0] == 0x89.toByte() && h[1] == 0x50.toByte() &&
                h[2] == 0x4E.toByte() && h[3] == 0x47.toByte()
            ) return "image/png"
            if (h[0] == 0xFF.toByte() && h[1] == 0xD8.toByte() && h[2] == 0xFF.toByte()) {
                return "image/jpeg"
            }
            if (h[0] == 0x47.toByte() && h[1] == 0x49.toByte() &&
                h[2] == 0x46.toByte() && h[3] == 0x38.toByte()
            ) return "image/gif"
            if (h[0] == 0x52.toByte() && h[1] == 0x49.toByte() &&
                h[2] == 0x46.toByte() && h[3] == 0x46.toByte() &&
                h[8] == 0x57.toByte() && h[9] == 0x45.toByte() &&
                h[10] == 0x42.toByte() && h[11] == 0x50.toByte()
            ) return "image/webp"
        }
        if (looksLikeSvg(header, count)) return "image/svg+xml"
        if (raw.substringBefore('?').lowercase().endsWith(".svg")) return "image/svg+xml"
        val resolverType = runCatching {
            context.contentResolver.getType(Uri.parse(raw))
        }.getOrNull()
        return when (resolverType?.lowercase()) {
            "image/png" -> "image/png"
            "image/jpeg", "image/jpg" -> "image/jpeg"
            "image/webp" -> "image/webp"
            "image/gif" -> "image/gif"
            "image/svg+xml" -> "image/svg+xml"
            else -> "application/octet-stream"
        }
    }

    private fun looksLikeSvg(header: ByteArray, count: Int): Boolean {
        if (count <= 0) return false
        val text = String(header, 0, count, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (!text.startsWith("<")) return false
        return text.contains("<svg", ignoreCase = true)
    }

    private fun notFound(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))).apply {
            setStatusCodeAndReasonPhrase(404, "Not Found")
        }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        val chars = CharArray(digest.size * 2)
        val hex = "0123456789abcdef"
        digest.forEachIndexed { index, byte ->
            val v = byte.toInt() and 0xFF
            chars[index * 2] = hex[v ushr 4]
            chars[index * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    private class LimitedInputStream(
        private val input: InputStream,
        private val limit: Int,
    ) : InputStream() {
        private var count = 0

        override fun read(): Int {
            val result = input.read()
            if (result >= 0) {
                if (++count > limit) throw IOException("Resource exceeds size limit")
            }
            return result
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val remaining = limit - count
            if (remaining <= 0) {
                if (input.read() >= 0) throw IOException("Resource exceeds size limit")
                return -1
            }
            val toRead = minOf(len, remaining + 1)
            val read = input.read(b, off, toRead)
            if (read > 0) {
                count += read
                if (count > limit) throw IOException("Resource exceeds size limit")
            }
            return read
        }

        override fun close() {
            input.close()
        }
    }
}
