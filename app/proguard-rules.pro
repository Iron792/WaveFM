# WaveFM R8 Full Mode / ProGuard optimization rules
#
# Media3 ships its own consumer ProGuard rules inside its AARs.
# Avoid blanket `-keep class androidx.media3.*.** { *; }` rules so R8 Full Mode
# can aggressively tree-shake unused video, subtitle, DRM, DASH, and RTSP code.

# Keep manifest entry points
-keep class com.ironic7.wavefm.audio.WaveFmPlaybackService { *; }
-keep class com.ironic7.wavefm.MainActivity { *; }

# Keep Media3 HLS MediaSource factory constructor invoked reflectively by DefaultMediaSourceFactory
-keepclassmembers class androidx.media3.exoplayer.hls.HlsMediaSource$Factory {
    public <init>(androidx.media3.datasource.DataSource$Factory);
}
-keepclassmembers class * implements androidx.media3.common.Player$Listener {
    *;
}
-dontwarn androidx.media3.**

# Kotlin Coroutines service loader names
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Strip verbose debug/info logging in release builds for smaller DEX and faster startup
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
