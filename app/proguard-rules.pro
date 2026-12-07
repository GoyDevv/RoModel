-keep class com.logosforgestudios.rublend.nativebridge.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.logosforgestudios.rublend.engine.scene.** { *; }
-keep class com.logosforgestudios.rublend.engine.math.** { *; }
-keep class com.google.android.filament.** { *; }
-dontwarn com.google.android.filament.**
-dontwarn kotlin.annotations.jvm.**
