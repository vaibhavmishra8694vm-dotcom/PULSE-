# Keep debug line numbers for clear crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip verbose, debug, and info log calls in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Room entities, DAOs, database classes, and compiled implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers class com.pulse.player.data.local.** { *; }
-dontwarn androidx.room.**

# Playback services (Media3 relies on its own bundled consumer ProGuard rules)
-keep class com.pulse.player.player.PlaybackService { *; }
-keep class com.pulse.player.player.VideoBackgroundPlaybackService { *; }
-keep class com.pulse.player.player.VlcBackgroundPlaybackService { *; }
-dontwarn androidx.media3.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.debug.**

# DataStore Preferences
-keepclassmembers class androidx.datastore.preferences.protobuf.** { *; }
-dontwarn androidx.datastore.**

# Palette & Coil 3 (including VideoFrameDecoder)
-keep class androidx.palette.graphics.Palette$* { *; }
-keep class coil3.video.VideoFrameDecoder** { *; }
-keep class coil3.fetch.** { *; }
-dontwarn coil3.**

# Compose, Core SplashScreen & ProfileInstaller
-keep class androidx.core.splashscreen.** { *; }
-keep class androidx.profileinstaller.** { *; }
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# libVLC (JNI native bindings, MediaPlayer callbacks, and VLCVideoLayout)
-keep class org.videolan.libvlc.** { *; }
-keep interface org.videolan.libvlc.** { *; }
-keepclassmembers class org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**
