# 3D Story Studio — R8 / ProGuard Rules

# Preserve line numbers for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve Kotlin metadata required by Moshi KotlinJsonAdapterFactory reflection
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod
-keep class kotlin.Metadata { *; }

# Keep launcher activity referenced in AndroidManifest.xml
-keep class com.aistudio.storystudio3d.kxmpzq.StoryStudioActivity { *; }

# Keep all serialized studio data models and enums intact for Moshi JSON persistence & backups
-keep class com.example.model.** { *; }
-keepclassmembers enum com.example.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Room database, entities, and generated implementations
-keep class com.example.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Moshi Kotlin reflection adapter safety
-keep class com.squareup.moshi.** { *; }
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}
-dontwarn kotlin.reflect.jvm.internal.**
