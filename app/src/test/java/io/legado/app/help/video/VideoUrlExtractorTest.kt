package io.legado.app.help.video

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoUrlExtractorTest {
    @Test
    fun recognizesDouyinTosCdnLinksWithoutFileExtensions() {
        assertTrue(
            VideoUrlExtractor.isDirectVideoStreamUrl(
                "https://v11-weba.douyinvod.com/video/tos/cn/tos-cn-ve-15/clip?sign=abc",
            ),
        )
        assertTrue(
            VideoUrlExtractor.isDirectVideoStreamUrl(
                "https://v3.douyinvod.com/tos-cn-v-0000/clip?sign=abc",
            ),
        )
    }

    @Test
    fun rejectsNonCdnUrlsAndUnrelatedCdnPaths() {
        assertFalse(
            VideoUrlExtractor.isDirectVideoStreamUrl(
                "https://example.com/video/tos-cn-ve-15/clip",
            ),
        )
        assertFalse(
            VideoUrlExtractor.isDirectVideoStreamUrl(
                "https://v11-weba.douyinvod.com/watch/tos-cn-ve-15/clip",
            ),
        )
        assertFalse(
            VideoUrlExtractor.isDirectVideoStreamUrl(
                "https://douyinvod.com.example.com/video/tos/cn/tos-cn-ve-15/clip",
            ),
        )
        assertFalse(
            VideoUrlExtractor.isDirectVideoStreamUrl(
                "ftp://v11-weba.douyinvod.com/video/tos/cn/tos-cn-ve-15/clip",
            ),
        )
    }
}
