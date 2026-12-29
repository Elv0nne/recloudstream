package com.lagradost.cloudstream3

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.lagradost.cloudstream3.network.CloudflareKiller
import com.lagradost.cloudstream3.plugins.RepositoryManager
import com.lagradost.cloudstream3.syncproviders.providers.AniListApi
import com.lagradost.cloudstream3.syncproviders.providers.KitsuApi
import com.lagradost.cloudstream3.syncproviders.providers.MALApi
import com.lagradost.cloudstream3.ui.player.DynamicRangeCompressor
import com.lagradost.cloudstream3.ui.player.PlayerSubtitleHelper.Companion.toSubtitleMimeType
import com.lagradost.cloudstream3.utils.EmptyEvent
import com.lagradost.cloudstream3.utils.Event
import com.lagradost.cloudstream3.utils.SubtitleUtils
import com.lagradost.cloudstream3.utils.downloader.DownloadUtils.appendAndDontOverride
import com.lagradost.cloudstream4.compose.colorpicker.HsvColor
import com.lagradost.cloudstream4.state.SearchableData
import com.lagradost.cloudstream4.state.SortByName
import com.lagradost.cloudstream4.state.UniqueItem
import com.lagradost.cloudstream4.viewmodels.DerivedRepositoryState
import com.lagradost.cloudstream4.viewmodels.Plugin
import com.lagradost.cloudstream4.viewmodels.PluginInfo
import com.lagradost.cloudstream4.viewmodels.PluginStatus
import com.mihon.common.preference.InMemoryPreferenceStore
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.uuid.Uuid

class SubtleBugFixesAppTest {

    @OptIn(UnstableApi::class)
    @Test
    fun dynamicRangeCompressorDoesNotWrapPositiveShortOverflow() {
        val drc = DynamicRangeCompressor().apply {
            enabled = true
            makeupGain = 12f
        }
        val format = AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_16BIT)
        drc.configure(format)
        assertTrue(drc.isActive())

        val input = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        input.putShort(Short.MAX_VALUE)
        input.putShort(Short.MIN_VALUE)
        input.flip()

        drc.queueInput(input)
        val out = drc.getOutput()
        assertEquals(4, out.remaining())
        val positivePeak = out.getShort()
        val negativePeak = out.getShort()
        assertTrue("Positive peak wrapped negative: $positivePeak", positivePeak > 0)
        assertEquals(Short.MAX_VALUE, positivePeak)
        assertTrue("Negative peak wrapped positive: $negativePeak", negativePeak < 0)

