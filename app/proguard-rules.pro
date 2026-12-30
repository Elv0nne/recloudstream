# =============================================================================
# CloudStream R8 / ProGuard Rules (AGP 9 / R8 Full Mode — Max v7a TV Tuning)
# =============================================================================
# Deeply tuned for minimum DEX size, aggressive inlining/devirtualization,
# smallest DEX string pool, and lowest RAM footprint on 32-bit armeabi-v7a TVs,
# while guaranteeing 100% binary compatibility with:
#   - https://github.com/Elv0nne/cs347.git (Anime47Provider + Settings UI)
#   - https://github.com/Elv0nne/animevietsub.git (AnimeVietsubProvider + AbyssPlayer)
# =============================================================================

# Flatten all obfuscated classes into root package ("La;", "Lb;", ...) to shrink
# DEX type descriptors, string pool, and ART classloader memory on 32-bit v7a.
-repackageclasses ''

# Preserve attributes required by Jackson, kotlinx.serialization, kotlin-reflect,
# TypeReference generic resolution, and readable crash traces.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations

# =============================================================================
# Release Runtime Optimizations (CPU / DEX / RAM on 32-bit armeabi-v7a)
# =============================================================================

# Fold AppDebug.isDebug to constant false in release so R8 eliminates every
# debugAssert / debugWarning / debugPrint / debugException check & lambda.
-assumevalues class com.lagradost.cloudstream3.utils.AppDebug {
    public final boolean isDebug() return false;
}

# Strip verbose log calls and their string concatenations in release
# (keep Log.d / i / w / e intact for logError() and the in-app Logcat viewer).
-assumenosideeffects class android.util.Log {
    public static int v(...);
}

# Strip redundant Kotlin non-null parameter checks inside compiled app bytecode
# (Intrinsics methods themselves stay kept in kotlin.jvm.internal.* for .cs347/animevietsub;
# checkNotNull / !! is intentionally NOT stripped).
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNullParameter(java.lang.Object, java.lang.String);
    public static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
}

# =============================================================================
# Core Android / JVM / Reflection Contracts
# =============================================================================

# Keep native methods and their descriptor classes across all JNI libraries.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Keep Kotlin enums (values/valueOf used by Jackson, kotlinx.serialization, and DataStore).
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep enum com.lagradost.cloudstream3.** { *; }

# Keep Parcelables and Java Serializables.
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Keep AndroidManifest <meta-data>, Fragment no-arg constructors, WorkManager workers,
# and SharedPreferences change listener callbacks.
-keep class com.lagradost.cloudstream3.utils.CastOptionsProvider { *; }
-keepclassmembers class * extends androidx.fragment.app.Fragment {
    public <init>();
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * implements android.content.SharedPreferences$OnSharedPreferenceChangeListener {
    public void onSharedPreferenceChanged(android.content.SharedPreferences, java.lang.String);
}

# Keep MainAPI subclasses for CustomSite lookup (::class.simpleName + createInstance())
# and VideoClickAction class names for saved external player IDs (uniqueId()).
-keep class * extends com.lagradost.cloudstream3.MainAPI { public protected *; }
-keepnames class * extends com.lagradost.cloudstream3.actions.VideoClickAction

# Keep WebView @JavascriptInterface classes and methods (e.g. WebviewFragment.RepoApi).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.lagradost.cloudstream3.ui.WebviewFragment$RepoApi { *; }

# Keep private fields/methods accessed via reflection:
# - AppContextUtils.reduceDragSensitivity (ViewPager2.mRecyclerView, RecyclerView.mTouchSlop)
# - MainActivity TV focus scroll helper (RecyclerView.scrollStep)
-keepclassmembers class androidx.viewpager2.widget.ViewPager2 {
    androidx.recyclerview.widget.RecyclerView mRecyclerView;
}
-keepclassmembers class androidx.recyclerview.widget.RecyclerView {
    int mTouchSlop;
    void scrollStep(int, int, int[]);
}

# Keep package-private Media3 MKV EbmlReader subclass in androidx.media3.extractor.mkv.
-keep class androidx.media3.extractor.mkv.** { *; }

# =============================================================================
# JNI / Native Third-Party Libraries
# =============================================================================

# Conscrypt (Android TLS/SSL provider with NativeCrypto JNI).
-keep class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**

# Libass (ASS/SSA subtitle rendering JNI).
-keep class com.lagradost.libass.** { *; }

# NextLib FFmpeg Media3 renderers & MediaInfo JNI.
-keep class io.github.anilbeesetti.** { *; }

# TorrentServer native lib (libgojni.so) is excluded for v7a TV size savings;
# Go JNI will not call back reflectively so R8 can shrink unused wrapper classes.

# =============================================================================
# Serialization: Jackson & kotlinx.serialization
# =============================================================================

# Jackson + jackson-module-kotlin (used directly by cs347 & animevietsub + app fallback).
-keep class com.fasterxml.jackson.** { *; }
-keep class * extends com.fasterxml.jackson.core.type.TypeReference { *; }
-keep @com.fasterxml.jackson.annotation.JsonIgnoreProperties class * { *; }
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.* <fields>;
    @com.fasterxml.jackson.annotation.* <methods>;
}

