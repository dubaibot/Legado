package io.legado.app.help.video

import io.legado.app.constant.AppLog
import io.legado.app.help.http.getProxyClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/**
 * 解析 `data:bilibili;base64,<base64(aid&cid)>,{"type":"c"}` 伪协议，返回 BiliPseudo。
 *
 * 兼容：①尾部 JSON 尾缀（用 "," 截断，不是 "?"）；②解码内容是 aid&cid（不再要求纯数字）；
 *      ③老格式纯 aid（cid 为 null）；④非视频项（如 base64("🎥标题")）解码后 aid 非数字 → 返回 null。
 * 任何一步失败返回 null，由调用方回落嗅探链路。
 */
object BiliDirectResolver {

    data class BiliPseudo(val aid: String, val cid: String?)

    private const val VIEW_URL = "https://api.bilibili.com/x/web-interface/view"
    private const val PLAYURL_URL = "https://api.bilibili.com/x/player/playurl"
    private const val DEFAULT_REFERER = "https://www.bilibili.com/"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10) Legado/3.26"

    /**
     * 解析 `data:bilibili;base64,<base64(aid&cid)>,{"type":"c"}` 伪协议，返回 BiliPseudo；非该协议返回 null。
     */
    fun parsePseudoUrl(url: String): BiliPseudo? {
        if (!url.contains("data:bilibili", ignoreCase = true)) return null
        val b64 = url.substringAfter("base64,", "")
            .substringBefore(",")          // 关键①：切掉 ,{"type":"c"} 尾缀
            .substringBefore("?")
            .trim().trim(';', '"', '\'')
        if (b64.isBlank()) return null
        val decoded = runCatching {
            String(android.util.Base64.decode(b64, android.util.Base64.DEFAULT))
        }.getOrNull()?.trim() ?: return null
        val parts = decoded.split("&")
        val aid = parts[0].takeIf { it.isNotBlank() && it.all(Char::isDigit) }
            ?: return null                   // 非视频项在此被正确排除
        val cid = parts.getOrNull(1)?.takeIf { it.all(Char::isDigit) }
        return BiliPseudo(aid, cid)
    }

    /**
     * aid → 可直播的媒体地址：优先用调用方传入的 cid（通常来自 pageUrl），
     * 没有才回退 view 接口取 cid，再 playurl 取 durl[0].url（mp4/flv 直链）。
     * 失败返回 null。
     */
    suspend fun resolve(
        aid: String,
        cid: String? = null,
        referer: String = DEFAULT_REFERER
    ): String? {
        val realCid = cid?.takeIf { it.isNotBlank() }
            ?: runCatching { fetchCid(aid, referer) }.getOrNull()
            ?: return null
        AppLog.put("BiliDirect: resolve aid=$aid cid=$realCid")
        return runCatching { fetchPlayUrl(aid, realCid, referer) }.getOrNull()
            ?.also {
                probeHead(it, referer)
                AppLog.put("BiliDirect: 命中直链 len=${it.length} 域名=${it.split('/').getOrNull(2)}")
            }
    }

    /** HEAD 探测直链可达性：403=CDN 拒绝（Referer/UA 不对或签名风控），206/200=头没问题（排查 mime/播放器配置）。 */
    private suspend fun probeHead(url: String, referer: String) {
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("Referer", referer)
                    .header("User-Agent", USER_AGENT)
                    .head()
                    .build()
                getProxyClient().newCall(request).execute().use { resp ->
                    AppLog.put("BiliDirect: HEAD ${url.split('/').getOrNull(2)} -> ${resp.code}")
                }
            }.onFailure {
                AppLog.put("BiliDirect: HEAD 失败 ${url.take(60)}: ${it.message}")
            }
        }
    }

    /** view 接口取 cid：优先单 P 的 cid，其次 pages[0].cid。 */
    private suspend fun fetchCid(aid: String, referer: String): String? {
        AppLog.put("BiliDirect: fetchCid aid=$aid")
        val json = getJson("$VIEW_URL?aid=$aid", referer) ?: return null
        val data = json.optJSONObject("data") ?: return null
        data.optString("cid").takeIf { it.isNotBlank() }?.let { return it }
        return data.optJSONArray("pages")?.optJSONObject(0)?.optString("cid")
            ?.takeIf { it.isNotBlank() }
    }

    /** playurl 接口取直链：优先 durl[0].url，其次 dash 视频流 baseUrl。 */
    private suspend fun fetchPlayUrl(aid: String, cid: String, referer: String): String? {
        AppLog.put("BiliDirect: fetchPlayUrl aid=$aid cid=$cid")
        val json = getJson(
            "$PLAYURL_URL?avid=$aid&cid=$cid&qn=64&fnval=0&fnver=0&fourk=0",
            referer
        ) ?: return null
        if (json.optInt("code", -1) != 0) {
            AppLog.put("BiliDirect: playurl 业务码=${json.optInt("code", -1)} ${json.optString("message")}")
            return null
        }
        val data = json.optJSONObject("data") ?: return null
        data.optJSONArray("durl")?.optJSONObject(0)?.optString("url")
            ?.takeIf { it.isNotBlank() }?.let { return it }
        return data.optJSONArray("dash")?.optJSONObject(0)?.optString("baseUrl")
            ?.takeIf { it.isNotBlank() }
    }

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