        // Switching to unsupported format must deactivate processor
        val unsupported = AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_24BIT)
        assertEquals(AudioProcessor.AudioFormat.NOT_SET, drc.configure(unsupported))
        assertFalse(drc.isActive())
    }

    @Test
    fun cloudflareParseCookieMapPreservesEqualsInValues() {
        val map = CloudflareKiller.parseCookieMap("cf_clearance=abc=def==; session=123=456")
        assertEquals("abc=def==", map["cf_clearance"])
        assertEquals("123=456", map["session"])
    }

    @Test
    fun parseRepoUrlHandlesCsRepoAndCloudstreamRepoSchemes() = runBlocking {
        assertEquals(
            "https://example.com/repo.json",
            RepositoryManager.parseRepoUrl("https://cs.repo/?example.com/repo.json")
        )
        assertEquals(
            "https://example.com/repo.json",
            RepositoryManager.parseRepoUrl("https://cs.repo/example.com/repo.json")
        )
        assertEquals(
            "https://example.com/repo.json",
            RepositoryManager.parseRepoUrl("cloudstreamrepo://https://example.com/repo.json")
        )
        assertEquals(
            "https://example.com/repo.json",
            RepositoryManager.parseRepoUrl("cloudstreamrepo://example.com/repo.json")
        )
        assertEquals(
            "https://example.com/repo.json",
            RepositoryManager.parseRepoUrl("https://example.com/repo.json")
        )
    }

    @Test
    fun derivedRepositoryStateRemovingDecrementsCountsAndRespectsLanguageCountEquality() {
        val repoId = Uuid.random()
        val pluginEn = Plugin(
            info = PluginInfo(
                version = 1,
                iconUrl = null,
                authors = persistentListOf(),
                status = 1,
                tvTypes = persistentListOf(TvType.Movie, TvType.Anime),
                language = "en",
                name = "Test",
                internalName = "Test",
                description = null,
                repositoryUrl = null,
            ),
            downloadLocation = "/tmp/test.cs3",
            repository = repoId,
            source = null,
            status = PluginStatus.Idle,
            uuid = Uuid.random(),
        )
        val pluginFr = pluginEn.copy(
            info = pluginEn.info.copy(language = "fr"),
            uuid = Uuid.random(),
        )

        val empty = DerivedRepositoryState()
        val addedEn = empty.adding(pluginEn)
        val addedFr = empty.adding(pluginFr)
        assertNotEquals(addedEn, addedFr)
        assertTrue(addedEn.containsType(TvType.Movie))
        assertTrue(addedEn.containsType(TvType.Anime))

        val afterRemove = addedEn.removing(pluginEn)
        assertEquals(empty, afterRemove)
        assertFalse(afterRemove.containsType(TvType.Movie))
        assertFalse(afterRemove.containsType(TvType.Anime))
    }

    private data class TestItem(
        override val uuid: Uuid,
        val label: String,
        val visible: Boolean,
    ) : UniqueItem

    @Test
    fun searchableDataUpdatingHiddenToShownInsertsAtNewSortedPosition() {
        val idA = Uuid.random()
        val idB = Uuid.random()
        val idC = Uuid.random()

        val initial = SearchableData.from<Uuid, TestItem>(
            data = persistentMapOf(),
            sortedBy = SortByName { it.label },
            filteredBy = { it.visible },
        )
            .adding(idA, TestItem(idA, "B_item", true))
            .adding(idB, TestItem(idB, "D_item", true))
            .adding(idC, TestItem(idC, "Z_hidden", false))

        // Update idC from hidden "Z_hidden" to shown "A_shown" — must sort BEFORE "B_item"
        val updated = initial.updating(idC) { copy(label = "A_shown", visible = true) }
        assertEquals(listOf(idC, idA, idB), updated.sorted)
    }

    @Test
    fun inMemoryPreferenceStoreEmitsChangesOnSetAndDelete() = runBlocking {
        val store = InMemoryPreferenceStore()
        val pref = store.getString("key", "default")
        assertEquals("default", pref.changes().first())

        pref.set("updated")
        assertEquals("updated", pref.get())
        assertEquals("updated", pref.changes().first())
        assertEquals("updated", store.getString("key", "default").get())

        pref.delete()
        assertEquals("default", pref.get())
        assertEquals("default", pref.changes().first())
    }

    @Test
    fun eventAllowsObserverSelfUnsubscribeDuringDispatch() {
        val event = Event<Int>()
        val received = mutableListOf<Int>()
        lateinit var oneShot: (Int) -> Unit
        oneShot = { value ->
            received += value
            event -= oneShot
        }
        event += oneShot
        event += { received += it * 10 }

        event(2)
        event(3)
        assertEquals(listOf(2, 20, 30), received)
        assertEquals(1, event.size)

        val emptyEvent = EmptyEvent()
        var count = 0
        lateinit var once: Runnable
        once = Runnable {
            count++
            emptyEvent -= once
        }
        emptyEvent += once
        emptyEvent()
        emptyEvent()
        assertEquals(1, count)
        assertEquals(0, emptyEvent.size)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun toSubtitleMimeTypeIgnoresQueryStringAndFragment() {
        assertEquals(
            MimeTypes.TEXT_VTT,
            "https://cdn.example.com/sub/en.vtt?token=abc&sig=123".toSubtitleMimeType()
        )
        assertEquals(
            MimeTypes.TEXT_SSA,
            "https://cdn.example.com/sub/en.ass?expires=999#track1".toSubtitleMimeType()
        )
        assertEquals(
            MimeTypes.TEXT_SSA,
            "https://cdn.example.com/sub/en.ssa?sig=xyz".toSubtitleMimeType()
        )
        assertEquals(
            MimeTypes.APPLICATION_TTML,
            "https://cdn.example.com/sub/en.ttml?hdnea=1".toSubtitleMimeType()
        )
    }

    @Test
    fun subtitleUtilsDoesNotMatchEpisode10WhenDeletingEpisode1() {
        assertTrue(SubtitleUtils.isMatchingSubtitle("Episode 1 English.srt", "Episode 1.mp4", "Episode 1"))
        assertTrue(SubtitleUtils.isMatchingSubtitle("Episode 1.ssa", "Episode 1.mp4", "Episode 1"))
        assertFalse(SubtitleUtils.isMatchingSubtitle("Episode 10 English.srt", "Episode 1.mp4", "Episode 1"))
        assertFalse(SubtitleUtils.isMatchingSubtitle("Episode 11.vtt", "Episode 1.mp4", "Episode 1"))
        assertFalse(SubtitleUtils.isMatchingSubtitle("Anything.srt", ".mp4", ""))
    }

    @Test
    fun malKitsuAndAniListUrlToIdReturnCapturedIdOnly() {
        val mal = MALApi()
        assertEquals("5114", mal.urlToId("https://myanimelist.net/anime/5114/Fullmetal_Alchemist"))
        assertEquals("5114", mal.urlToId("https://myanimelist.net/anime/5114/"))
        assertNull(mal.urlToId("https://myanimelist.net/manga/123"))

        val kitsu = KitsuApi()
        assertEquals("7442", kitsu.urlToId("https://kitsu.app/anime/7442/"))
        assertEquals("cowboy-bebop", kitsu.urlToId("https://kitsu.app/anime/cowboy-bebop?ref=1"))
        assertNull(kitsu.urlToId("https://kitsu.app/manga/1"))

        val anilist = AniListApi()
        assertEquals("16498", anilist.urlToId("https://anilist.co/anime/16498/Shingeki-no-Kyojin/"))
        assertEquals("21", anilist.urlToId("https://anilist.co/anime/21/"))
        assertNull(anilist.urlToId("https://anilist.co/manga/1"))
    }

    @Test
    fun hsvColorClampsNanAndOutOfRangeValuesSafely() {
        val nanColor = HsvColor(Float.NaN, Float.NaN, Float.NaN)
        assertEquals(0f, nanColor.hue, 0.0001f)
        assertEquals(0f, nanColor.saturation, 0.0001f)
        assertEquals(0f, nanColor.value, 0.0001f)
        nanColor.toColor()

        val overflowColor = HsvColor(500f, 1.5f, -0.5f)
        assertEquals(360f, overflowColor.hue, 0.0001f)
        assertEquals(1f, overflowColor.saturation, 0.0001f)
        assertEquals(0f, overflowColor.value, 0.0001f)
        overflowColor.toColor()
    }

    @Test
    fun appendAndDontOverrideDeduplicatesCaseVariantsInsideRhs() {
        val result = mapOf("Accept" to "a").appendAndDontOverride(
            mapOf("accept" to "b", "Referer" to "r1", "referer" to "r2")
        )
        assertEquals(mapOf("Accept" to "a", "Referer" to "r1"), result)
    }
}