# kotlinx.serialization relies on kotlinx-serialization-core's official R8 rules
# (unlocking ~268 kotlinx.serialization.json/internal classes + allowing R8 to
# optimize/obfuscate @Serializable classes while keeping serializers & reflective lookup).
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class * {
    static final ** Companion;
    static final ** INSTANCE;
    public static kotlinx.serialization.KSerializer serializer(...);
    public kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    public kotlinx.serialization.KSerializer serializer(...);
}

# =============================================================================
# CloudStream Host & Plugin Binary ABI Contract (cs347 & animevietsub)
# =============================================================================
# Use `public protected *;` and exact plugin-facing classes so R8 can shrink,
# inline, devirtualize, and obfuscate MainActivity (92 KB), MainActivityScreen,
# 44 heavy utils files (HlsPlaylistParser 94 KB, JsInterpreter 75 KB, UIHelper,
# AppContextUtils, DataStoreHelper, BackupUtils, InAppUpdater, SubtitleHelper...),
# PluginManager, RepositoryManager, WebViewResolver, all ui.** (1,431 classes),
# extractors, syncproviders, metaproviders, databinding, services, actions,
# cloudstream4, mihon, Media3, Coil, and unused third-party libraries.

# Root CloudStream API (non-recursive *, excluding MainActivity / app-only entrypoints):
# Keeps MainAPI, MainAPIKt, MainActivityKt (app), LoadResponse, SearchResponse,
# Episode, Actor, ActorData, DubStatus, TvType, ShowStatus, Score, HomePageList,
# HomePageResponse, MainPageData, MainPageRequest, SubtitleFile, ErrorLoadingException,
# WatchProgressListener, CommonActivity, CloudStreamApp, new*Response, mainPageOf.
-keep,includedescriptorclasses class
    !com.lagradost.cloudstream3.R,
    !com.lagradost.cloudstream3.R$*,
    !com.lagradost.cloudstream3.BuildConfig,
    !com.lagradost.cloudstream3.MainActivity,
    !com.lagradost.cloudstream3.MainActivity$*,
    !com.lagradost.cloudstream3.MainActivityScreenKt,
    !com.lagradost.cloudstream3.MainActivityScreenKt$*,
    !com.lagradost.cloudstream3.AcraApplication,
    !com.lagradost.cloudstream3.AcraApplication$*,
    !com.lagradost.cloudstream3.DownloaderTestImpl,
    !com.lagradost.cloudstream3.DownloaderTestImpl$*,
    com.lagradost.cloudstream3.* {
    public protected *;
}

# Plugin entrypoint & Cloudflare interceptor directly linked by cs347 & animevietsub.
-keep,includedescriptorclasses class com.lagradost.cloudstream3.plugins.Plugin,
    com.lagradost.cloudstream3.plugins.Plugin$*,
    com.lagradost.cloudstream3.plugins.BasePlugin,
    com.lagradost.cloudstream3.plugins.BasePlugin$*,
    com.lagradost.cloudstream3.plugins.CloudstreamPlugin {
    public protected *;
}
-keep,includedescriptorclasses class com.lagradost.cloudstream3.network.CloudflareKiller,
    com.lagradost.cloudstream3.network.CloudflareKiller$* {
    public protected *;
}

# Exact utils classes linked by cs347 & animevietsub (unlocks ~500 KB of other utils).
-keep,includedescriptorclasses class com.lagradost.cloudstream3.utils.DataStore,
    com.lagradost.cloudstream3.utils.DataStore$*,
    com.lagradost.cloudstream3.utils.ExtractorLink,
    com.lagradost.cloudstream3.utils.ExtractorLink$*,
    com.lagradost.cloudstream3.utils.DrmExtractorLink,
    com.lagradost.cloudstream3.utils.DrmExtractorLink$*,
    com.lagradost.cloudstream3.utils.ExtractorLinkType,
    com.lagradost.cloudstream3.utils.Qualities,
    com.lagradost.cloudstream3.utils.Qualities$*,
    com.lagradost.cloudstream3.utils.ExtractorApi,
    com.lagradost.cloudstream3.utils.ExtractorApi$*,
    com.lagradost.cloudstream3.utils.ExtractorApiKt,
    com.lagradost.cloudstream3.utils.AppUtils,
    com.lagradost.cloudstream3.utils.AppUtils$* {
    public protected *;
}

# Library API & NiceHttp (app.get / app.post / app.baseClient / NiceResponse).
-keep,includedescriptorclasses class !com.lagradost.api.R, !com.lagradost.api.R$*, com.lagradost.api.** {
    public protected *;
}
-keep,includedescriptorclasses class com.lagradost.nicehttp.** {
    public protected *;
}

