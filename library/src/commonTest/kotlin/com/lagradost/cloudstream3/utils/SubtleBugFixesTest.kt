package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.extractors.helper.JwPlayerHelper
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SubtleBugFixesTest {

    @Test
    fun parseHlsIvDecodesHexTo16Bytes() {
        val iv = M3u8Helper2.parseHlsIv("0x00000000000000000000000000000001")
        assertEquals(16, iv.size)
        assertContentEquals(ByteArray(15) + byteArrayOf(1), iv)

        val shortIv = M3u8Helper2.parseHlsIv("0x1A2b")
        assertEquals(16, shortIv.size)
        assertContentEquals(ByteArray(14) + byteArrayOf(0x1A, 0x2B), shortIv)

        assertEquals(0, M3u8Helper2.parseHlsIv("").size)
    }

    @Test
    fun hlsPlaylistParserHandlesWidevineSessionKeyDataUri() {
        val playlist = """
            #EXTM3U
            #EXT-X-VERSION:4
            #EXT-X-SESSION-KEY:METHOD=SAMPLE-AES,URI="data:text/plain;base64,AAAANHBzc2g=",KEYFORMAT="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"
            #EXT-X-STREAM-INF:BANDWIDTH=1280000,RESOLUTION=1280x720
            https://example.com/720p.m3u8
        """.trimIndent()

        val parsed = HlsPlaylistParser.parse("https://example.com/master.m3u8", playlist)
        assertNotNull(parsed)
        assertEquals(1, parsed.variants.size)
        assertEquals(1, parsed.sessionKeyDrmInitData.size)
    }

    @Test
    fun jsUnpackerHandlesUnderscoresLongWordsAndSmallRadix() {
        // Radix 10 with non-numeric JS identifiers and underscores in payload
        val packedRadix10 =
            "eval(function(p,a,c,k,e,d){return p}('var file_id=\"0\";var playlist_long=\"1\";',10,2,'hello|world'.split('|'),0,{}))"
        val unpacked10 = JsUnpacker(packedRadix10).unpack()
        assertEquals("var file_id=\"hello\";var playlist_long=\"world\";", unpacked10)

        // Radix 36 with underscore and >=7-char identifiers in payload
        val packedRadix36 =
            "eval(function(p,a,c,k,e,d){return p}('const my_source=0;const playlist=\"1\";',36,2,'foo|bar'.split('|'),0,{}))"
        val unpacked36 = JsUnpacker(packedRadix36).unpack()
        assertEquals("const my_source=foo;const playlist=\"bar\";", unpacked36)
    }

    @Test
    fun subtitleHelperIsWellFormedTagIETFMatchesStandardTags() {
        assertTrue(SubtitleHelper.isWellFormedTagIETF("en"))
        assertTrue(SubtitleHelper.isWellFormedTagIETF("en-US"))
        assertTrue(SubtitleHelper.isWellFormedTagIETF("pt-BR"))
        assertTrue(SubtitleHelper.isWellFormedTagIETF("zh-Hant-TW"))
        assertTrue(SubtitleHelper.isWellFormedTagIETF("vi"))
        assertFalse(SubtitleHelper.isWellFormedTagIETF("not_a_tag_123456789"))
    }

    @Test
    fun jwPlayerHelperDoesNotCorruptUrlsContainingKeyNames() = runTest {
        val script = """
            jwplayer("vplayer").setup({
                sources: [{
                    file: "https://filemoon.to/video/12345.mp4?type=hd&label=main",
                    label: "1080p",
                    type: "mp4"
                }]
            });
        """.trimIndent()

        val links = mutableListOf<ExtractorLink>()
        val found = JwPlayerHelper.extractStreamLinks(
            script = script,
            sourceName = "FileMoon",
            mainUrl = "https://filemoon.to",
            callback = { links.add(it) },
            subtitleCallback = {},
        )

        assertTrue(found)
        assertEquals(1, links.size)
        assertEquals("https://filemoon.to/video/12345.mp4?type=hd&label=main", links[0].url)
    }

    @Test
    fun jwPlayerHelperFallbackReturnsTrueWhenM3u8Extracted() = runTest {
        val script = """
            var links = { "hls2": "https://cdn.example.com/hls/master.m3u8" };
            jwplayer("vplayer").setup({ sources: [{ file: links.hls2 }] });
        """.trimIndent()

        val links = mutableListOf<ExtractorLink>()
        val found = JwPlayerHelper.extractStreamLinks(
            script = script,
            sourceName = "Test",
            mainUrl = "https://example.com",
            callback = { links.add(it) },
            subtitleCallback = {},
        )

        assertTrue(found)
        assertEquals(1, links.size)
        assertEquals("https://cdn.example.com/hls/master.m3u8", links[0].url)
    }

    @Test
    fun apiHolderAddAndRemoveKeepMapSynchronized() {
        val apiA = object : MainAPI() { override var name = "__SubtleTestApiA__" }
        val apiB = object : MainAPI() { override var name = "__SubtleTestApiB__" }

        APIHolder.addPluginMapping(apiA)
        APIHolder.addPluginMapping(apiB)
        try {
            assertEquals(apiA, APIHolder.getApiFromNameNull(apiA.name))
            assertEquals(apiB, APIHolder.getApiFromNameNull(apiB.name))
            APIHolder.removePluginMapping(apiA)
            assertEquals(apiB, APIHolder.getApiFromNameNull(apiB.name))
        } finally {
            APIHolder.removePluginMapping(apiA)
            APIHolder.removePluginMapping(apiB)
        }
    }
}
