# =============================================================================
# CloudStream R8 / ProGuard Rules (AGP 9 / R8 Full Mode)
# =============================================================================
# CloudStream dynamically loads externally compiled .cs3 plugins via
# PathClassLoader at runtime, and uses Jackson + Gson + kotlinx.serialization
# + kotlin-reflect for DataStore persistence, backups, APIs, and plugins.
# =============================================================================

# Preserve attributes required by Jackson, Gson, kotlinx.serialization,
# kotlin-reflect, TypeReference/TypeToken generic resolution, and crash traces.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations

# Keep native methods and their descriptor classes across all JNI libraries.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Keep Kotlin enums (values/valueOf used by Jackson, kotlinx.serialization, and reflection).
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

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

# Keep AndroidManifest <meta-data> classes not referenced directly in bytecode.
-keep class com.lagradost.cloudstream3.utils.CastOptionsProvider { *; }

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

# Zipline (QuickJS JNI).
-keep class app.cash.zipline.** { *; }

# =============================================================================
# Serialization: Jackson, Gson, kotlinx.serialization
# =============================================================================

# Jackson + jackson-module-kotlin (uses kotlin-reflect + TypeReference + annotations).
-keep class com.fasterxml.jackson.** { *; }
-keep class * extends com.fasterxml.jackson.core.type.TypeReference { *; }
-keep @com.fasterxml.jackson.annotation.JsonIgnoreProperties class * { *; }
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.* <fields>;
    @com.fasterxml.jackson.annotation.* <methods>;
}

