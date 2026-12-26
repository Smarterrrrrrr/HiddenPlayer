# Project specific ProGuard / R8 rules for HiddenPlayer release builds.

# view_feed_player.xml inflates PlayerView by class name; keep it (and its constructors)
# so resource shrinker / R8 cannot strip or rename it.
-keep class androidx.media3.ui.PlayerView { *; }

# Keep line numbers for readable crash stack traces while still obfuscating names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