# =============================================================================
# Runtime Libraries Linked by cs347 & animevietsub (Public ABI Only)
# =============================================================================

# Core Kotlin stdlib packages targeted by Kotlin plugin bytecode (public/protected only),
# plus kotlin-reflect entrypoints for jacksonObjectMapper() & createInstance().
-keep class kotlin.*,
    kotlin.jvm.*,
    kotlin.jvm.internal.*,
    kotlin.jvm.functions.*,
    kotlin.collections.*,
    kotlin.text.*,
    kotlin.coroutines.*,
    kotlin.coroutines.intrinsics.*,
    kotlin.coroutines.jvm.internal.*,
    kotlin.ranges.*,
    kotlin.sequences.*,
    kotlin.io.*,
    kotlin.math.*,
    kotlin.comparisons.*,
    kotlin.enums.* {
    public protected *;
}
-keep class kotlin.Metadata { *; }
-keep class kotlin.reflect.KClass, kotlin.reflect.KClassifier, kotlin.reflect.KCallable,
    kotlin.reflect.KFunction, kotlin.reflect.KParameter, kotlin.reflect.KProperty,
    kotlin.reflect.KProperty0, kotlin.reflect.KProperty1, kotlin.reflect.KMutableProperty,
    kotlin.reflect.KMutableProperty0, kotlin.reflect.KMutableProperty1, kotlin.reflect.KType,
    kotlin.reflect.KTypeProjection, kotlin.reflect.KVariance, kotlin.reflect.KVisibility { public protected *; }
-keep class kotlin.reflect.jvm.ReflectJvmMapping, kotlin.reflect.jvm.KTypesJvm, kotlin.reflect.jvm.KClassesJvm { public protected *; }
-keep class kotlin.reflect.full.** { public protected *; }
-keep class kotlin.reflect.jvm.internal.ReflectionFactoryImpl { *; }
-keep class kotlin.reflect.jvm.internal.impl.serialization.deserialization.builtins.BuiltInsLoaderImpl { *; }
-keep class kotlin.reflect.jvm.internal.impl.km.jvm.internal.JvmMetadataExtensions { *; }
-keep class kotlin.reflect.jvm.internal.impl.load.java.FieldOverridabilityCondition { *; }
-keep class kotlin.reflect.jvm.internal.impl.load.java.ErasedOverridabilityCondition { *; }
-keep class kotlin.reflect.jvm.internal.impl.load.java.JavaIncompatibilityRulesOverridabilityCondition { *; }
-dontwarn kotlin.reflect.jvm.internal.**

# Core Coroutines + sync + Android dispatcher (unlocks Flow & Channels for R8).
-keep class kotlinx.coroutines.*,
    kotlinx.coroutines.sync.*,
    kotlinx.coroutines.android.* {
    public protected *;
}

# Networking & HTML parsing public APIs only — unlocks okhttp3.internal.** (~150 classes),
# okio.internal.** (hot streaming I/O), and org.jsoup.parser/helper/internal/safety.** (~130 classes)!
-keep class !okhttp3.internal.**, okhttp3.* { public protected *; }
-keep class !okio.internal.**, okio.* { public protected *; }
-keep class org.jsoup.Jsoup, org.jsoup.nodes.*, org.jsoup.select.* { public protected *; }
-keep class org.jetbrains.annotations.** { *; }

# AndroidX UI classes linked by cs347 (Anime47Plugin / Anime47SettingsDialog / Anime47SettingsFragment).
# RecyclerView keeps class name only (Anime47SettingsFragment calls android.view.View methods on listView),
# unlocking RecyclerView's ~130 methods & inner classes for full R8 inlining on TV scrolling!
-keep class androidx.preference.** { public protected *; }
-keep class androidx.preference.R$* { *; }
-keep class androidx.recyclerview.widget.RecyclerView
-keep,includedescriptorclasses class androidx.appcompat.app.AppCompatActivity { public protected *; }
-keep,includedescriptorclasses class androidx.fragment.app.Fragment { public protected *; }
-keep,includedescriptorclasses class androidx.fragment.app.DialogFragment { public protected *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentActivity { public protected *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentManager { public protected *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentTransaction { public protected *; }
-keep,includedescriptorclasses class androidx.activity.ComponentActivity { public protected *; }
-keep class androidx.lifecycle.Lifecycle { public protected *; }
-keep class androidx.lifecycle.Lifecycle$* { public protected *; }
-keep class androidx.lifecycle.LifecycleOwner { public protected *; }
-keep class androidx.lifecycle.ViewModelStoreOwner { public protected *; }

# =============================================================================
# Optional / Non-Android JVM references in dependencies
# =============================================================================
-dontwarn java.lang.invoke.StringConcatFactory
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn org.w3c.dom.**
-dontwarn org.xmlpull.v1.**
-dontwarn java.beans.**
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn javax.naming.**
-dontwarn javax.management.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn sun.misc.Unsafe
