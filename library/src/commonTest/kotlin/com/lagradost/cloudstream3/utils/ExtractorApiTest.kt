package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.metaproviders.CrossTmdbProvider
import com.lagradost.cloudstream3.utils.AppUtils.toJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ExtractorApiTest {

    @Test
    fun getSafeUrlRethrowsCancellationException() = runTest {
        val extractor = object : ExtractorApi() {
            override val name = "CancelExtractor"
            override val mainUrl = "https://cancel.example"
            override val requiresReferer = false

            override suspend fun getUrl(
                url: String,
                referer: String?,
                subtitleCallback: (SubtitleFile) -> Unit,
                callback: (ExtractorLink) -> Unit
            ) {
                throw CancellationException("cancelled")
            }
        }

        assertFailsWith<CancellationException> {
            extractor.getSafeUrl("https://cancel.example/v/1", null, {}, {})
        }
    }

    @Test
    fun getSafeUrlSwallowsNonCancellationException() = runTest {
        val extractor = object : ExtractorApi() {
            override val name = "ErrorExtractor"
            override val mainUrl = "https://error.example"
            override val requiresReferer = false

            override suspend fun getUrl(
                url: String,
                referer: String?,
                subtitleCallback: (SubtitleFile) -> Unit,
                callback: (ExtractorLink) -> Unit
            ) {
                throw IllegalStateException("boom")
            }
        }

        extractor.getSafeUrl("https://error.example/v/1", null, {}, {})
    }

    @Test
    fun crossTmdbLoadLinksRethrowsCancellationException() = runTest {
        val testApiName = "__CrossTmdbCancelTestApi__"
        val testApi = object : MainAPI() {
            override var name = testApiName
            override var mainUrl = "https://cancel-tmdb.example"

            override suspend fun loadLinks(
                data: String,
                isCasting: Boolean,
                subtitleCallback: (SubtitleFile) -> Unit,
                callback: (ExtractorLink) -> Unit
            ): Boolean {
                throw CancellationException("cancelled")
            }
        }

        APIHolder.addPluginMapping(testApi)
        try {
            val payload = CrossTmdbProvider.CrossMetaData(
                isSuccess = true,
                movies = listOf(testApiName to "movie-data"),
            ).toJson()

            assertFailsWith<CancellationException> {
                CrossTmdbProvider().loadLinks(payload, false, {}, {})
            }
        } finally {
            APIHolder.removePluginMapping(testApi)
        }
    }
}
