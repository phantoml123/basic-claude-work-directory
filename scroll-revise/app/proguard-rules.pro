# The on-device AI runtime (LiteRT-LM) is called from native code through JNI, so keep its classes
# and members exactly as they are.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.gson.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
