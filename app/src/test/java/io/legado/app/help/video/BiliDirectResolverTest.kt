package io.legado.app.help.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class BiliDirectResolverTest {
    private fun pseudo(payload: String): String =
        "data:bilibili;base64," + Base64.getEncoder().encodeToString(payload.toByteArray())

    @Test
    fun parsesEpisodeIdentifiersWithSourceSuffix() {
        assertEquals(
            BiliDirectResolver.BiliPseudo("123", "456"),
            BiliDirectResolver.parsePseudoUrl(pseudo("123&456") + ",{\"type\":\"c\"}"),
        )
    }

    @Test
    fun keepsLegacyAidAndTreatsEmptyCidAsMissing() {
        assertEquals(
            BiliDirectResolver.BiliPseudo("123", null),
            BiliDirectResolver.parsePseudoUrl(pseudo("123")),
        )
        assertEquals(
            BiliDirectResolver.BiliPseudo("123", null),
            BiliDirectResolver.parsePseudoUrl(pseudo("123&")),
        )
        assertEquals(
            BiliDirectResolver.BiliPseudo("123", null),
            BiliDirectResolver.parsePseudoUrl(pseudo("123&not-a-cid")),
        )
    }

    @Test
    fun acceptsCaseInsensitiveMarker() {
        assertEquals(
            BiliDirectResolver.BiliPseudo("123", "456"),
            BiliDirectResolver.parsePseudoUrl(pseudo("123&456").replace("base64", "BASE64")),
        )
    }

    @Test
    fun rejectsNonVideoEntriesAndMalformedBase64() {
        assertNull(BiliDirectResolver.parsePseudoUrl(pseudo("section title")))
        assertNull(BiliDirectResolver.parsePseudoUrl("data:bilibili;base64,%%%"))
        assertNull(BiliDirectResolver.parsePseudoUrl("https://example.com/base64,MTIz"))
        assertNull(BiliDirectResolver.parsePseudoUrl("data:bilibili-extra;base64,MTIz"))
    }

    @Test
    fun extractsAidFromPseudoAvAndAidParam() {
        assertEquals("123", BiliDirectResolver.extractAid(pseudo("123&456")))
        assertEquals("987", BiliDirectResolver.extractAid("https://www.bilibili.com/video/av987"))
        assertEquals("654", BiliDirectResolver.extractAid("https://api.bilibili.com/x?aid=654"))
        assertNull(BiliDirectResolver.extractAid("https://www.bilibili.com/video/BV1GJ411x7h7"))
    }

    @Test
    fun doesNotExtractAidFromLargerWords() {
        assertNull(BiliDirectResolver.extractAid("https://example.com/nav123"))
        assertNull(BiliDirectResolver.extractAid("https://example.com/av123abc"))
    }

    @Test
    fun extractsBvidFromPageUrl() {
        assertEquals(
            "BV1GJ411x7h7",
            BiliDirectResolver.extractBvid("https://www.bilibili.com/video/BV1GJ411x7h7?p=1"),
        )
        assertNull(BiliDirectResolver.extractBvid("https://www.bilibili.com/video/av123"))
    }
}
