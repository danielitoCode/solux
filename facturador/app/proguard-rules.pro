# =============================================================================
# Facturador — R8 / ProGuard (release)
# Crash al abrir suele ser: Room *_Impl, WorkManager Worker, serializers, Koin.
# =============================================================================

-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,*Annotation*
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes MetaData

# No eliminar código “no usado” de forma agresiva en libs con reflexión
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.slf4j.**
-dontwarn kotlinx.atomicfu.**

# -----------------------------------------------------------------------------
# App (todo el package: DI modules, VMs, entidades, DTOs)
# -----------------------------------------------------------------------------
-keep class com.danielitocode.facturador.** { *; }
-keep interface com.danielitocode.facturador.** { *; }
-keepclassmembers class com.danielitocode.facturador.** { *; }
-keepnames class com.danielitocode.facturador.**

# -----------------------------------------------------------------------------
# Kotlin / coroutines
# -----------------------------------------------------------------------------
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlin.Metadata { public <methods>; }
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-keepclassmembernames class kotlinx.** { volatile <fields>; }

# -----------------------------------------------------------------------------
# Kotlinx Serialization
# -----------------------------------------------------------------------------
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keep,includedescriptorclasses class com.danielitocode.facturador.**$$serializer { *; }
-keepclassmembers class com.danielitocode.facturador.** {
    *** Companion;
}
-keepclasseswithmembers class com.danielitocode.facturador.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep class kotlinx.serialization.** { *; }
-keepclassmembers class kotlinx.serialization.** { *; }
-keep class kotlinx.serialization.json.** { *; }

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$\w*Serializer {
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# -----------------------------------------------------------------------------
# Koin (+ KoinComponent en SyncWorker)
# -----------------------------------------------------------------------------
-keep class org.koin.** { *; }
-keep interface org.koin.** { *; }
-keep class * implements org.koin.core.component.KoinComponent { *; }
-dontwarn org.koin.**

# -----------------------------------------------------------------------------
# Room 3 — Impl generadas por KSP (Class.forName al abrir DB)
# -----------------------------------------------------------------------------
-keep class * extends androidx.room3.RoomDatabase { *; }
-keep @androidx.room3.Entity class * { *; }
-keep @androidx.room3.Dao class * { *; }
-keep class * extends androidx.room3.SharedSQLiteStatement { *; }
-keep class **.*_Impl { *; }
-keep class **.*_Impl$* { *; }
-dontwarn androidx.room3.paging.**

# -----------------------------------------------------------------------------
# WorkManager — instancia SyncWorker por nombre de clase
# -----------------------------------------------------------------------------
-keep class * extends androidx.work.Worker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
}
-keep class com.danielitocode.facturador.infrastructure.sync.SyncWorker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
    *;
}

# -----------------------------------------------------------------------------
# Supabase-kt + Ktor (+ ServiceLoader de engines)
# -----------------------------------------------------------------------------
-keep class io.github.jan.supabase.** { *; }
-keep class io.ktor.** { *; }
-keep class io.ktor.client.engine.okhttp.** { *; }
-keep class io.ktor.client.engine.android.** { *; }
-dontwarn io.ktor.**
-dontwarn io.github.jan.supabase.**

-keepnames class kotlinx.serialization.internal.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}

# ServiceLoader / META-INF services
-keep class * implements java.util.ServiceLoader
-keepnames class * implements java.util.Iterator

# -----------------------------------------------------------------------------
# Coil 3 / Lottie / OkHttp
# -----------------------------------------------------------------------------
-keep class coil3.** { *; }
-dontwarn coil3.**
-keep class com.airbnb.lottie.** { *; }
-dontwarn com.airbnb.lottie.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

# Recursos Lottie (raw)
-keepclassmembers class **.R$raw { public static <fields>; }
-keepclassmembers class **.R$drawable { public static <fields>; }

# -----------------------------------------------------------------------------
# Compose / lifecycle
# -----------------------------------------------------------------------------
-dontwarn androidx.compose.**
-keep class androidx.compose.runtime.** { *; }
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class * extends androidx.lifecycle.AndroidViewModel { *; }

# -----------------------------------------------------------------------------
# Parcelable / enums
# -----------------------------------------------------------------------------
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# BuildConfig
-keep class com.danielitocode.facturador.BuildConfig { *; }
