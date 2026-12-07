-keep class com.logosforgestudios.rublend.nativebridge.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.logosforgestudios.rublend.engine.scene.** { *; }
-keep class com.logosforgestudios.rublend.engine.math.** { *; }
-dontwarn kotlin.annotations.jvm.**
