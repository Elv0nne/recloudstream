# Spec: Comprehensive Kotlin Audit & Hardening (`audit-hardening-20261226`)

## Goal

Eliminate verified high-risk runtime bugs, memory leaks, ANR/jank hazards, visual footguns, and Compose performance bottlenecks discovered across `:app` and `:shared` through static audits (`footgun-scan`, `anr-audit-and-fix`, `compose-performance`, `jetpack-compose-performance`, `media-playback-footguns`, `state-and-background-footguns`, `data-layer-footguns`, `remote-api-footguns`, `compose-screens-footguns`), without altering existing external behaviors or `:library` binary compatibility.

## Verified Findings In Scope

### 1. Audio Session Lifecycle & Crash Risk (`PlayerGestureHelper.kt:373-391`)
- **Trap:** `media-playback-footguns/per-track-loudness-normalization`
- **Defects:**
  1. Reuses stale `LoudnessEnhancer` across episode/mirror switches even when a new `ExoPlayer` gets a new `audioSessionId` (volume boost >100% silently stops working on episode 2+).
  2. Guards `AudioManager.ERROR` (`-1`) but misses `C.AUDIO_SESSION_ID_UNSET` (`0`).
  3. Uncaught `existing.setTargetGain(boost)` and `loudnessEnhancer?.release()` on the main thread can throw when the previous session is dead.
- **Fix:** Track the session id attached to `loudnessEnhancer`, recreate safely on session change, guard both `AUDIO_SESSION_ID_UNSET` and `AudioManager.ERROR`, wrap `setTargetGain`/`release` in independent `try/catch`, and extract pure session/gain transition logic for unit testing.

### 2. Unbounded Bitmap Memory Leak & Broken Coil 3 Headers (`DownloadUtils.kt:27-60`)
- **Traps:** Memory leak (fatal on 3 GB RAM Android TV), broken HTTP headers (`remote-api-footguns`), ANR contract clarity (`anr-audit-and-fix`)
- **Defects:**
  1. `cachedBitmaps = ConcurrentHashMap<String, Bitmap>()` has no eviction and retains every downloaded/notified/played poster Bitmap indefinitely.
  2. `headers` were placed into Coil 3 `ImageRequest.extras` instead of `httpHeaders(NetworkHeaders)` — headers (`Referer`, `User-Agent`, auth) were silently ignored on protected poster URLs.
  3. `runBlocking` is currently safe because all 3 verified callers (`SubscriptionWorkManager`, `GeneratorPlayer`, `DownloadManager`) invoke it on IO dispatchers; annotate `@WorkerThread` to prevent future main-thread ANR regressions.
- **Fix:** Replace `ConcurrentHashMap` with memory-bounded `LruCache<String, Bitmap>` (capped at ~8–16 MB), build real Coil 3 `NetworkHeaders` (defaulting `User-Agent` and preserving extension headers), add `@WorkerThread`, and unit-test header construction + time formatting.

### 3. Main-Thread Explicit `System.gc()` Stall (`DataStore.kt:83-86`) & Job Lifecycle (`EasterEggMonkeFragment.kt:53`)
- **Traps:** `anr-audit-and-fix` (main-thread stop-the-world GC pause), `state-and-background-footguns/named-job-lifecycle-discipline`
- **Defects:**
  1. `DataStore.Editor.apply()` calls `System.gc()` directly on the caller's thread (including Main thread during settings/backup writes).
  2. `EasterEggMonkeFragment.onBindingCreated()` assigns `spawningJob = lifecycleScope.launch { ... }` without cancelling any prior job first; `onDestroyView()` cancels without nulling.
- **Fix:** Remove `System.gc()` from `DataStore.Editor.apply()`; cancel-before-relaunch and null-on-teardown `spawningJob`.

### 4. Color Picker Gradient-to-Transparent Footguns & Per-Frame Brush Allocation (`CircularColorPicker.kt:151`, `DoubleColorPicker.kt:153`, `SquareColorPicker.kt:108`)
- **Traps:** ALL 3 `likely` hits in `footgun-scan` (`compose-visuals-footguns/smooth-scrim-gradient`) + `jetpack-compose-performance` Category 6 (`graphics-performance`)
- **Defects:**
  1. `Color.Transparent` is `RGB(0,0,0)` at alpha 0, so fading bright white/saturated hue to `Color.Transparent` pulls RGB through black (muddy dark band in the middle of the picker).
  2. `DoubleColorPicker` and `SquareColorPicker` allocate `Brush.verticalGradient` / `Brush.horizontalGradient` inside `Canvas { ... }` on every draw pass instead of caching with `Modifier.drawWithCache`.
