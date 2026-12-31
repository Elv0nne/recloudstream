package com.lagradost.cloudstream3.utils

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.InternalAPI
import com.lagradost.cloudstream3.utils.AppUtils.parseJson
import com.lagradost.cloudstream3.utils.AppUtils.toJsonLiteral
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
data class CachedSerializableSample(
    @SerialName("id") val id: Int,
    @SerialName("name") val name: String,
)

data class CachedJacksonOnlySample(
    @JsonProperty("id") val id: Int,
    @JsonProperty("label") val label: String,
)

@OptIn(InternalAPI::class)
class AppUtilsCacheTest {

    @Test
    fun repeatedSerializableRoundTripsHitCacheAndPreserveValues() {
        val first = CachedSerializableSample(id = 42, name = "Anime47")
        val second = CachedSerializableSample(id = 99, name = "AnimeVietsub")

        val json1 = first.toJsonLiteral()
        val json2 = second.toJsonLiteral()

        assertEquals(first, parseJson(json1, CachedSerializableSample::class))
        assertEquals(second, parseJson(json2, CachedSerializableSample::class))
        assertEquals(first, parseJson(json1, CachedSerializableSample::class))
    }

    @Test
    fun repeatedJacksonFallbackRoundTripsCacheMissWithoutError() {
        val sample1 = CachedJacksonOnlySample(id = 7, label = "legacy-a")
        val sample2 = CachedJacksonOnlySample(id = 8, label = "legacy-b")

        val json1 = sample1.toJsonLiteral()
        val json2 = sample2.toJsonLiteral()

        assertEquals(sample1, parseJson(json1, CachedJacksonOnlySample::class))
        assertEquals(sample2, parseJson(json2, CachedJacksonOnlySample::class))
    }

    @Test
    fun malformedJsonThrowsOnCachedSerializer() {
        val valid = CachedSerializableSample(id = 1, name = "ok")
        assertEquals(valid, parseJson(valid.toJsonLiteral(), CachedSerializableSample::class))
        assertFails {
            parseJson("{invalid json", CachedSerializableSample::class)
        }
    }

    @Test
    fun childPluginClassLoaderIsNeverPinnedInSerializerCache() {
        val hostLoader = AppUtils::class.java.classLoader
        val simulatedPluginLoader = object : ClassLoader(hostLoader) {}
        assertTrue(AppUtils.isHostOrAncestorClassLoader(null))
        assertTrue(AppUtils.isHostOrAncestorClassLoader(hostLoader))
        assertTrue(AppUtils.isHostOrAncestorClassLoader(hostLoader?.parent))
        assertFalse(AppUtils.isHostOrAncestorClassLoader(simulatedPluginLoader))
    }
}
