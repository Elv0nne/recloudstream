package com.lagradost.cloudstream4

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream4.compose.colorpicker.circularSquareHsvColorForPosition
import com.lagradost.cloudstream4.compose.colorpicker.computeRingRadius
import com.lagradost.cloudstream4.compose.colorpicker.isTouchInRing
import com.lagradost.cloudstream4.compose.colorpicker.squareHsvColorForPosition
import com.lagradost.cloudstream4.state.FilterByQuery
import com.lagradost.cloudstream4.state.SearchableData
import com.lagradost.cloudstream4.state.SortByMatching
import com.lagradost.cloudstream4.state.SortByName
import com.lagradost.cloudstream4.viewmodels.DerivedRepositoryState
import com.lagradost.cloudstream4.viewmodels.DigestPair
import com.lagradost.cloudstream4.viewmodels.ExtensionsAction
import com.lagradost.cloudstream4.viewmodels.ExtensionsViewModel2
import com.lagradost.cloudstream4.viewmodels.FilterPlugin
import com.lagradost.cloudstream4.viewmodels.GithubAction
import com.lagradost.cloudstream4.viewmodels.GithubFile
import com.lagradost.cloudstream4.viewmodels.GithubRepository
import com.lagradost.cloudstream4.viewmodels.GithubUpdateDialogState
import com.lagradost.cloudstream4.viewmodels.GithubViewModel
import com.lagradost.cloudstream4.viewmodels.Plugin
import com.lagradost.cloudstream4.viewmodels.PluginDownloadSource
import com.lagradost.cloudstream4.viewmodels.PluginFilterByQuery
import com.lagradost.cloudstream4.viewmodels.PluginInfo
import com.lagradost.cloudstream4.viewmodels.PluginSortBy
import com.lagradost.cloudstream4.viewmodels.PluginStatus
import com.lagradost.cloudstream4.viewmodels.RepositoryInfo
import com.lagradost.cloudstream4.viewmodels.RepositoryManager
import com.lagradost.cloudstream4.viewmodels.RepositoryStatus
import com.lagradost.cloudstream4.viewmodels.AppUpdater
import com.mihon.common.preference.InMemoryPreferenceStore
import com.mihon.common.preference.PreferenceData
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class SharedSubtleBugFixesTest {

    @Test
    fun filterByQueryMatchesCaseInsensitivelyWhenConstructedDirectlyAndIncludesAllFieldsInEquality() {
        val identity: (String) -> String = { it }

        val ignoreCaseFilter = FilterByQuery(query = "ANIME", ignoreCase = true, transform = identity)
        assertTrue(ignoreCaseFilter("anime movie"))
        assertTrue(ignoreCaseFilter("ANIME MOVIE"))

        val caseSensitiveFilter = FilterByQuery(query = "ANIME", ignoreCase = false, transform = identity)
        assertFalse(caseSensitiveFilter("anime"))
        assertTrue(caseSensitiveFilter("ANIME"))

        val onEmptyTrue = FilterByQuery(query = "", onEmpty = true, ignoreCase = true, transform = identity)
        val onEmptyFalse = FilterByQuery(query = "", onEmpty = false, ignoreCase = true, transform = identity)
        assertNotEquals(onEmptyTrue, onEmptyFalse)
        assertTrue(onEmptyTrue("anything"))
        assertFalse(onEmptyFalse("anything"))

        val caseTrue = FilterByQuery(query = "abc", onEmpty = true, ignoreCase = true, transform = identity)
        val caseFalse = FilterByQuery(query = "abc", onEmpty = true, ignoreCase = false, transform = identity)
        assertNotEquals(caseTrue, caseFalse)

        // SearchableData.filteringBy relies on FilterByQuery.equals to decide whether to re-filter
        val data = SearchableData.from(
            data = persistentMapOf("k1" to "hello"),
            sortedBy = SortByName(transform = identity),
            filteredBy = onEmptyTrue,
        )
        assertEquals(1, data.filtered.size)
        val updated = data.filteringBy(onEmptyFalse)
        assertEquals(0, updated.filtered.size)
    }

    @Test
    fun sortByMatchingAndPluginMatchersRespectCaseNormalization() {
        val sorterIgnoreCase = SortByMatching<String>(query = "NARUTO", ignoreCase = true) { it }
        assertEquals(100, sorterIgnoreCase.score("naruto shippuden"))

        val sorterCaseSensitive = SortByMatching<String>(query = "NARUTO", ignoreCase = false) { it }
        assertTrue(
            sorterCaseSensitive.score("NARUTO shippuden") > sorterCaseSensitive.score("naruto shippuden")
        )

        val repoId = Uuid.random()
        val pluginLower = samplePlugin(repoId, name = "streamhub", description = "watch movies")
        val pluginUpper = samplePlugin(repoId, name = "STREAMHUB", description = "WATCH MOVIES")

        assertTrue(PluginFilterByQuery(query = "STREAM")(pluginLower))
        assertEquals(100, PluginSortBy(query = "STREAM", ignoreCase = true).score(pluginLower))
        assertTrue(
            PluginSortBy(query = "STREAM", ignoreCase = false).score(pluginUpper) >
                PluginSortBy(query = "STREAM", ignoreCase = false).score(pluginLower)
        )
    }

    @Test
    fun derivedRepositoryStateAddingAndRemovingTrackTypesAccurately() {
        val repoId = Uuid.random()
        val typedPlugin = samplePlugin(repoId, name = "Typed", tvTypes = persistentListOf(TvType.Movie, TvType.Anime))
        val untypedPlugin = samplePlugin(repoId, name = "Untyped", tvTypes = persistentListOf())

        val empty = DerivedRepositoryState()
        val afterTyped = empty.adding(typedPlugin)
        assertTrue(afterTyped.containsType(TvType.Movie))
        assertTrue(afterTyped.containsType(TvType.Anime))
        assertFalse(afterTyped.containsType(TvType.Others))

        val afterBoth = afterTyped.adding(untypedPlugin)
        assertTrue(afterBoth.containsType(TvType.Others))

        val backToEmpty = afterBoth.removing(untypedPlugin).removing(typedPlugin)
        assertEquals(empty, backToEmpty)
        assertFalse(backToEmpty.containsType(TvType.Movie))
        assertFalse(backToEmpty.containsType(TvType.Anime))
        assertFalse(backToEmpty.containsType(TvType.Others))

        // Whitespace-only language must bucket under "" in both DerivedRepositoryState and FilterPlugin
        val blankLangPlugin = samplePlugin(repoId, name = "BlankLang", language = "   ")
        val stateWithBlankLang = empty.adding(blankLangPlugin)
        assertEquals(1, stateWithBlankLang.languageCount[""])
        val removeUnknownLangFilter = FilterPlugin(removeLanguages = persistentSetOf(""))
        assertFalse(removeUnknownLangFilter(blankLangPlugin))
        assertTrue(FilterPlugin()(blankLangPlugin))
    }

    @Test
    fun doubleColorPickerGuardsZeroAndNegativeSizeAgainstNaN() {
        for (badSize in listOf(IntSize.Zero, IntSize(0, 100), IntSize(100, 0), IntSize(-10, 50))) {
            val (s, v) = circularSquareHsvColorForPosition(Offset(25f, 25f), badSize)
            assertFalse(s.isNaN() || s.isInfinite(), "Expected finite saturation for $badSize, got $s")
            assertFalse(v.isNaN() || v.isInfinite(), "Expected finite value for $badSize, got $v")
            assertEquals(0f, s)
            assertEquals(0f, v)
        }

        val (centerS, centerV) = circularSquareHsvColorForPosition(Offset(50f, 50f), IntSize(100, 100))
        assertEquals(0.5f, centerS, 0.001f)
        assertEquals(0.5f, centerV, 0.001f)

        val (outsideS, outsideV) = circularSquareHsvColorForPosition(Offset(500f, -500f), IntSize(100, 100))
        assertTrue(outsideS in 0f..1f)
        assertTrue(outsideV in 0f..1f)

        val (unspecS, unspecV) = circularSquareHsvColorForPosition(Offset.Unspecified, IntSize(100, 100))
        assertEquals(0f, unspecS)
        assertEquals(0f, unspecV)

        // SquareColorPicker must also guard zero/negative sizes and non-finite positions
        for (badSize in listOf(IntSize.Zero, IntSize(0, 100), IntSize(-5, 50))) {
            val (sqS, sqV) = squareHsvColorForPosition(Offset(10f, 10f), badSize)
            assertEquals(0f, sqS)
            assertEquals(0f, sqV)
        }
        val (sqNaNS, sqNaNV) = squareHsvColorForPosition(Offset.Unspecified, IntSize(100, 100))
        assertEquals(0f, sqNaNS)
        assertEquals(0f, sqNaNV)
        val (sqCornerS, sqCornerV) = squareHsvColorForPosition(Offset(100f, 0f), IntSize(100, 100))
        assertEquals(1f, sqCornerS, 0.001f)
        assertEquals(1f, sqCornerV, 0.001f)
    }

    @Test
    fun ringColorPickerRadiusAndHitTestingHandleNonSquareSmallAndTinySizes() {
        // Non-square must use minDimension to match drawWithCache
        assertEquals(90f, computeRingRadius(IntSize(300, 200), 20f))
        assertEquals(90f, computeRingRadius(IntSize(200, 300), 20f))
        // Tiny size where strokeWidth > minDimension must clamp non-negative
        assertEquals(0f, computeRingRadius(IntSize(10, 10), 20f))
        assertEquals(0f, computeRingRadius(IntSize.Zero, 20f))

        // Standard ring: radius=90, stroke=20 -> hit range [80, 100]
        val center = Offset(100f, 100f)
        assertTrue(isTouchInRing(Offset(190f, 100f), center, radius = 90f, strokeWidth = 20f))
        assertFalse(isTouchInRing(Offset(150f, 100f), center, radius = 90f, strokeWidth = 20f))
        assertFalse(isTouchInRing(Offset(210f, 100f), center, radius = 90f, strokeWidth = 20f))

        // Small ring where radius < halfStroke: innerRadius must clamp to 0f (no bogus inner hole!)
        val smallRadius = computeRingRadius(IntSize(30, 30), 20f) // 5f < halfStroke 10f
        assertEquals(5f, smallRadius)
        assertTrue(isTouchInRing(Offset(15f, 15f), Offset(15f, 15f), smallRadius, 20f))
        assertFalse(isTouchInRing(Offset(40f, 15f), Offset(15f, 15f), smallRadius, 20f))

        // Tiny ring where radius == 0f: innerRadiusSquared (0) <= outerRadiusSquared (100)
        assertTrue(isTouchInRing(Offset(5f, 5f), Offset(5f, 5f), radius = 0f, strokeWidth = 20f))
        assertFalse(isTouchInRing(Offset(25f, 5f), Offset(5f, 5f), radius = 0f, strokeWidth = 20f))

        // Non-finite inputs must never produce NaN or match arbitrary coordinates
        assertEquals(0f, computeRingRadius(IntSize(100, 100), Float.NaN))
        assertEquals(0f, computeRingRadius(IntSize(100, 100), Float.POSITIVE_INFINITY))
        assertEquals(50f, computeRingRadius(IntSize(100, 100), -10f))
        assertFalse(isTouchInRing(Offset.Unspecified, center, radius = 90f, strokeWidth = 20f))
        assertFalse(isTouchInRing(Offset(1000f, 1000f), center, radius = 90f, strokeWidth = Float.POSITIVE_INFINITY))
        assertFalse(isTouchInRing(Offset(190f, 100f), center, radius = Float.NaN, strokeWidth = 20f))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun extensionsViewModelTreatsTimeoutsAsUiFailuresNotCancellations(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val repoInfo = RepositoryInfo(iconUrl = null, name = "Repo", url = "https://repo.example")
            lateinit var loadedPluginUuid: Uuid
            val downloadStarted = CompletableDeferred<Unit>()
            var failDownloadWithTimeout = true

            val fakeManager = object : RepositoryManager {
                override fun getRepositories(): List<RepositoryInfo> = listOf(repoInfo)

                override suspend fun getPlugins(
                    repository: RepositoryInfo,
                    repositoryUuid: Uuid
                ): Pair<RepositoryInfo, List<Plugin>> {
                    val plugin = samplePlugin(
                        repoId = repositoryUuid,
                        name = "Demo",
                        downloadLocation = "/tmp/demo.cs3",
                        source = PluginDownloadSource(
                            size = 100L,
                            internalName = "Demo",
                            pluginUrl = "https://repo.example/demo.cs3",
                            repositoryUrl = repository.url,
                            digest = null,
                        )
                    )
                    loadedPluginUuid = plugin.uuid
                    return repository to listOf(plugin)
                }

                override fun getLocalPlugins(localUuid: Uuid): List<Plugin> = emptyList()

                override suspend fun deletePlugin(location: String) {
                    withTimeout(10L) { delay(5_000L) }
                }

                override suspend fun deleteRepository(repository: RepositoryInfo) {
                    withTimeout(10L) { delay(5_000L) }
                }

                override suspend fun downloadPlugin(
                    source: PluginDownloadSource,
                    downloadProgress: (Long, Long?) -> Unit
                ): String {
                    if (failDownloadWithTimeout) {
                        withTimeout(10L) { delay(5_000L) }
                    }
                    downloadStarted.complete(Unit)
                    delay(5_000L)
                    return "/tmp/demo.cs3"
                }

                override suspend fun updateRepositoryInfo(repository: RepositoryInfo) {}
            }

            val vm = ExtensionsViewModel2(
                settings = AppSettings(InMemoryPreferenceStore()),
                manager = fakeManager,
            )

            vm.onAction(ExtensionsAction.Init)
            val repoUuid = withTimeout(5_000L) {
                vm.state.first { state ->
                    state.repositories.data.values.any { it.info.url == repoInfo.url && it.status is RepositoryStatus.Success } &&
                        state.plugins.data.isNotEmpty()
                }.repositories.data.values.first { it.info.url == repoInfo.url }.uuid
            }

            // 1. deletePlugin hitting TimeoutCancellationException must transition to PluginStatus.Failed
            vm.onAction(ExtensionsAction.DeletePlugin(loadedPluginUuid))
            val failedDeletePlugin = withTimeout(5_000L) {
                vm.state.first { it.plugins[loadedPluginUuid]?.status is PluginStatus.Failed }
                    .plugins[loadedPluginUuid]?.status as PluginStatus.Failed
            }
            assertTrue(failedDeletePlugin.cause is TimeoutCancellationException)

            // 2. deleteRepository hitting TimeoutCancellationException must transition to RepositoryStatus.Failure
            vm.onAction(ExtensionsAction.DeleteRepository(repoUuid))
            val failedDeleteRepo = withTimeout(5_000L) {
                vm.state.first { it.repositories[repoUuid]?.status is RepositoryStatus.Failure }
                    .repositories[repoUuid]?.status as RepositoryStatus.Failure
            }
            assertTrue(failedDeleteRepo.cause is TimeoutCancellationException)

            // 3. downloadPlugin hitting TimeoutCancellationException must transition to PluginStatus.Failed
            vm.onAction(ExtensionsAction.DownloadPlugin(loadedPluginUuid))
            val failedDownload = withTimeout(5_000L) {
                vm.state.first {
                    val st = it.plugins[loadedPluginUuid]?.status
                    st is PluginStatus.Failed && st !== failedDeletePlugin
                }.plugins[loadedPluginUuid]?.status as PluginStatus.Failed
            }
            assertTrue(failedDownload.cause is TimeoutCancellationException)

            // 4. Explicit cancellation of download must still reset plugin status to Idle
            failDownloadWithTimeout = false
            vm.onAction(ExtensionsAction.DownloadPlugin(loadedPluginUuid))
            withTimeout(5_000L) { downloadStarted.await() }
            vm.onAction(ExtensionsAction.CancelPluginDownloader(loadedPluginUuid))
            withTimeout(5_000L) {
                vm.state.first { it.plugins[loadedPluginUuid]?.status is PluginStatus.Idle }
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun githubViewModelTreatsTimeoutAsDialogError(): Unit = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val vm = GithubViewModel(
                remoteUserName = "user",
                remoteRepository = "repo",
                remotePrereleaseTag = "pre",
                remoteContentType = "application/vnd.android.package-archive",
                versionName = "1.0.0",
                isPrerelease = false,
                isDebug = false,
                buildSha = "abcdef0",
                settings = AppSettings(InMemoryPreferenceStore()),
                updater = object : AppUpdater {
                    override suspend fun update(
                        settings: AppSettings,
                        url: String,
                        digest: DigestPair?,
                        downloadProgress: (Long, Long?) -> Unit
                    ) {}
                },
                repository = object : GithubRepository {
                    override suspend fun getRelease(
                        userName: String,
                        repository: String,
                        prerelease: Boolean,
                        prereleaseTag: String,
                        contentType: String
                    ): GithubFile {
                        withTimeout(10L) { delay(5_000L) }
                        error("unreachable")
                    }

                    override suspend fun getSha(
                        userName: String,
                        repository: String,
                        tag: String
                    ): String = "1234567"
                }
            )

            vm.onAction(GithubAction.SearchForUpdate)
            val errorState = withTimeout(5_000L) {
                vm.state.first { it.dialog?.state is GithubUpdateDialogState.Error }
                    .dialog?.state as GithubUpdateDialogState.Error
            }
            assertTrue(errorState.error is TimeoutCancellationException)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun inMemoryPreferenceStoreHandlesConcurrentReadsWritesAndSnapshotsSafely(): Unit = runBlocking {
        val store = InMemoryPreferenceStore()
        val threadCount = 8
        val keysPerThread = 100
        val executor = Executors.newFixedThreadPool(threadCount)
        try {
            val startLatch = CountDownLatch(1)
            val sharedFutures = (0 until threadCount).map { threadIdx ->
                executor.submit(Callable<PreferenceData<String>> {
                    startLatch.await()
                    val sharedPref = store.getString("shared_key", "default")
                    for (i in 0 until keysPerThread) {
                        val keyPref = store.getInt("key_${threadIdx}_$i", -1)
                        keyPref.set(i)
                        if (i % 10 == 0) {
                            store.getAll()
                        }
                        if (i % 2 == 0) {
                            sharedPref.set("val_${threadIdx}_$i")
                        } else {
                            sharedPref.delete()
                        }
                    }
                    sharedPref
                })
            }

            startLatch.countDown()
            val returnedPrefs = sharedFutures.map { it.get(15, TimeUnit.SECONDS) }

            // All threads racing to create "shared_key" must receive the exact same instance
            val firstInstance = returnedPrefs.first()
            for (pref in returnedPrefs) {
                assertSame(firstInstance, pref)
            }

            // All disjoint keys created across threads must be preserved
            val snapshot = store.getAll()
            assertEquals(1 + threadCount * keysPerThread, snapshot.size)
            for (t in 0 until threadCount) {
                for (i in 0 until keysPerThread) {
                    assertEquals(i, store.getInt("key_${t}_$i", -1).get())
                }
            }

            // get(), isSet(), and changes() must remain consistent after concurrent set/delete
            val finalValue = firstInstance.get()
            assertEquals(finalValue, firstInstance.changes().first())
            firstInstance.set("stable")
            assertTrue(firstInstance.isSet())
            assertEquals("stable", firstInstance.get())
            assertEquals("stable", firstInstance.changes().first())
            firstInstance.delete()
            assertFalse(firstInstance.isSet())
            assertEquals("default", firstInstance.get())
            assertEquals("default", firstInstance.changes().first())

            // Float.NaN default must return the same instance and stay linked
            val nanPref1 = store.getFloat("nan_key", Float.NaN)
            val nanPref2 = store.getFloat("nan_key", Float.NaN)
            assertSame(nanPref1, nanPref2)
            nanPref1.set(2.5f)
            assertEquals(2.5f, nanPref2.get())

            // Different defaults for the same key must still share live backing state
            val handleA = store.getString("multi_default", "default_a")
            val handleB = store.getString("multi_default", "default_b")
            assertEquals("default_a", handleA.get())
            assertEquals("default_b", handleB.get())
            handleB.set("live_value")
            assertEquals("live_value", handleA.get())
            assertEquals("live_value", handleA.changes().first())
            handleA.delete()
            assertFalse(handleB.isSet())
            assertEquals("default_b", handleB.get())
            assertEquals("default_b", handleB.changes().first())
        } finally {
            executor.shutdownNow()
        }
    }

    private fun samplePlugin(
        repoId: Uuid,
        name: String,
        description: String? = null,
        language: String? = "en",
        tvTypes: kotlinx.collections.immutable.PersistentList<TvType> = persistentListOf(TvType.Movie),
        downloadLocation: String? = null,
        source: PluginDownloadSource? = null,
    ): Plugin = Plugin(
        info = PluginInfo(
            name = name,
            internalName = name,
            version = 1,
            tvTypes = tvTypes,
            authors = persistentListOf(),
            status = 1,
            iconUrl = null,
            language = language,
            description = description,
            repositoryUrl = null,
        ),
        source = source,
        status = PluginStatus.Idle,
        downloadLocation = downloadLocation,
        repository = repoId,
        uuid = Uuid.random(),
    )
}
