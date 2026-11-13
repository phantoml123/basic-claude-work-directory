# The on-device AI runtime (LiteRT-LM) is called from native code through JNI, so keep its classes
# and members exactly as they are.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.gson.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# The 3D engine (Filament) also calls into its Java classes from native code.
-keep class com.google.android.filament.** { *; }
-dontwarn com.google.android.filament.**