# Gson (deprecated compatibility layer still used by plugins).
-keep class com.google.gson.** { *; }
-keep class * extends com.google.gson.reflect.TypeToken { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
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

# =============================================================================
# CloudStream Host & Plugin Binary ABI Contract (.cs3 dynamic plugins)
# =============================================================================
# Externally compiled .cs3 plugins link directly against these packages in the
# host APK via PathClassLoader using exact JVM class, method, and field names.
# Keeping these packages intact ensures zero NoClassDefFoundError /
# NoSuchMethodError / NoSuchFieldError while R8 shrinks & optimizes Compose
# (cloudstream4 / mihon), Media3, Coil, Ktor client, NewPipeExtractor,
# WorkManager, Navigation, ConstraintLayout, and unused resources.

-keep class !com.lagradost.cloudstream3.R, !com.lagradost.cloudstream3.R$*, com.lagradost.cloudstream3.** { *; }
-keep,includedescriptorclasses class com.lagradost.cloudstream3.plugins.** { *; }
-keep,includedescriptorclasses class com.lagradost.cloudstream3.network.** { *; }
-keep,includedescriptorclasses class !com.lagradost.api.R, !com.lagradost.api.R$*, com.lagradost.api.** { *; }
-keep,includedescriptorclasses class com.lagradost.nicehttp.** { *; }
-keep,includedescriptorclasses class com.lagradost.safefile.** { *; }

# Shared runtime libraries linked by .cs3 plugins (verified against cs347 & ecosystem).
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlinx.datetime.** { *; }
-keep class io.ktor.http.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class org.jsoup.** { *; }
-keep class com.fleeksoft.ksoup.** { *; }
# Exclude desktop-JVM-only JSR-223 ScriptEngineFactory (javax.script does not exist on Android).
-keep class !org.mozilla.javascript.engine.**, org.mozilla.javascript.** { *; }
-keep class me.xdrop.fuzzywuzzy.** { *; }
-keep class org.jetbrains.annotations.** { *; }

# AndroidX & Material UI classes (plus direct superclasses and descriptor types)
# commonly subclassed/instantiated by plugin settings and dialogs
# (e.g. Anime47Plugin -> AppCompatActivity, Anime47SettingsDialog -> DialogFragment,
# Anime47SettingsFragment -> PreferenceFragmentCompat / EditTextPreference /
# PreferenceCategory / Preference / RecyclerView, plus BottomSheet/Lifecycle/Material).
-keep class androidx.preference.** { *; }
-keep,includedescriptorclasses class androidx.appcompat.app.AppCompatActivity { *; }
-keep,includedescriptorclasses class androidx.appcompat.app.AppCompatDialog { *; }
-keep,includedescriptorclasses class androidx.appcompat.app.AppCompatDialogFragment { *; }
-keep,includedescriptorclasses class androidx.appcompat.app.AlertDialog { *; }
-keep,includedescriptorclasses class androidx.appcompat.app.AlertDialog$Builder { *; }
-keep class androidx.appcompat.widget.SwitchCompat { *; }
-keep class androidx.appcompat.widget.Toolbar { *; }
-keep class androidx.appcompat.widget.SearchView { *; }
-keep,includedescriptorclasses class androidx.fragment.app.Fragment { *; }
-keep,includedescriptorclasses class androidx.fragment.app.DialogFragment { *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentActivity { *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentManager { *; }
-keep,includedescriptorclasses class androidx.fragment.app.FragmentTransaction { *; }
-keep,includedescriptorclasses class androidx.activity.ComponentActivity { *; }
-keep class androidx.activity.OnBackPressedDispatcher { *; }
-keep class androidx.activity.OnBackPressedCallback { *; }
-keep class androidx.activity.result.ActivityResultLauncher { *; }
-keep class androidx.activity.result.ActivityResultCallback { *; }
-keep class androidx.activity.result.contract.ActivityResultContract { *; }
-keep class androidx.activity.result.contract.ActivityResultContracts** { *; }
-keep class androidx.core.content.ContextCompat { *; }
-keep class androidx.core.app.ActivityCompat { *; }
-keep class androidx.core.view.ViewCompat { *; }
-keep class androidx.core.widget.NestedScrollView { *; }
-keep class androidx.lifecycle.Lifecycle { *; }
-keep class androidx.lifecycle.Lifecycle$* { *; }
-keep class androidx.lifecycle.LifecycleOwner { *; }
-keep class androidx.lifecycle.LifecycleObserver { *; }
-keep class androidx.lifecycle.DefaultLifecycleObserver { *; }
-keep class androidx.lifecycle.LifecycleCoroutineScope { *; }
-keep class androidx.lifecycle.LifecycleOwnerKt { *; }
-keep class androidx.lifecycle.ViewModel { *; }
-keep class androidx.lifecycle.ViewModelProvider { *; }
-keep class androidx.lifecycle.ViewModelStoreOwner { *; }
-keep class androidx.lifecycle.LiveData { *; }
-keep class androidx.lifecycle.MutableLiveData { *; }
-keep class androidx.lifecycle.Observer { *; }
-keep class androidx.recyclerview.widget.RecyclerView { *; }
-keep class androidx.recyclerview.widget.RecyclerView$* { *; }
-keep class androidx.recyclerview.widget.LinearLayoutManager { *; }
-keep class androidx.recyclerview.widget.GridLayoutManager { *; }
-keep class androidx.recyclerview.widget.StaggeredGridLayoutManager { *; }
-keep,includedescriptorclasses class com.google.android.material.bottomsheet.BottomSheetDialogFragment { *; }
-keep,includedescriptorclasses class com.google.android.material.bottomsheet.BottomSheetDialog { *; }
-keep class com.google.android.material.bottomsheet.BottomSheetBehavior { *; }
-keep,includedescriptorclasses class com.google.android.material.dialog.MaterialAlertDialogBuilder { *; }
-keep class com.google.android.material.snackbar.Snackbar { *; }
-keep class com.google.android.material.textfield.TextInputLayout { *; }
-keep class com.google.android.material.textfield.TextInputEditText { *; }
-keep class com.google.android.material.button.MaterialButton { *; }
-keep class com.google.android.material.switchmaterial.SwitchMaterial { *; }
-keep class com.google.android.material.chip.Chip { *; }
-keep class com.google.android.material.chip.ChipGroup { *; }
-keep class com.google.android.material.tabs.TabLayout { *; }

# Keep AndroidX Preference R classes so Resource Shrinker retains preference
# layouts/styles/attrs inflated dynamically by plugin PreferenceFragmentCompat UIs.
-keep class androidx.preference.R$* { *; }

# Keep Compose/shared preferences & state classes serialized or reflected if any.
-keep @kotlinx.serialization.Serializable class com.lagradost.cloudstream4.** { *; }
-keep @kotlinx.serialization.Serializable class com.mihon.** { *; }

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
# Rhino references desktop-JVM-only javax.script & jdk.dynalink (unused in Android interpreted mode).
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn sun.misc.Unsafe
