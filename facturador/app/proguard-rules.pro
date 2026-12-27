# =============================================================================
# Facturador — R8 / ProGuard (release) — v2
# FASE 1: elimina keeps globales de librerias; conserva reglas funcionales especificas.
# FASE 2A: retirados keeps globales de ViewModel; pendiente estrechar keep de la app.
# =============================================================================

-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# -----------------------------------------------------------------------------
# App (se mantiene entera temporalmente; estrechar tras validar KSP/reflexion)
# -----------------------------------------------------------------------------
-keep class com.danielitocode.facturador.** { *; }
-keep interface com.danielitocode.facturador.** { *; }
-keepnames class com.danielitocode.facturador.**

# -----------------------------------------------------------------------------
# Kotlin / coroutines
# -----------------------------------------------------------------------------
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# -----------------------------------------------------------------------------
# Kotlinx Serialization (bloque oficial)
# -----------------------------------------------------------------------------
-dontnote kotlinx.serialization.**
-dontwarn kotlinx.serialization.internal.ClassValueReferences

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers public class **$$serializer {
    private ** descriptor;
}

# -----------------------------------------------------------------------------
# Room 3 (Impl generadas por KSP + constructor de la base de datos)
# -----------------------------------------------------------------------------
-keep class * extends androidx.room3.RoomDatabase { *; }
-keep class * implements androidx.room3.RoomDatabaseConstructor { *; }
-keep @androidx.room3.Entity class * { *; }
-keep @androidx.room3.Dao class * { *; }
-keep class **.*_Impl { *; }
-keep class **.*_Impl$* { *; }

# -----------------------------------------------------------------------------
# WorkManager — SyncWorker se instancia por nombre de clase
# -----------------------------------------------------------------------------
-keep class com.danielitocode.facturador.infrastructure.sync.SyncWorker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
}

# -----------------------------------------------------------------------------
# Ktor + Supabase (el motor HTTP se descubre con ServiceLoader)
# -----------------------------------------------------------------------------
-keep class * implements io.ktor.client.HttpClientEngineContainer { *; }
-keepclassmembers class io.ktor.** { volatile <fields>; }

# dontwarn PUNTUALES. No usar io.ktor.** ni io.github.jan.supabase.**: ocultan
# clases que faltan de verdad. Añade aqui solo lo que pida missing_rules.txt.
-dontwarn java.lang.management.**
-dontwarn org.slf4j.impl.StaticLoggerBinder

# -----------------------------------------------------------------------------
# Reglas especificas de integracion y compatibilidad
# -----------------------------------------------------------------------------
-keep class * implements org.koin.core.component.KoinComponent { *; }
-dontwarn okio.**

# Koin registra ViewModels mediante factories con referencias directas a clases.
# Lifecycle conserva constructores requeridos mediante sus consumer rules.

-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep class com.danielitocode.facturador.BuildConfig { *; }

# =============================================================================
# FASE 2B: estrechar keep de com.danielitocode.facturador.** tras validar
# modelos @Serializable, implementaciones Room/KSP y puntos de entrada dinamicos.
# =============================================================================
