# Technology Stack

## Languages & Build System

- **Language:** Kotlin (JVM target 1.8 / Java 17 Gradle toolchain), Kotlin Multiplatform (`commonMain`, `androidMain`, `jvmMain`, `webMain`).
- **Build:** Gradle 9.9.3 (Kotlin DSL), Android Gradle Plugin, Version Catalog (`gradle/libs.versions.toml`).
- **CI/CD:** GitHub Actions (JDK 17 Temurin):
  - `Pre-release`: `./gradlew assemblePrereleaseRelease androidSourcesJar makeJar` (runs `:app:test`, `:app:lintPrereleaseDebug`, `:app:check`, ABI-split release APKs, `classes.jar`).
  - `Pull Request`: `./gradlew library:checkKotlinAbi` and `./gradlew assemblePrereleaseDebug lint check`.
  - `Stable Release`: `./gradlew assembleStableRelease`.

## Modules

- `:app` — Android mobile & Android TV application (`com.ThitboKobe.Anime47` / namespace `com.lagradost.cloudstream3`).
- `:library` — Headless KMP extension/plugin API surface (`MainAPI`, `ExtractorApi`, `ParCollections`, network helpers).
- `:shared` — Shared Compose Multiplatform UI components, Material 3 theming, Mihon-forked declarative settings, and MVI ViewModels (`com.lagradost.cloudstream4`, `com.mihon`).
- `:desktopApp` — JVM Compose Multiplatform desktop entrypoint.
- `:docs` — Dokka API documentation module.

## Core Libraries

- **UI:** Jetpack Compose Multiplatform, Material 3, AndroidX RecyclerView / ViewPager2 / ViewBinding (legacy & TV views).
- **Media:** AndroidX Media3 `1.9.3` (ExoPlayer, HLS, DASH, Cast, Session, Cronet/OkHttp DataSource), NextLib FFmpeg `1.9.3-0.12.0`, Libass, PreviewSeekBar.
- **Networking & Serialization:** OkHttp, Cronet, NiceHTTP, Conscrypt, Jackson Kotlin, Kotlinx Serialization, Jsoup / Ksoup.
- **Image Loading:** Coil 3 `3.3.0` (`coil`, `coil-network-okhttp`, `coil-compose`).
- **Background & Storage:** SharedPreferences (`DataStore`), WorkManager, TorrentServer, SafeFile.
- **Testing:** JUnit 4, Kotlin Test, Espresso, Instancio.
