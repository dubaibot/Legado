package io.legado.app.help.video

import io.legado.app.constant.AppLog
import io.legado.app.help.http.getProxyClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64

/**
 * B 站播放解析：把伪协议/av/bv 标识解析成「音画合一的媒体直链」。
 *
 * 解析策略（对照 MyDouyin 的 B 站客户端，但去掉不合规的风控签名）：
 * - 主链路走旧版 `x/player/playurl`（`fnval=1` 拿 720P 音画合一 durl），
 *   该接口在本项目设备/网络环境下可稳定返回，无需 buvid 等风控参数；
 * - cid 缺失时用 `x/player/pagelist` 取（比 `x/web-interface/view` 更稳，不会 412）；
 * - WBI 签名接口作为可选降级：当主链路失败或需要 DASH 时再尝试，
 *   失败也不影响整体解析，绝不移植 `a_bogus` 之类平台风控签名。
 *
 * 伪协议：`data:bilibili;base64,<base64(aid&cid)>,{"type":"c"}`，兼容旧版纯 aid。
 */
object BiliDirectResolver {

    data class BiliPseudo(val aid: String, val cid: String?)

    data class MediaResult(
        val url: String,
        val headers: Map<String, String>,
        val danmaku: String,
    )

    private const val NAV_URL = "https://api.bilibili.com/x/web-interface/nav"
    private const val PAGELIST_URL = "https://api.bilibili.com/x/player/pagelist"
    private const val LEGACY_PLAYURL_URL = "https://api.bilibili.com/x/player/playurl"
    private const val WBI_PLAYURL_PATH = "/x/player/wbi/playurl"
    private const val DEFAULT_REFERER = "https://www.bilibili.com/"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10) Legado/3.26"
    private const val WBI_TTL_MS = 12 * 60 * 60 * 1000L

    private var cachedMixinKey: String? = null
    private var mixinKeyAt = 0L

    private val WBI_MIXIN_TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
        27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
    )

    private val BV_REGEX = Regex("""BV[0-9A-Za-z]{10}""")
    private val AV_REGEX = Regex("""(?:^|[^A-Za-z])(?:av|aid=)(\d{1,12})(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
    private val CID_REGEX = Regex("""cid=(\d+)""", RegexOption.IGNORE_CASE)

    /**
     * 解析 `data:bilibili;base64,<base64(aid&cid)>,{"type":"c"}` 伪协议，返回 BiliPseudo；非该协议返回 null。
     */
    fun parsePseudoUrl(url: String): BiliPseudo? {
        val marker = "data:bilibili;base64,"
        val markerIndex = url.indexOf(marker, ignoreCase = true)
        if (markerIndex < 0) return null
        val b64 = url.substring(markerIndex + marker.length)
            .substringBefore(",")          // 关键①：切掉 ,{"type":"c"} 尾缀
            .substringBefore("?")
            .trim().trim(';', '"', '\'')
        if (b64.isBlank()) return null
        val decoded = runCatching {
            String(Base64.getDecoder().decode(b64.filterNot(Char::isWhitespace)), Charsets.UTF_8)
        }.getOrNull()?.trim() ?: return null
        val parts = decoded.split("&")
        val aid = parts[0].takeIf { it.isNotBlank() && it.all { c -> c in '0'..'9' } }
            ?: return null                   // 非视频项在此被正确排除
        val cid = parts.getOrNull(1)?.takeIf {
            it.isNotBlank() && it.all { c -> c in '0'..'9' }
        }
        return BiliPseudo(aid, cid)
    }

    /** 从任意文本（伪协议/页面 URL/BV 号）中提取 aid；提取不到返回 null。 */
    fun extractAid(source: String): String? {
        parsePseudoUrl(source)?.aid?.let { return it }
        AV_REGEX.find(source)?.groupValues?.getOrNull(1)?.let { return it }
        // BV 号无法在旧接口下直接映射 aid，交给 resolveByBvid。
        return null
    }

    /** 从任意文本中提取 BV 号；无则返回 null。 */
    fun extractBvid(source: String): String? =
        BV_REGEX.find(source)?.value

    private fun extractCidFromText(source: String): String? =
        CID_REGEX.find(source)?.groupValues?.getOrNull(1)

    /**
     * 通用入口：按内容形态决定用 aid 还是 bvid 解析。
     * 返回音画合一媒体直链 + 拉流头 + 弹幕原文，失败返回 null。
     */
    suspend fun resolveMedia(
        source: String,
        cidHint: String? = null,
        referer: String = DEFAULT_REFERER,
    ): MediaResult? {
        val cidFromText = cidHint?.takeIf { it.isNotBlank() } ?: extractCidFromText(source)
        val pseudo = parsePseudoUrl(source)
        val aid = pseudo?.aid ?: extractAid(source)
        val bvid = extractBvid(source)
        val cid = pseudo?.cid?.takeIf { it.isNotBlank() } ?: cidFromText
        val realCid = cid ?: runCatching {
            when {
                aid != null -> fetchCidByAid(aid, referer)
                bvid != null -> fetchCidByBvid(bvid, referer)
                else -> null
            }
        }.getOrNull() ?: return null
        val url = when {
            aid != null -> resolve(aid, realCid, referer)
            bvid != null -> resolveByBvid(bvid, realCid, referer)
            else -> null
        } ?: return null
        return MediaResult(
            url = url,
            headers = streamHeaders(referer),
            danmaku = runCatching { fetchDanmaku(realCid).orEmpty() }.getOrDefault(""),
        )
    }

    /**
     * aid → 音画合一媒体直链：优先用 cid，没有就用 pagelist 取，
     * 再用旧版 playurl 取 720P mp4；失败降级 WBI。返回 null 表示不可解析。
     */
    suspend fun resolve(
        aid: String,
        cid: String? = null,
        referer: String = DEFAULT_REFERER,
    ): String? {
        if (aid.isBlank()) return null
        val realCid = cid?.takeIf { it.isNotBlank() }
            ?: runCatching { fetchCidByAid(aid, referer) }.getOrNull()
            ?: return null
        AppLog.put("BiliDirect: resolve aid=$aid cid=$realCid")
        return resolveByAidAndCid(aid, realCid, referer)
            ?.also {
                AppLog.put("BiliDirect: 命中直链 len=${it.length} 域名=${it.split('/').getOrNull(2)}")
            }
    }

    /** bvid → 音画合一媒体直链；bvid 走 pagelist 取 cid。 */
    suspend fun resolveByBvid(
        bvid: String,
        cid: String? = null,
        referer: String = DEFAULT_REFERER,
    ): String? {
        if (bvid.isBlank()) return null
        val realCid = cid?.takeIf { it.isNotBlank() }
            ?: runCatching { fetchCidByBvid(bvid, referer) }.getOrNull()
            ?: return null
        AppLog.put("BiliDirect: resolveByBvid bvid=$bvid cid=$realCid")
        val query = "bvid=$bvid&cid=$realCid"
        return fetchLegacyPlayUrl(query, referer)
            ?: runCatching { fetchWbiPlayUrl(bvid = bvid, cid = realCid, referer = referer) }.getOrNull()
    }

    private suspend fun resolveByAidAndCid(aid: String, cid: String, referer: String): String? {
        val legacy = fetchLegacyPlayUrl("avid=$aid&cid=$cid", referer)
        if (legacy != null) return legacy
        // 主链路失败再试 WBI（部分视频旧接口不返回 durl）。
        return runCatching { fetchWbiPlayUrl(aid = aid, cid = cid, referer = referer) }.getOrNull()
    }

    /** 旧版 playurl：fnval=1 优先拿 720P 音画合一 mp4。返回 durl[0].url。 */
    private suspend fun fetchLegacyPlayUrl(idQuery: String, referer: String): String? {
        AppLog.put("BiliDirect: fetchLegacyPlayUrl $idQuery")
        val url = "$LEGACY_PLAYURL_URL?$idQuery&qn=64&fnval=1&fnver=0&fourk=1"
        val json = getJson(url, referer) ?: return null
        val code = json.optInt("code", -1)
        if (code != 0) {
            AppLog.put("BiliDirect: legacy playurl 业务码=$code ${json.optString("message")}")
            return null
        }
        return json.optJSONObject("data")
            ?.optJSONArray("durl")?.optJSONObject(0)?.optString("url")
            ?.takeIf { it.isNotBlank() }
    }

    /** pagelist 取第一 P 的 cid（aid 形态）。 */
    private suspend fun fetchCidByAid(aid: String, referer: String): String? {
        if (aid.isBlank()) return null
        return fetchPagelistCid("aid=$aid", referer)
    }

    /** pagelist 取第一 P 的 cid（bvid 形态）。 */
    private suspend fun fetchCidByBvid(bvid: String, referer: String): String? {
        if (bvid.isBlank()) return null
        return fetchPagelistCid("bvid=$bvid", referer)
    }

    private suspend fun fetchPagelistCid(idQuery: String, referer: String): String? {
        val json = getJson("$PAGELIST_URL?$idQuery", referer) ?: return null
        if (json.optInt("code", -1) != 0) {
            AppLog.put("BiliDirect: pagelist 业务码=${json.optInt("code", -1)} $idQuery")
            return null
        }
        return json.optJSONArray("data")?.optJSONObject(0)?.optString("cid")
            ?.takeIf { it.isNotBlank() }
    }

    /** WBI 签名 playurl：fnval=1 取音画合一；失败再 fnval=4048 只取 durl（不返回分离 DASH）。 */
    private suspend fun fetchWbiPlayUrl(
        aid: String? = null,
        bvid: String? = null,
        cid: String,
        referer: String,
    ): String? {
        AppLog.put("BiliDirect: fetchWbiPlayUrl aid=$aid bvid=$bvid cid=$cid")
        val common = mutableMapOf(
            "cid" to cid,
            "qn" to "64",
            "fnver" to "0",
            "fourk" to "1",
        )
        aid?.takeIf { it.isNotBlank() }?.let { common["avid"] = it }
        bvid?.takeIf { it.isNotBlank() }?.let { common["bvid"] = it }
        val merged = signedGet(WBI_PLAYURL_PATH, common + ("fnval" to "1"), referer)
        merged?.optJSONObject("data")?.optJSONArray("durl")
            ?.optJSONObject(0)?.optString("url")
            ?.takeIf { it.isNotBlank() }?.let { return it }

        val json = signedGet(WBI_PLAYURL_PATH, common + ("fnval" to "4048"), referer) ?: return null
        return json.optJSONObject("data")?.optJSONArray("durl")
            ?.optJSONObject(0)?.optString("url")
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractWbiKey(url: String): String =
        url.substringBefore('?').substringAfterLast('/').substringBefore('.')

    private fun wbiMixinKey(imgKey: String, subKey: String): String {
        val original = imgKey + subKey
        return buildString(32) {
            for (index in WBI_MIXIN_TAB) {
                if (index < original.length) append(original[index])
            }
        }.take(32)
    }

    private fun filterWbiValue(value: String): String =
        value.filterNot { it in "!'()*" }

    private fun wbiEscape(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())
            .replace("+", "%20")
            .replace("!", "%21")
            .replace("'", "%27")
            .replace("(", "%28")
            .replace(")", "%29")
            .replace("*", "%2A")

    private fun wbiEncodeQuery(params: Map<String, String>): String =
        params.toSortedMap().entries.joinToString("&") { (key, value) ->
            "${wbiEscape(key)}=${wbiEscape(filterWbiValue(value))}"
        }

    private suspend fun ensureWbiMixinKey(forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        cachedMixinKey?.takeIf {
            !forceRefresh && now - mixinKeyAt < WBI_TTL_MS
        }?.let { return it }

        // 游客访问 nav 可能返回 code=-101，但 data.wbi_img 仍可用于签名。
        val nav = getJson(NAV_URL, DEFAULT_REFERER) ?: return cachedMixinKey
        val wbiImg = nav.optJSONObject("data")?.optJSONObject("wbi_img")
            ?: return cachedMixinKey
        val imgKey = extractWbiKey(wbiImg.optString("img_url"))
        val subKey = extractWbiKey(wbiImg.optString("sub_url"))
        val mixinKey = wbiMixinKey(imgKey, subKey)
        if (mixinKey.length != 32) return cachedMixinKey
        cachedMixinKey = mixinKey
        mixinKeyAt = now
        return mixinKey
    }

    private fun signWbi(params: Map<String, String>, mixinKey: String): Map<String, String> {
        val signed = params.toMutableMap()
        signed["wts"] = (System.currentTimeMillis() / 1000).toString()
        val query = wbiEncodeQuery(signed)
        val digest = MessageDigest.getInstance("MD5")
            .digest((query + mixinKey).toByteArray(Charsets.UTF_8))
        signed["w_rid"] = digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        return signed
    }

    private suspend fun signedGet(
        path: String,
        params: Map<String, String>,
        referer: String,
    ): JSONObject? {
        repeat(3) { attempt ->
            val mixinKey = ensureWbiMixinKey(forceRefresh = attempt > 0) ?: return null
            val signed = signWbi(params, mixinKey)
            val query = signed.toSortedMap().entries.joinToString("&") { (key, value) ->
                "${wbiEscape(key)}=${wbiEscape(filterWbiValue(value))}"
            }
            val json = getJson("https://api.bilibili.com$path?$query", referer)
                ?: return null
            val code = json.optInt("code", -1)
            AppLog.put("BiliDirect: signedGet $path code=$code")
            if (code == 0) return json
            if (code != -412 && code != 412) return json
            cachedMixinKey = null
            mixinKeyAt = 0L
        }
        return null
    }

    private fun streamHeaders(referer: String): Map<String, String> = mapOf(
        "Referer" to (referer.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: DEFAULT_REFERER),
        "User-Agent" to USER_AGENT,
    )

    /**
     * 拉取 B站弹幕：请求 `https://comment.bilibili.com/{cid}.xml`，
     * 带 Referer + 浏览器 UA，复用 `getProxyClient()` 与标准 OkHttpClient 双客户端兜底，
     * 校验响应含 `<i`，失败返回 null。
     */
    suspend fun fetchDanmaku(cid: String?): String? {
        val realCid = cid?.takeIf { it.isNotBlank() } ?: return null
        AppLog.put("BiliDirect: 弹幕请求 cid=$realCid")
        return withContext(Dispatchers.IO) {
            val url = "https://comment.bilibili.com/$realCid.xml"
            val request = Request.Builder()
                .url(url)
                .header("Referer", DEFAULT_REFERER)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val clients = listOf(getProxyClient(), okhttp3.OkHttpClient())
            for (client in clients) {
                val result = runCatching {
                    client.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            AppLog.put("BiliDirect: 弹幕 HTTP ${resp.code} cid=$realCid")
                            null
                        } else {
                            resp.body?.string()?.takeIf { it.contains("<i") }?.also {
                                AppLog.put("BiliDirect: 弹幕命中 cid=$realCid len=${it.length}")
                            }
                        }
                    }
                }.onFailure {
                    AppLog.put("BiliDirect: 弹幕 GET 失败 cid=$realCid: ${it.message}")
                }.getOrNull()
                if (result != null) return@withContext result
            }
            null
        }
    }

    /** GET 请求并解析 JSON；先走带代理的客户端，失败再用标准 OkHttpClient 直连兜底。 */
    private suspend fun getJson(url: String, referer: String): JSONObject? {
        return withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Referer", referer)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val clients = listOf(getProxyClient(), okhttp3.OkHttpClient())
            for (client in clients) {
                val result = runCatching {
                    client.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            AppLog.put("BiliDirect: HTTP ${resp.code} ${url.take(60)}")
                            null
                        } else {
                            resp.body?.string()?.let { txt ->
                                runCatching { JSONObject(txt) }.onFailure {
                                    AppLog.put("BiliDirect: JSON 解析失败, 前80字=${txt.take(80)}")
                                }.getOrNull()
                            }
                        }
                    }
                }.onFailure {
                    AppLog.put("BiliDirect: GET 失败 ${url.take(60)}: ${it.message}")
                }.getOrNull()
                if (result != null) return@withContext result
            }
            null
        }
    }
}
