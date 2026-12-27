package com.lagradost.cloudstream3

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.lagradost.cloudstream3.network.CloudflareKiller
import com.lagradost.cloudstream3.plugins.RepositoryManager
import com.lagradost.cloudstream3.ui.player.DynamicRangeCompressor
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
}
