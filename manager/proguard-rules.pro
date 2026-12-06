-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
	public static void check*(...);
	public static void throw*(...);
}

-assumenosideeffects class java.util.Objects{
    ** requireNonNull(...);
}

-keepnames class moe.shizuku.api.BinderContainer

# Missing class android.app.IProcessObserver$Stub
# Missing class android.app.IUidObserver$Stub
-keepclassmembers class rikka.hidden.compat.adapter.ProcessObserverAdapter {
    <methods>;
}

-keepclassmembers class rikka.hidden.compat.adapter.UidObserverAdapter {
    <methods>;
}

# Entrance of Shizuku service
-keep class rikka.shizuku.server.ShizukuService {
    public static void main(java.lang.String[]);
}

# Entrance of user service starter
-keep class moe.shizuku.starter.ServiceStarter {
    public static void main(java.lang.String[]);
}

# Entrance of shell
-keep class moe.shizuku.manager.shell.Shell {
    public static void main(java.lang.String[], java.lang.String, android.os.IBinder, android.os.Handler);
}

# AndroidX Window uses optional platform/OEM extension APIs through reflection.
-dontwarn androidx.window.extensions.**
-dontwarn androidx.window.sidecar.**

-assumenosideeffects class android.util.Log {
    public static *** d(...);
}

-assumenosideeffects class moe.shizuku.manager.utils.Logger {
    public *** d(...);
}

#noinspection ShrinkerUnresolvedReference
-assumenosideeffects class rikka.shizuku.server.util.Logger {
    public *** d(...);
}

-allowaccessmodification
-repackageclasses rikka.shizuku
-keep interface android.util.AttributeSet { *; }
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep JavascriptInterface methods for WebView
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# AndroidX WorkManager, Room, and App Startup
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class androidx.work.impl.** { *; }
-dontwarn androidx.work.impl.**
-keep class * extends androidx.startup.Initializer { *; }
-keep class androidx.work.WorkManagerInitializer { *; }

# Jetpack Compose runtime, foundation, and UI
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**


# Additional rules for stability
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }

-keep class com.google.gson.** { *; }
-keep class org.json.** { *; }

# Crash reporting
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Coil
-keep class coil.** { *; }
-dontwarn coil.**

# Material Kolor
-keep class com.materialkolor.** { *; }
-dontwarn com.materialkolor.**

# Ensure native methods not stripped
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep Dhizuku API
-keep class com.rosan.dhizuku.** { *; }
-dontwarn com.rosan.dhizuku.**

# Keep Shizuku API classes
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.api.** { *; }
# Allow optional transitive classes from embedded modules (e.g., :dolphy Ktor/Netty)
-ignorewarnings
