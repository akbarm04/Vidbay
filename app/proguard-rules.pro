# Vidbay R8 / ProGuard rules
# Media3 and Room ship consumer ProGuard rules in their AARs.
# Keep minimal defensive rules while allowing full R8 shrinking & obfuscation.

-keep class com.vidbay.player.data.local.db.** { *; }

# Keep Media3 custom views inflated via AndroidView
-keep class androidx.media3.ui.PlayerView { *; }
-keep class androidx.media3.ui.SubtitleView { *; }
-keep class androidx.media3.ui.AspectRatioFrameLayout { *; }

# Remove debug/verbose Android Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
