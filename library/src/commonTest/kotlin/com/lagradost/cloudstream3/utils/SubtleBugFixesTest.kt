package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.extractors.helper.JwPlayerHelper
import com.lagradost.cloudstream3.metaproviders.MyDramaListAPI
import com.lagradost.cloudstream3.metaproviders.SyncRedirector
import com.lagradost.cloudstream3.metaproviders.TmdbProvider
import com.lagradost.cloudstream3.mvvm.Resource
import com.lagradost.cloudstream3.mvvm.launchSafe
import com.lagradost.cloudstream3.mvvm.safeAsync
import com.lagradost.cloudstream3.network.WebViewUrlHelper
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.syncproviders.SyncIdName
import com.lagradost.cloudstream3.utils.Coroutines.ioWorkSafe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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

    @Test
    fun resourceFromResultPreservesNullableSuccess() {
        val res = Resource.fromResult(Result.success<String?>(null))
        assertTrue(res is Resource.Success, "Expected Resource.Success(null), got $res")
        assertNull(res.value)

        val err = Resource.fromResult(Result.failure<String>(IllegalStateException("boom")))
        assertTrue(err is Resource.Failure)
    }

    @Test
    fun syncRedirectorPassesNumericIdNotUrlPath() = runTest {
        var capturedSyncName: SyncIdName? = null
        var capturedId: String? = null
        val api = object : MainAPI() {
            override var name = "__SyncRedirectTest__"
            override val supportedSyncNames = setOf(SyncIdName.MyAnimeList, SyncIdName.Anilist)
            override suspend fun getLoadUrl(name: SyncIdName, id: String): String {
                capturedSyncName = name
                capturedId = id
                return "https://provider.test/watch/$id"
            }
        }

        val malRedirect = SyncRedirector.redirect(
            "https://myanimelist.net/anime/5114/Fullmetal_Alchemist__Brotherhood",
            api
        )
        assertEquals("https://provider.test/watch/5114", malRedirect)
        assertEquals(SyncIdName.MyAnimeList, capturedSyncName)
        assertEquals("5114", capturedId)

        val anilistRedirect = SyncRedirector.redirect(
            "https://anilist.co/anime/21/One-Piece/",
            api
        )
        assertEquals("https://provider.test/watch/21", anilistRedirect)
        assertEquals(SyncIdName.Anilist, capturedSyncName)
        assertEquals("21", capturedId)
    }

    @Test
    fun tmdbProviderExtractsShowIdFromSeasonUrl() = runTest {
        var loadedId: Int? = null
        lateinit var dummy: LoadResponse
        val provider = object : TmdbProvider() {
            override val useMetaLoadResponse = false
            override fun loadFromTmdb(tmdbId: Int): LoadResponse {
                loadedId = tmdbId
                return dummy
            }
        }
        dummy = provider.newMovieLoadResponse("Show", "https://example.com", TvType.TvSeries, "")

        provider.load("https://www.themoviedb.org/tv/71914-the-wheel-of-time/season/1")
        assertEquals(71914, loadedId)

        provider.load("https://www.themoviedb.org/movie/7445-brothers")
        assertEquals(7445, loadedId)
    }

    @Test
    fun myDramaListFixGenresHandlesKotlinxJsonElements() {
        val media = MyDramaListAPI.Media(
            id = 1L,
            slug = "test",
            title = "Test",
            originalTitle = "Test",
            mediaYear = 2024,
            episodes = 12L,
            mediaRating = 8.5,
            images = MyDramaListAPI.Images(),
            releaseDatesFmt = "2024",
            genres = listOf(
                JsonPrimitive("Action"),
                JsonObject(mapOf("id" to JsonPrimitive(2), "name" to JsonPrimitive("Thriller"))),
            ),
            trailer = null,
            watchers = 0L,
            ranked = 0L,
            popularity = 0L,
            runtime = 60L,
            reviewsCount = 0L,
            recsCount = 0L,
            commentsCount = 0L,
            certification = "Unknown",
            status = "Airing",
            enableAds = false,
            sources = emptyList(),
            updatedAt = 0L,
        )

        assertEquals(listOf("Action", "Thriller"), media.fixGenres())
    }

    @Test
    fun jsHunterHandlesValidBase16OverlappingCharsAndTruncatedInput() {
        // Encode "Hi" (72, 105) with offset t=10 -> values 82 (0x52), 115 (0x73) in base 16
        // Cipher alphabet n has length 17 (base 16 + delimiter 'Z'), including digits '0'..'9' reversed!
        val n = "9876543210abcdefZ"
        // 0x52 -> digits 5,2 -> n[5]='4', n[2]='7' => "47Z"
        // 0x73 -> digits 7,3 -> n[7]='2', n[3]='6' => "26Z"
        val packedBase16 = """eval(function(h,u,n,t,e,r){return h}("47Z26Z",0,"$n",10,16,0))"""
        assertTrue(JsHunter(packedBase16).detect())
        assertEquals("Hi", JsHunter(packedBase16).dehunt())

        // Truncated input missing trailing delimiter must not throw StringIndexOutOfBoundsException
        val truncated = """eval(function(h,u,n,t,e,r){return h}("47Z26",0,"$n",10,16,0))"""
        assertEquals("H", JsHunter(truncated).dehunt())

        // Out-of-bounds base e >= n.length must return null instead of crashing
        val invalidBase = """eval(function(h,u,n,t,e,r){return h}("abc",0,"abc",5,5,0))"""
        assertNull(JsHunter(invalidBase).dehunt())
    }

    @Test
    fun jsUnpackerDetectHandlesNullAndWhitespaceSafely() {
        assertFalse(JsUnpacker(null).detect())
        assertNull(JsUnpacker(null).unpack())
        assertFalse(JsUnpacker("").detect())
        assertFalse(JsUnpacker("console.log('plain')").detect())
        assertTrue(
            JsUnpacker("eval(function(p, a, c, k, e, d){return p}('0',10,1,'ok'.split('|'),0,{}))")
                .detect()
        )
    }

    @Test
    fun safeAsyncIoWorkSafeAndLaunchSafeHandleInternalTimeoutsAndPropagateCancellation() = runBlocking {
        val safeAsyncTimeoutResult = safeAsync {
            withTimeout(10L) {
                delay(5_000L)
                "unreachable"
            }
        }
        assertNull(safeAsyncTimeoutResult)

        val ioWorkSafeTimeoutResult = Unit.ioWorkSafe {
            withTimeout(10L) {
                delay(5_000L)
                "unreachable"
            }
        }
        assertNull(ioWorkSafeTimeoutResult)

        var reachedAfterLaunchTimeout = false
        val launchJob = launchSafe {
            withTimeout(10L) {
                delay(5_000L)
            }
            reachedAfterLaunchTimeout = true
        }
        launchJob.join()
        assertFalse(reachedAfterLaunchTimeout)
        assertFalse(launchJob.isCancelled)

        // External withTimeout must still propagate TimeoutCancellationException
        assertFailsWith<TimeoutCancellationException> {
            withTimeout(10L) {
                safeAsync {
                    delay(5_000L)
                }
            }
        }
        assertFailsWith<TimeoutCancellationException> {
            withTimeout(10L) {
                Unit.ioWorkSafe {
                    delay(5_000L)
                }
            }
        }
        var outerTimeoutChildCancelled = false
        assertFailsWith<TimeoutCancellationException> {
            withTimeout(10L) {
                val child = launchSafe {
                    delay(5_000L)
                }
                try {
                    child.join()
                } finally {
                    outerTimeoutChildCancelled = child.isCancelled
                }
            }
        }
        assertTrue(outerTimeoutChildCancelled)

        // Real coroutine cancellation must propagate out of safeAsync and ioWorkSafe
        val startedSafeAsync = CompletableDeferred<Unit>()
        var safeAsyncSwallowedCancel = false
        val cancelSafeAsyncJob = launch {
            safeAsync {
                startedSafeAsync.complete(Unit)
                delay(5_000L)
            }
            safeAsyncSwallowedCancel = true
        }
        startedSafeAsync.await()
        cancelSafeAsyncJob.cancel()
        cancelSafeAsyncJob.join()
        assertFalse(safeAsyncSwallowedCancel)

        val startedIoWork = CompletableDeferred<Unit>()
        var ioWorkSwallowedCancel = false
        val cancelIoWorkJob = launch {
            Unit.ioWorkSafe {
                startedIoWork.complete(Unit)
                delay(5_000L)
            }
            ioWorkSwallowedCancel = true
        }
        startedIoWork.await()
        cancelIoWorkJob.cancel()
        cancelIoWorkJob.join()
        assertFalse(ioWorkSwallowedCancel)
    }

    @Test
    fun webViewUrlHelperHandlesSpecialSchemesMalformedPercentAndQuerySlashes() {
        val blacklist = listOf(".jpg", ".png", ".mp4", "wss://")

        // Non-HTTP special schemes must never throw or be falsely blacklisted
        for (nonHttp in listOf(
            "about:blank",
            "data:text/html,<img src=a.jpg>",
            "blob:https://host.example/550e8400.jpg",
        )) {
            assertFalse(WebViewUrlHelper.isHttpUrl(nonHttp), "Expected non-HTTP for $nonHttp")
            assertFalse(
                WebViewUrlHelper.isBlacklistedUrl(nonHttp, blacklist),
                "Expected non-blacklisted for $nonHttp"
            )
        }

        // WebSocket URLs and favicons must be blacklisted regardless of case or query
        assertTrue(WebViewUrlHelper.isBlacklistedUrl("wss://socket.example/ws", blacklist))
        assertTrue(WebViewUrlHelper.isBlacklistedUrl("WSS://socket.example/ws", blacklist))
        assertTrue(WebViewUrlHelper.isBlacklistedUrl("https://host.example/favicon.ico", blacklist))
        assertTrue(WebViewUrlHelper.isBlacklistedUrl("https://host.example/favicon.ico?v=2", blacklist))

        // Uppercase HTTP scheme, encoded dot, and malformed percent sequences in path
        assertTrue(WebViewUrlHelper.isHttpUrl("HTTPS://host.example/assets/pic.jpg"))
        assertTrue(WebViewUrlHelper.isBlacklistedUrl("HTTPS://host.example/assets/pic.jpg", blacklist))
        assertTrue(WebViewUrlHelper.isBlacklistedUrl("https://host.example/path%2Ejpg", blacklist))
        assertTrue(WebViewUrlHelper.isBlacklistedUrl("https://host.example:8080/a%20b%ZZ.jpg", blacklist))

        // Query/fragment slashes must never leak into path extraction (including malformed fallback path)
        assertEquals("", WebViewUrlHelper.extractUrlPath("https://host.example?next=foo/bar.jpg"))
        assertFalse(WebViewUrlHelper.isBlacklistedUrl("https://host.example?next=foo/bar.jpg", blacklist))
        assertEquals("", WebViewUrlHelper.extractUrlPath("https://host.example:badport?next=foo/bar.jpg"))
        assertFalse(WebViewUrlHelper.isBlacklistedUrl("https://host.example:badport?next=foo/bar.jpg", blacklist))
        assertEquals("", WebViewUrlHelper.extractUrlPath("https://host.example:badport#a/b.jpg"))
        assertFalse(WebViewUrlHelper.isBlacklistedUrl("https://host.example:badport#a/b.jpg", blacklist))
        assertEquals("/video/clip.mp4", WebViewUrlHelper.extractUrlPath("https://host.example:badport/video/clip.mp4?t=1#frag"))
        assertTrue(WebViewUrlHelper.isBlacklistedUrl("https://host.example:badport/video/clip.mp4?t=1#frag", blacklist))
    }
}
