# Plan: Comprehensive Kotlin Audit & Hardening (`audit-hardening-20261226`)

## Phase 1: High-Risk Runtime, Audio, Memory & ANR Hardening

- [x] **Task 1.1: Fix `PlayerGestureHelper` `LoudnessEnhancer` session-lifecycle & crash traps** (`a29ceee7`)
  - Files: `app/src/main/java/com/lagradost/cloudstream3/ui/player/PlayerGestureHelper.kt`, `app/src/test/java/com/lagradost/cloudstream3/ui/player/LoudnessBoostHelperTest.kt`
  - Acceptance: Tracks attached `audioSessionId`, guards `AUDIO_SESSION_ID_UNSET` and `AUDIO_SESSION_ID_ERROR`, recreates enhancer on session change, wraps `release()` and `setTargetGain()` in independent `try/catch`, unit tests cover all branches.

- [x] **Task 1.2: Fix `DownloadUtils` unbounded Bitmap leak & broken Coil 3 HTTP headers** (`a29ceee7`)
  - Files: `app/src/main/java/com/lagradost/cloudstream3/utils/downloader/DownloadUtils.kt`, `app/src/test/java/com/lagradost/cloudstream3/utils/downloader/DownloadUtilsTest.kt`
  - Acceptance: Bounded `LruCache<String, Bitmap>` (4–16 MB), real Coil 3 `httpHeaders(NetworkHeaders)` with `User-Agent` + custom headers, `@WorkerThread` annotation, unit tests verify header construction & cache sizing.

- [x] **Task 1.3: Remove Main-thread `System.gc()` in `DataStore.Editor.apply()` & fix `EasterEggMonkeFragment` job lifecycle** (`a29ceee7`)
  - Files: `app/src/main/java/com/lagradost/cloudstream3/utils/DataStore.kt`, `app/src/main/java/com/lagradost/cloudstream3/ui/EasterEggMonkeFragment.kt`, `app/src/test/java/com/lagradost/cloudstream3/utils/DataStoreFolderTest.kt`
  - Acceptance: No `System.gc()` in `Editor.apply()`, `spawningJob?.cancel()` before relaunch & null on destroy, unit tests cover `DataStore.getFolderName` and `Editor.setKeyRaw`/`apply`.

### Checkpoint 1
- [x] Diff & static audit of Phase 1 files + 10 unit test methods written (`a29ceee7`)

## Phase 2: Compose Visual Footguns & Lazy Layout Performance

- [x] **Task 2.1: Fix all 3 `likely` `gradient-to-transparent` footguns & cache color-picker brushes** (`787e0599`)
  - Files: `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/colorpicker/CircularColorPicker.kt`, `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/colorpicker/DoubleColorPicker.kt`, `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/colorpicker/SquareColorPicker.kt`
  - Acceptance: Matching-RGB zero-alpha stops in all 3 pickers, `drawWithCache` used in `DoubleColorPicker` & `SquareColorPicker`, `footgun-scan --all --fail` returns 0 `likely` hits.

- [x] **Task 2.2: Fix `MultiSelectDialog` `SnapshotStateList` trap & add `key`/`contentType` to Compose Lazy layouts** (`787e0599`)
  - Files: `shared/src/commonMain/kotlin/com/lagradost/cloudstream4/compose/Dialog.kt`, `shared/src/commonMain/kotlin/com/mihon/presentation/settings/PreferenceScreen.kt`, `app/src/main/java/com/lagradost/cloudstream3/ui/settings/extensions/ExtensionsScreen.kt`, `app/src/main/java/com/lagradost/cloudstream3/ui/settings/testing/TestScreen.kt`, `app/src/main/java/com/lagradost/cloudstream3/ui/settings/logcat/LogcatDialog.kt`
  - Acceptance: `MultiSelectDialog` uses immutable `Set<T>` in `remember(selectedKeys) { mutableStateOf(...) }`, `PreferenceScreen` has stable keys + `contentType` + `LaunchedEffect(highlightKey)`, all audited `LazyColumn`/`LazyRow` items provide explicit `contentType`.

### Checkpoint 2
- [x] `footgun-scan --all --fail` exited 0 with 0 `likely` hits across 1,227 tracked files

## Phase 3: Self-Review, Simplification & CI Verification

- [x] **Task 3.1: Self-review (`review-local-changes`, `simplify-changes`, `kotlin-control-flow`, `kotlin-api-design`, `footgun-scan`)**
  - Acceptance: Zero dead imports, zero `:library` ABI changes, zero `likely` footgun hits, clean minimal diffs.

- [x] **Task 3.2: Push & verify full GitHub Actions CI (`Pre-release`: compile + unit tests + lint + APK + `makeJar`)** (`9606c20d` — Run `51910673732` PASSED)
  - Acceptance: All workflows green on HEAD commit; all unit tests pass.
