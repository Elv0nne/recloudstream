# =============================================================================
# CloudStream R8 / ProGuard Rules (AGP 9 / R8 Full Mode — Optimized for v7a TV)
# =============================================================================
# Tuned for maximum DEX reduction, method inlining, devirtualization, and low
# RAM footprint on 32-bit armeabi-v7a Android TVs while guaranteeing 100% binary
# compatibility with dynamically loaded .cs3 plugins:
#   - https://github.com/Elv0nne/cs347.git (Anime47Provider + Settings UI)
#   - https://github.com/Elv0nne/animevietsub.git (AnimeVietsubProvider + AbyssPlayer)
# =============================================================================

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
# (Intrinsics methods themselves stay kept in kotlin.jvm.internal.* for .cs3 plugins;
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

# Keep AndroidManifest <meta-data>, Fragment no-arg constructors, and WorkManager workers.
-keep class com.lagradost.cloudstream3.utils.CastOptionsProvider { *; }
-keepclassmembers class * extends androidx.fragment.app.Fragment {
    public <init>();
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep SharedPreferences change listener callbacks (Android stores listeners in a WeakHashMap).
-keepclassmembers class * implements android.content.SharedPreferences$OnSharedPreferenceChangeListener {
    public void onSharedPreferenceChanged(android.content.SharedPreferences, java.lang.String);
}

# Keep MainAPI subclasses for CustomSite lookup (::class.simpleName + createInstance())
# and VideoClickAction class names for saved external player IDs (uniqueId()).
-keep class * extends com.lagradost.cloudstream3.MainAPI { *; }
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

# TorrentServer (Go gomobile JNI bridge).
-keep class torrServer.** { *; }
-keep class go.** { *; }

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

# kotlinx.serialization (including reflective serializerOrNull / serializer<T> in AppUtils).
-keep class kotlinx.serialization.** { *; }
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers @kotlinx.serialization.Serializable class * {
    static final ** Companion;
    static final ** INSTANCE;
    public static kotlinx.serialization.KSerializer serializer(...);
    public kotlinx.serialization.KSerializer serializer(...);
    <init>(...);
    <fields>;
    <methods>;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    public kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.lagradost.cloudstream4.** { *; }
-keep @kotlinx.serialization.Serializable class com.mihon.** { *; }

# =============================================================================
# CloudStream Host & Plugin Binary ABI Contract (.cs3 dynamic plugins)
# =============================================================================
# Keep ONLY the public plugin API packages while unlocking app UI (ui.**),
# databinding, extractors, syncproviders, metaproviders, services, actions,
# downloader, videoskip, cloudstream4, mihon, Media3, Coil, and unused third-party
# libs (Gson, Zipline, FuzzyWuzzy, Rhino, Ksoup, Ktor HTTP, kotlinx.datetime,
# Coroutines Flow/Channels) for full R8 shrinking, inlining, and devirtualization.

# Root CloudStream API (non-recursive *): MainAPI, LoadResponse, SearchResponse,
# Episode, Actor, ActorData, DubStatus, TvType, ShowStatus, Score, HomePageList,
# HomePageResponse, MainPageData, MainPageRequest, SubtitleFile, ErrorLoadingException,
# WatchProgressListener, app, CommonActivity, CloudStreamApp, new*Response, mainPageOf.
-keep,includedescriptorclasses class !com.lagradost.cloudstream3.R, !com.lagradost.cloudstream3.R$*, !com.lagradost.cloudstream3.BuildConfig, com.lagradost.cloudstream3.* { *; }
-keep,includedescriptorclasses class com.lagradost.cloudstream3.plugins.** { *; }
-keep,includedescriptorclasses class com.lagradost.cloudstream3.network.** { *; }
# Root utils (non-recursive *, excluding AppDebug): ExtractorLink*, Qualities,
# DataStore, AppUtils, Coroutines, M3u8Helper, ExtractorApi, StringUtils, JsUnpacker, JsHunter.
-keep,includedescriptorclasses class !com.lagradost.cloudstream3.utils.AppDebug, com.lagradost.cloudstream3.utils.* { *; }
-keep,includedescriptorclasses class com.lagradost.cloudstream3.mvvm.** { *; }
-keep,includedescriptorclasses class com.lagradost.cloudstream3.subtitles.** { *; }
-keep,includedescriptorclasses class !com.lagradost.api.R, !com.lagradost.api.R$*, com.lagradost.api.** { *; }
-keep,includedescriptorclasses class com.lagradost.nicehttp.** { *; }
-keep,includedescriptorclasses class com.lagradost.safefile.** { *; }

# =============================================================================
# Runtime Libraries Linked by cs347 & animevietsub
# =============================================================================

# Keep Kotlin stdlib intact for plugins, while allowing R8 + kotlin-reflect's
# built-in R8 rules to shrink & optimize unused kotlin.reflect.jvm.internal.impl.**
# classes (cuts ~1,500+ unreachable reflection impl classes on 32-bit v7a).
-keep class !kotlin.reflect.**, kotlin.** { *; }
-keep class kotlin.reflect.KClass, kotlin.reflect.KClassifier, kotlin.reflect.KCallable,
    kotlin.reflect.KFunction, kotlin.reflect.KParameter, kotlin.reflect.KProperty,
    kotlin.reflect.KProperty0, kotlin.reflect.KProperty1, kotlin.reflect.KMutableProperty,
    kotlin.reflect.KMutableProperty0, kotlin.reflect.KMutableProperty1, kotlin.reflect.KType,
    kotlin.reflect.KTypeProjection, kotlin.reflect.KVariance, kotlin.reflect.KVisibility { *; }
-keep class kotlin.reflect.jvm.ReflectJvmMapping, kotlin.reflect.jvm.KTypesJvm, kotlin.reflect.jvm.KClassesJvm { *; }
-keep class kotlin.reflect.full.** { *; }
-keep class kotlin.reflect.jvm.internal.ReflectionFactoryImpl { *; }
-keep class kotlin.reflect.jvm.internal.impl.serialization.deserialization.builtins.BuiltInsLoaderImpl { *; }
-keep class kotlin.reflect.jvm.internal.impl.km.jvm.internal.JvmMetadataExtensions { *; }
-keep class kotlin.reflect.jvm.internal.impl.load.java.FieldOverridabilityCondition { *; }
-keep class kotlin.reflect.jvm.internal.impl.load.java.ErasedOverridabilityCondition { *; }
-keep class kotlin.reflect.jvm.internal.impl.load.java.JavaIncompatibilityRulesOverridabilityCondition { *; }
-dontwarn kotlin.reflect.jvm.internal.**

# Keep core Coroutines + sync + Android dispatcher used by cs347 & animevietsub,
# while unlocking kotlinx.coroutines.flow.** & channels.** for full R8 optimization
# (directly benefits Compose StateFlow / collectAsState on TV).
-keep class kotlinx.coroutines.* { *; }
-keep class kotlinx.coroutines.sync.* { *; }
-keep class kotlinx.coroutines.android.* { *; }

# Networking & HTML parsing directly linked by cs347 and animevietsub.
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class org.jsoup.** { *; }
-keep class org.jetbrains.annotations.** { *; }

# AndroidX UI classes linked by cs347 (Anime47Plugin -> AppCompatActivity,
# Anime47SettingsDialog -> DialogFragment, Anime47SettingsFragment ->
# PreferenceFragmentCompat / EditTextPreference / PreferenceCategory / Preference / RecyclerView).
-keep class androidx.preference.** { *; }
-keep class androidx.preference.R$* { *; }
-keep,includedescriptorclasses class androidx.appcompat.app.AppCompatActivity { *; }
-keep,includedescriptorclasses class androidx.fragment.app.Fragment { *; }
-keep,includedescriptorclasses class androidx.fragment.app.DialogFragment { *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentActivity { *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentManager { *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentTransaction { *; }
-keep,includedescriptorclasses class androidx.activity.ComponentActivity { *; }
-keep class androidx.recyclerview.widget.RecyclerView { *; }
-keep class androidx.recyclerview.widget.RecyclerView$* { *; }
-keep class androidx.lifecycle.Lifecycle { *; }
-keep class androidx.lifecycle.Lifecycle$* { *; }
-keep class androidx.lifecycle.LifecycleOwner { *; }
-keep class androidx.lifecycle.ViewModelStoreOwner { *; }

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
