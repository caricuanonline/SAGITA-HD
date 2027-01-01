# =============================================================================
# SAGITA V3.1 — R8 / ProGuard Release Hardening Rules
# Application ID : com.aistudio.sagita.krmvpx (namespace: com.example)
# Copyright @ Eric Rahman Januar, S.Kep., Ners
# =============================================================================

# Preserve line numbers, source file names (obfuscated safely), generics, and
# annotations so Crashlytics / Play Console stack traces can be deobfuscated
# using the versioned mapping.txt archive.
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
-renamesourcefileattribute SAGITA

# Keep @Keep annotated classes & members (AndroidX & Firebase)
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <fields>;
}
-keepclasseswithmembers class * {
    @androidx.annotation.Keep <methods>;
}

# SAGITA Canonical Domain Models & Enums (7 Firestore collections + ZIP exporter)
-keep class com.example.domain.model.** { *; }
-keepclassmembers enum com.example.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Room Offline Queue (pending_writes) — preserve Entity, DAO, Database & KSP _Impl
-keep class com.example.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Firebase Firestore & Auth (prevent stripping reflection/serializer fields)
-keepattributes Exceptions
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.auth.** { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}

# Jetpack Credential Manager & Google Identity Services (Google Sign-In)
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.android.gms.**

# Kotlin Coroutines & Metadata (required by Compose / Lifecycle / Room)
-keep class kotlin.Metadata { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
