# Plan: Comprehensive Kotlin Audit & Hardening (`audit-hardening-20261226`)

## Phase 1: High-Risk Runtime, Audio, Memory & ANR Hardening

- [ ] **Task 1.1: Fix `PlayerGestureHelper` `LoudnessEnhancer` session-lifecycle & crash traps**
  - Files: `app/src/main/java/com/lagradost/cloudstream3/ui/player/PlayerGestureHelper.kt`, `app/src/test/java/com/lagradost/cloudstream3/ui/player/LoudnessBoostHelperTest.kt`
  - Acceptance: Tracks attached `audioSessionId`, guards `C.AUDIO_SESSION_ID_UNSET` and `AudioManager.ERROR`, recreates enhancer on session change, wraps `release()` and `setTargetGain()` in independent `try/catch`, unit tests cover all branches.

- [ ] **Task 1.2: Fix `DownloadUtils` unbounded Bitmap leak & broken Coil 3 HTTP headers**
  - Files: `app/src/main/java/com/lagradost/cloudstream3/utils/downloader/DownloadUtils.kt`, `app/src/test/java/com/lagradost/cloudstream3/utils/downloader/DownloadUtilsTest.kt`
  - Acceptance: Bounded `LruCache<String, Bitmap>` (capped at <= 16 MB), real Coil 3 `httpHeaders(NetworkHeaders)` with `User-Agent` + custom headers, `@WorkerThread` annotation, unit tests verify header construction & time estimation.

- [ ] **Task 1.3: Remove Main-thread `System.gc()` in `DataStore.Editor.apply()` & fix `EasterEggMonkeFragment` job lifecycle**
  - Files: `app/src/main/java/com/lagradost/cloudstream3/utils/DataStore.kt`, `app/src/main/java/com/lagradost/cloudstream3/ui/EasterEggMonkeFragment.kt`, `app/src/test/java/com/lagradost/cloudstream3/utils/DataStoreFolderTest.kt`
  - Acceptance: No `System.gc()` in `Editor.apply()`, `spawningJob?.cancel()` before relaunch & null on destroy, unit tests cover `DataStore.getFolderName` and `Editor` raw-type dispatch.

### Checkpoint 1
- [ ] Diff & static audit of Phase 1 files + unit tests written

## Phase 2: Compose Visual Footguns & Lazy Layout Performance

- [ ] **Task 2.1: Fix all 3 `likely` `gradient-to-transparent` footguns & cache color-picker brushes**
  - Files: `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/colorpicker/CircularColorPicker.kt`, `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/colorpicker/DoubleColorPicker.kt`, `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/colorpicker/SquareColorPicker.kt`
  - Acceptance: Matching-RGB zero-alpha stops in all 3 pickers, `drawWithCache` used in `DoubleColorPicker` & `SquareColorPicker`, `footgun-scan --all --fail` returns 0 `likely` hits.

- [ ] **Task 2.2: Fix `MultiSelectDialog` `SnapshotStateList` trap & add `key`/`contentType` to Compose Lazy layouts**
  - Files: `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/Dialog.kt`, `shared/src/commonMain/kotlin/com/mihon/presentation/settings/PreferenceScreen.kt`, `app/src/main/java/com/lagradost/cloudstream3/ui/settings/extensions/ExtensionsScreen.kt`, `app/src/main/java/com/lagradost/cloudstream3/ui/settings/testing/TestScreen.kt`, `app/src/main/java/com/lagradost/cloudstream3/ui/settings/logcat/LogcatDialog.kt`
  - Acceptance: `MultiSelectDialog` uses immutable `Set<T>` in `remember(selectedKeys) { mutableStateOf(...) }`, `PreferenceScreen` has stable keys + `contentType` + `LaunchedEffect(highlightKey)`, all audited `LazyColumn`/`LazyRow` items provide explicit `contentType`.

### Checkpoint 2
- [ ] `footgun-scan --all --fail` exits 0 with 0 `likely` hits

## Phase 3: Self-Review, Simplification & CI Verification

- [ ] **Task 3.1: Self-review (`review-local-changes`, `simplify-changes`, `kotlin-control-flow`, `kotlin-api-design`, `footgun-scan`)**
  - Acceptance: Zero dead imports, zero behavior regressions, clean minimal diff.

- [ ] **Task 3.2: Push & verify full GitHub Actions CI (`Pre-release`: compile + unit tests + lint + APK + `makeJar`)**
  - Acceptance: All workflows green on HEAD commit; all unit tests pass; update `plan.md` & `tracks.md`.
