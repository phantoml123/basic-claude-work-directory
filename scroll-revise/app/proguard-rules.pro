# The on-device AI engine's JNI bridge finds these by name: keep them exactly as they are.
-keep class com.scrollrevise.app.ai.LlamaNative { *; }
-keep class com.scrollrevise.app.ai.LlamaNative$TextListener { *; }
-keep class * implements com.scrollrevise.app.ai.LlamaNative$TextListener { *; }

# The 3D engine (Filament) also calls into its Java classes from native code.
-keep class com.google.android.filament.** { *; }
-dontwarn com.google.android.filament.**
