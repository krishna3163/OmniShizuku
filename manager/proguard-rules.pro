# ==============================================================================
# OmniShizuku - Optimized R8/ProGuard Configuration
# ==============================================================================
# Targeted rules for maximum code shrinking while preserving functionality
# ==============================================================================

# ------------------------------------------------------------------------------
# R8 Optimization Flags
# ------------------------------------------------------------------------------
# Enable aggressive optimizations: method inlining, class merging, etc.
-optimizations !code/simplification/arithmetic,!code/simplification/cast,!field/*,!class/merging/*
-optimizationpasses 5
-allowaccessmodification
-mergeinterfacesaggressively
-overloadaggressively
-repackageclasses ''

# Keep source file info for debugging (minimal)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ------------------------------------------------------------------------------
# Core Android/Kotlin Preservation
# ------------------------------------------------------------------------------
# Parcelable support
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Native methods
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Kotlin intrinsics - assume no side effects for check/throw
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void check*(...);
    public static void throw*(...);
}

-assumenosideeffects class java.util.Objects {
    ** requireNonNull(...);
}

# Logging removal (debug builds keep, release strips)
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
}
-assumenosideeffects class moe.shizuku.manager.utils.Logger {
    public *** d(...);
    public *** v(...);
}
-assumenosideeffects class rikka.shizuku.server.util.Logger {
    public *** d(...);
    public *** v(...);
}

# ------------------------------------------------------------------------------
# Entry Points (must keep names for system/Shell invocation)
# ------------------------------------------------------------------------------
-keep class rikka.shizuku.server.ShizukuService {
    public static void main(java.lang.String[]);
}
-keep class moe.shizuku.starter.ServiceStarter {
    public static void main(java.lang.String[]);
}
-keep class moe.shizuku.manager.shell.Shell {
    public static void main(java.lang.String[], java.lang.String, android.os.IBinder, android.os.Handler);
}

# ------------------------------------------------------------------------------
# Reflection/Serialization Preservation
# ------------------------------------------------------------------------------
# Android's enum reflection calls the generated values() method by name. Keep both synthetic
# entry points so optimized release builds do not crash when a framework or library reflects
# over an enum (Class.getEnumConstants()).
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep names for classes accessed via reflection (BinderContainer, Plugin contracts)
-keepnames class moe.shizuku.api.BinderContainer
-keepnames class moe.shizuku.manager.contract.** { *; }

# Hidden API compat adapters - keep members for reflection
-keepclassmembers class rikka.hidden.compat.adapter.ProcessObserverAdapter {
    <methods>;
}
-keepclassmembers class rikka.hidden.compat.adapter.UidObserverAdapter {
    <methods>;
}

# AndroidX Window - optional extensions accessed via reflection
-dontwarn androidx.window.extensions.**
-dontwarn androidx.window.sidecar.**

# JavascriptInterface for WebView
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# AttributeSet for XML inflation
-keep interface android.util.AttributeSet { *; }

# ------------------------------------------------------------------------------
# Serialization (Kotlinx Serialization, Gson, JSON)
# ------------------------------------------------------------------------------
# Allow obfuscation but keep class/member names for serialization
-keep,allowobfuscation class * implements kotlinx.serialization.KSerializer { *; }
-keep,allowobfuscation class * implements kotlinx.serialization.DeserializationStrategy { *; }
-keep,allowobfuscation class * implements kotlinx.serialization.SerializationStrategy { *; }
-keep,allowobfuscation @kotlinx.serialization.Serializable class * { *; }
-keep,allowobfuscation class * {
    @kotlinx.serialization.Transient <fields>;
}

# Gson - keep names for JSON serialization
-keep,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep,allowobfuscation class * {
    @com.google.gson.annotations.Expose <fields>;
}
# Keep org.json for compatibility
-keep,allowobfuscation class org.json.** { *; }

# ------------------------------------------------------------------------------
# Room Database
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase {
    <init>(...);
}
# Keep DAOs and entities - allow obfuscation
-keep,allowobfuscation @androidx.room.Dao interface * { *; }
-keep,allowobfuscation @androidx.room.Entity class * { *; }
-keep,allowobfuscation @androidx.room.Database class * { *; }

# ------------------------------------------------------------------------------
# WorkManager & App Startup
# ------------------------------------------------------------------------------
-keep,allowobfuscation class * extends androidx.work.Worker { *; }
-keep,allowobfuscation class * extends androidx.work.ListenableWorker { *; }
-keep class * extends androidx.startup.Initializer { *; }
-keep class androidx.work.WorkManagerInitializer { *; }
# WorkManager impl - keep minimal
-keep class androidx.work.impl.WorkManagerImpl { *; }
-keep class androidx.work.impl.utils.PackageManagerHelper { *; }
-dontwarn androidx.work.impl.**

# ------------------------------------------------------------------------------
# OkHttp / Okio - Targeted keeps
# ------------------------------------------------------------------------------
# Only keep what's accessed via reflection or serialization
-keep,allowobfuscation class okhttp3.OkHttpClient { *; }
-keep,allowobfuscation class okhttp3.Request { *; }
-keep,allowobfuscation class okhttp3.Response { *; }
-keep,allowobfuscation class okhttp3.Call { *; }
-keep,allowobfuscation class okhttp3.Callback { *; }
-keep,allowobfuscation class okhttp3.Interceptor { *; }
-keep,allowobfuscation class okhttp3.Headers { *; }
-keep,allowobfuscation class okhttp3.MediaType { *; }
-keep,allowobfuscation class okhttp3.RequestBody { *; }
-keep,allowobfuscation class okhttp3.ResponseBody { *; }
-keep,allowobfuscation class okhttp3.HttpUrl { *; }
-keep,allowobfuscation class okio.BufferedSource { *; }
-keep,allowobfuscation class okio.BufferedSink { *; }
-keep,allowobfuscation class okio.ByteString { *; }
-dontwarn okhttp3.internal.**
-dontwarn okio.**

# ------------------------------------------------------------------------------
# Coil Image Loading - Targeted
# ------------------------------------------------------------------------------
-keep,allowobfuscation class coil.ImageLoader { *; }
-keep,allowobfuscation class coil.request.ImageRequest { *; }
-keep,allowobfuscation class coil.request.ImageRequestBuilder { *; }
-keep,allowobfuscation class coil.fetch.Fetcher { *; }
-keep,allowobfuscation class coil.decode.Decoder { *; }
-keep,allowobfuscation class coil.transform.Transformation { *; }
-keep,allowobfuscation class coil.memory.MemoryCache { *; }
-keep,allowobfuscation class coil.disk.DiskCache { *; }
-keep,allowobfuscation class coil.network.NetworkFetcher { *; }
-dontwarn coil.**

# ------------------------------------------------------------------------------
# Material Kolor - Targeted
# ------------------------------------------------------------------------------
-keep,allowobfuscation class com.materialkolor.MaterialKolor { *; }
-keep,allowobfuscation class com.materialkolor.ColorPalette { *; }
-keep,allowobfuscation class com.materialkolor.TonalPalette { *; }
-dontwarn com.materialkolor.**

# ------------------------------------------------------------------------------
# Google Play Services (optional, used by database)
# ------------------------------------------------------------------------------
-keep,allowobfuscation class com.google.android.gms.tasks.** { *; }
-keep,allowobfuscation class com.google.android.gms.common.api.** { *; }
-dontwarn com.google.android.gms.**

# ------------------------------------------------------------------------------
# Dhizuku API
# ------------------------------------------------------------------------------
-keep,allowobfuscation class com.rosan.dhizuku.** { *; }
-dontwarn com.rosan.dhizuku.**

# ------------------------------------------------------------------------------
# Shizuku API - Keep public API surface for plugin compatibility
# ------------------------------------------------------------------------------
# Keep only public API classes, allow obfuscation of internals
-keep,allowobfuscation class rikka.shizuku.Shizuku { *; }
-keep,allowobfuscation class rikka.shizuku.ShizukuService { *; }
-keep,allowobfuscation class rikka.shizuku.Permission { *; }
-keep,allowobfuscation class rikka.shizuku.ShizukuManager { *; }
-keep,allowobfuscation class rikka.shizuku.SystemServerHelper { *; }
-keep,allowobfuscation class rikka.shizuku.server.** { *; }
# moe.shizuku.api - public API for plugins
-keep,allowobfuscation class moe.shizuku.api.** { *; }

# ------------------------------------------------------------------------------
# Plugin System - OmniPluginContract (critical for plugin discovery)
# ------------------------------------------------------------------------------
-keep,allowobfuscation class moe.shizuku.manager.contract.OmniPluginContract { *; }
-keep,allowobfuscation class moe.shizuku.manager.feature.plugin.** { *; }
-keep,allowobfuscation class moe.shizuku.manager.ui.screen.LabsScreen { *; }
-keep,allowobfuscation class moe.shizuku.manager.ui.screen.LabsStoreScreen { *; }
-keep,allowobfuscation class moe.shizuku.manager.ui.screen.LabsPluginHubDialog { *; }
-keep,allowobfuscation class moe.shizuku.manager.ui.screen.PluginSafetyAuditDialog { *; }
-keep,allowobfuscation class moe.shizuku.manager.ui.screen.PluginAntivirusDialog { *; }

# ------------------------------------------------------------------------------
# AndroidX Compose - Minimal targeted keeps (R8 handles most)
# ------------------------------------------------------------------------------
# Only keep Compose runtime internals that use reflection
-keep,allowobfuscation class androidx.compose.runtime.** { *; }
-keep,allowobfuscation class androidx.compose.ui.node.** { *; }
-keep,allowobfuscation class androidx.compose.ui.input.** { *; }
-dontwarn androidx.compose.**

# ------------------------------------------------------------------------------
# Ktor/Netty (from :dolphy) - Suppress warnings for transitive deps
# ------------------------------------------------------------------------------
-dontwarn io.ktor.**
-dontwarn io.netty.**

# ------------------------------------------------------------------------------
# ARSCLib / APKSig / Island SDK / GlitchTip (Sentry Android)
# ------------------------------------------------------------------------------
-dontwarn io.github.reandroid.arsc.**
-dontwarn com.android.tools.build.apksig.**
-dontwarn moe.shizuku.manager.install.**
-dontwarn io.sentry.**

# Allow optional transitive classes from embedded modules
-ignorewarnings

# ------------------------------------------------------------------------------
# Wallpaper APIs (io.github.you-apps:wallpaper-apis) & Retrofit/Ksoup
# ------------------------------------------------------------------------------
-keep class net.youapps.wallpaper_apis.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn com.fleeksoft.ksoup.**
-dontwarn org.slf4j.**

# ------------------------------------------------------------------------------
# LiteRT-LM (JNI FindClass lookups in liblitertlm_jni.so)
# ------------------------------------------------------------------------------
-keep class com.google.ai.edge.litertlm.** { *; }

# ------------------------------------------------------------------------------
# Kotlinx Coroutines Main Dispatcher (ServiceLoader / FastServiceLoader safety)
# ------------------------------------------------------------------------------
-keep class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class kotlinx.coroutines.CoroutineExceptionHandler { *; }
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler { *; }
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory { *; }
-keep class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Embedded Dolphy host initializer (invoked via reflection to support -PexcludeDolphy=true Lite builds)
-dontwarn com.droid.dolphy.**
-keep class com.droid.dolphy.DolphyHostInit { *; }
