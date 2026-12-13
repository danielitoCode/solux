# =============================================================================
# Facturador (Solux operativa) — reglas R8 / ProGuard
# Minify + obfuscate + shrinkResources sin romper Supabase, Room, Koin, etc.
# =============================================================================

# --- General Kotlin / Android ---
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# --- Kotlinx Serialization (DTOs @Serializable) ---
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.danielitocode.facturador.**$$serializer {
    *** INSTANCE;
}
-keepclassmembers class com.danielitocode.facturador.** {
    *** Companion;
}
-keepclasseswithmembers class com.danielitocode.facturador.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.danielitocode.facturador.** { *; }

# --- App package (ViewModels, DI modules, navigation keys) ---
-keep class com.danielitocode.facturador.FacturadorApp { *; }
-keep class com.danielitocode.facturador.MainActivity { *; }
-keep class * extends androidx.lifecycle.ViewModel { *; }
-keep class * extends androidx.lifecycle.AndroidViewModel { *; }

# --- Koin ---
-keep class org.koin.** { *; }
-keep class kotlin.Metadata { *; }
-keepclassmembers class * {
    @org.koin.core.annotation.* <methods>;
}
-dontwarn org.koin.**

# --- Room 3 ---
-keep class * extends androidx.room3.RoomDatabase { *; }
-keep @androidx.room3.Entity class * { *; }
-keep @androidx.room3.Dao class * { *; }
-dontwarn androidx.room3.paging.**

# --- WorkManager ---
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
}

# --- Supabase-kt + Ktor ---
-keep class io.github.jan.supabase.** { *; }
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-dontwarn io.github.jan.supabase.**
-dontwarn org.slf4j.**
-dontwarn kotlinx.atomicfu.**

# Reflection / serializers usados por clientes HTTP
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}

# --- Coil 3 ---
-keep class coil3.** { *; }
-dontwarn coil3.**

# --- Lottie ---
-keep class com.airbnb.lottie.** { *; }
-dontwarn com.airbnb.lottie.**

# --- OkHttp / Okio (transitivo Coil / Ktor) ---
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }

# --- Compose / Material (evitar strip de clases usadas por reflection rara) ---
-dontwarn androidx.compose.**
-keep class androidx.compose.runtime.** { *; }

# --- Enums de dominio (status, layout, etc.) ---
-keepclassmembers enum com.danielitocode.facturador.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# --- Parcelable / Serializable por si alguna key de Nav se serializa ---
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# --- BuildConfig ---
-keep class com.danielitocode.facturador.BuildConfig { *; }
