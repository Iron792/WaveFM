# WaveFM R8 / ProGuard optimization rules

# Keep MediaSessionService entry point and audio engine classes referenced via manifest/reflection
-keep class com.ironic7.wavefm.audio.WaveFmPlaybackService { *; }
-keep class com.ironic7.wavefm.MainActivity { *; }

# Keep Media3 ExoPlayer, Session, HLS, Extractors, and DataSources instantiated via reflection
-keep class androidx.media3.common.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.datasource.** { *; }
-keep class androidx.media3.extractor.** { *; }
-keepclassmembers class * implements androidx.media3.common.Player$Listener { *; }
-dontwarn androidx.media3.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Strip verbose debug logging in release builds for smaller APK and faster startup
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
