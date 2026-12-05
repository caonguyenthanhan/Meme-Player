# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# ---------------------------------------------------------------------------
# Gson
#
# Gson reads generic type info from the class file at runtime. R8 strips that by
# default, which breaks every `object : TypeToken<List<X>>() {}` in this app and
# does so SILENTLY - fromJson returns empty/garbage instead of throwing. The
# -keepattributes and TypeToken rules below are what prevent that; they are not
# optional just because the build succeeds without them.
# ---------------------------------------------------------------------------
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses
-dontwarn sun.misc.**

# Required for R8 3.0+ (AGP 8.x ships R8 8.x) to keep TypeToken generics intact.
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

-keep class * extends com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Every type this app serializes with Gson. Losing any of these means silent
# data loss for the user (watch position, playlists, subtitle styling).
-keep class com.example.memeplayer.PlaybackHistory { *; }
-keep class com.example.memeplayer.SubtitleSettings { *; }
-keep class com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry { *; }
-keep class com.example.memeplayer.core_lib.streaming.StreamHistoryEntry { *; }
-keep class com.example.memeplayer.core_lib.preview.PlayerPreviewConfig { *; }
-keep class com.example.memeplayer.DefaultSubtitlePreferencesService$DefaultSubtitleSettings { *; }
-keep class com.example.memeplayer.moment.SavedMoment { *; }
-keep class com.example.memeplayer.core_lib.playlist.PlaylistBackupPayload { *; }
-keep class com.example.memeplayer.models.Playlist { *; }
-keep class com.example.memeplayer.models.PlaylistItem { *; }