- **Fix:** Use matching-RGB zero-alpha stops (`centerColor.copy(alpha = 0f)` / `hueColor.copy(alpha = 0f)`), and move `DoubleColorPicker` & `SquareColorPicker` drawing to `Modifier.drawWithCache`.

### 5. Compose Lazy Layout Performance & `SnapshotStateList` Trap (`Dialog.kt`, `PreferenceScreen.kt`, `ExtensionsScreen.kt`, `TestScreen.kt`, `LogcatDialog.kt`)
- **Traps:** `jetpack-compose-performance` Category 3 (`lazy-layouts.md`)
- **Defects:**
  1. `MultiSelectDialog` (`Dialog.kt:354`) uses `.toMutableStateList()` (`SnapshotStateList`) with `selected.contains(key)` inside `LazyColumn` (O(N) lookup + full-list recomposition on every toggle) and omits `selectedKeys` key in `remember`.
  2. `PreferenceScreen.kt` omits both `key` and `contentType` on `LazyColumn` items and uses `LaunchedEffect(Unit)` instead of `LaunchedEffect(highlightKey)`.
  3. `ExtensionsScreen.kt`, `TestScreen.kt`, `LogcatDialog.kt`, and `Dialog.kt` omit `contentType` on `LazyColumn`/`LazyRow` items, preventing Compose slot reuse across scrolls.
- **Fix:** Switch `MultiSelectDialog` to immutable `Set<T>` in `remember(selectedKeys) { mutableStateOf(...) }`, add stable `key` + `contentType` across these Lazy layouts, and add unit tests for pure selection/transition helpers.

## Dismissed Audit Candidates (Verified Non-Defects / Out of Scope)

- `GeneratorPlayer.kt:2423` (`job-relaunched-without-cancel`): `cancelAutoSkipCountdown()` is called at line 2417 immediately before assignment — false positive.
- `DownloadUtils.kt:47` (`runBlocking` ANR): all 3 callers (`SubscriptionWorkManager:191`, `GeneratorPlayer:385`, `DownloadManager:336`) verified to run on IO threads — dismissed as ANR, hardened with `@WorkerThread`.
- `CloudflareKiller.kt:53`, `DdosGuardKiller.kt:23`, `WebViewResolver.android.kt:55/68/148` (`runBlocking`): OkHttp `Interceptor.intercept` and WebView `shouldInterceptRequest` run on OkHttp/WebView IO threads, not Android main thread — dismissed as ANR (larger architectural refactor out of scope).
- `ParCollections.kt:27/51/64/93` & `AesHelper.kt:61`: public `:library` extension APIs frozen for `.cs3` plugin binary compatibility (`@Deprecated` where appropriate) — must not break ABI.
- `Settings*Screen.kt` / `SubtitlesScreen.kt` / `ColorDialog.kt` (`slider-value-range`): ranges match the stored preference domains (`0..10`, `5..60`, `0..400`, `75..150`, `0f..360f`); no imported out-of-range profiles found.
- `CircularColorPicker.kt:101`, `DoubleColorPicker.kt:113`, `RingColorPicker.kt:114`, `SquareColorPicker.kt:67` (`pointer-input-unit`): all callbacks/state read inside `pointerInput(Unit)` are already wrapped in `rememberUpdatedState(...)` or read from Compose `MutableState` (`radius`/`size`) — dismissed.
- `AppBar.kt:104` (`zeroed-bar-insets`): intentionally zeroed with explicit `TODO @WindowInsets` while hosted inside XML `FragmentContainerView` that already applies system bar insets.
- `SettingsUpdates.kt`, `LogcatDialog.kt`, `InAppUpdater.kt` (`bare-command-spawn`): Android-only (`logcat` / `pm` / `su`) commands, not macOS Desktop Finder launches — dismissed.
- `gradle/libs.versions.toml` (`strict-version`): intentional Coil 3.3.0 / JDK 8 target pin documented in comments — dismissed.
- `ContextHelper.jvm.kt` / `ContextHelper.web.kt` (`empty-actual`): intentional headless KMP stub for non-Android targets — dismissed.

## Acceptance Criteria

1. `footgun-scan --all --fail` reports **0 `likely` hits** across the entire repository (down from 3).
2. All new and existing unit tests pass (`:app:testPrereleaseDebugUnitTest`, `:app:testStableDebugUnitTest`).
3. Android Lint (`:app:lintPrereleaseDebug`), Release APK builds (`assemblePrereleaseRelease`), and `makeJar` pass 100% cleanly on GitHub Actions CI.
4. Zero changes to `:library` public ABI (`library.api` untouched).
