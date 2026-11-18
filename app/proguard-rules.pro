# Keep debug line numbers for clear crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room entities, DAOs, database classes, and compiled implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers class com.vgm.player.data.local.** { *; }
-dontwarn androidx.room.**

# Media3 / ExoPlayer / PlaybackService & media session controller binding
-keep class com.vgm.player.player.PlaybackService { *; }
-keep class androidx.media3.** { *; }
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

# Palette & Coil
-keep class androidx.palette.graphics.Palette$* { *; }
-dontwarn coil.**

# Compose & Core SplashScreen
-keep class androidx.core.splashscreen.** { *; }
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
