# Foonix ProGuard / R8 Keep Rules

# Keep native JNI bridge & all native callbacks
-keep class org.foonix.core.engine.FoonixNativeBridge {
    *;
}
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Keep Kotlinx Serialization models & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.foonix.**$$serializer { *; }
-keepclassmembers class org.foonix.** {
    *** Companion;
}
-keepclasseswithmembers class org.foonix.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room database entities, DAOs, and type converters
-keep @androidx.room.Entity class org.foonix.core.database.** { *; }
-keep @androidx.room.Dao interface org.foonix.core.database.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class org.foonix.core.database.DatabaseConverters { *; }

# Keep domain models serialized across JNI and Room
-keep class org.foonix.core.model.** { *; }
-keep class org.foonix.core.engine.PlannedConversionItem { *; }
-keep class org.foonix.core.engine.NativeConversionPayload { *; }

# Keep Media3 session and player reflection hooks
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.common.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**

# Keep Oboe / native classes if referenced
-keep class com.google.oboe.** { *; }
-dontwarn com.google.oboe.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
