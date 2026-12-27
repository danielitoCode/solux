import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val localE2eProperties = Properties().apply {
    val file = rootProject.file("e2e.local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun prop(key: String, default: String = ""): String =
    (localProperties.getProperty(key) ?: default).replace("\"", "\\\"")

fun stagingValue(propertyKey: String, environmentKey: String): String? =
    localProperties.getProperty(propertyKey)?.takeIf { it.isNotBlank() }
        ?: System.getenv(environmentKey)?.takeIf { it.isNotBlank() }

// ---------------------------------------------------------------------------
// Versionado pre-1.0: 0.minor.patch  (empieza en 0.1.0)
// Cada tarea *Release* incrementa PATCH y VERSION_CODE y persiste en
// version.properties (raíz del módulo facturador).
// ---------------------------------------------------------------------------
val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.exists()) {
        versionPropsFile.inputStream().use { load(it) }
    }
}

fun versionProp(key: String, default: String): String =
    versionProps.getProperty(key) ?: default

var appVersionCode = versionProp("VERSION_CODE", "1").toInt()
var appVersionMajor = versionProp("VERSION_MAJOR", "0").toInt()
var appVersionMinor = versionProp("VERSION_MINOR", "1").toInt()
var appVersionPatch = versionProp("VERSION_PATCH", "0").toInt()

val isReleaseTask = gradle.startParameter.taskNames.any { name ->
    name.contains("Release", ignoreCase = true) &&
        (name.contains("assemble", ignoreCase = true) ||
            name.contains("bundle", ignoreCase = true) ||
            name.contains("install", ignoreCase = true) ||
            name.contains("publish", ignoreCase = true))
}

if (isReleaseTask) {
    appVersionPatch += 1
    appVersionCode += 1
    versionProps.setProperty("VERSION_CODE", appVersionCode.toString())
    versionProps.setProperty("VERSION_MAJOR", appVersionMajor.toString())
    versionProps.setProperty("VERSION_MINOR", appVersionMinor.toString())
    versionProps.setProperty("VERSION_PATCH", appVersionPatch.toString())
    versionPropsFile.writer().use { writer ->
        versionProps.store(
            writer,
            "Auto-bumped by release task — pre-1.0 scheme 0.minor.patch"
        )
    }
    logger.lifecycle(
        "Release version bump → ${appVersionMajor}.${appVersionMinor}.${appVersionPatch} (code $appVersionCode)"
    )
}

val appVersionName = "$appVersionMajor.$appVersionMinor.$appVersionPatch"

configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" &&
            requested.name.startsWith("kotlin-stdlib")
        ) {
            useVersion(libs.versions.kotlin.get())
            because("Alinear stdlib con Kotlin Gradle Plugin ${libs.versions.kotlin.get()}")
        }
    }
}

android {
    sourceSets.getByName("androidTest").assets.srcDir("$rootDir/../e2e/contracts")

    namespace = "com.danielitocode.facturador"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.danielitocode.facturador"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Allows local staging runs without long -P arguments. Environment variables
        // take precedence over local.properties; absent values keep regular tests skippable.
        val stagingInstrumentationArgs = mapOf(
            "supabase_url" to stagingValue("SUPABASE_STAGING_URL", "SUPABASE_STAGING_URL"),
            "supabase_anon_key" to stagingValue("SUPABASE_STAGING_ANON_KEY", "SUPABASE_STAGING_ANON_KEY"),
            "staging_project_ref" to stagingValue("SUPABASE_STAGING_PROJECT_REF", "SUPABASE_STAGING_PROJECT_REF"),
            "admin_email" to stagingValue("SUPABASE_STAGING_ADMIN_EMAIL", "SUPABASE_STAGING_ADMIN_EMAIL"),
            "admin_password" to stagingValue("SUPABASE_STAGING_ADMIN_PASSWORD", "SUPABASE_STAGING_ADMIN_PASSWORD"),
            "engineer_email" to stagingValue("SUPABASE_STAGING_ENGINEER_EMAIL", "SUPABASE_STAGING_ENGINEER_EMAIL"),
            "engineer_password" to stagingValue("SUPABASE_STAGING_ENGINEER_PASSWORD", "SUPABASE_STAGING_ENGINEER_PASSWORD"),
            "reservation_id" to stagingValue("SUPABASE_STAGING_RESERVATION_ID", "SUPABASE_STAGING_RESERVATION_ID"),
            "lease_engineer_email" to stagingValue("SUPABASE_STAGING_LEASE_ENGINEER_EMAIL", "SUPABASE_STAGING_LEASE_ENGINEER_EMAIL"),
            "lease_engineer_password" to stagingValue("SUPABASE_STAGING_LEASE_ENGINEER_PASSWORD", "SUPABASE_STAGING_LEASE_ENGINEER_PASSWORD")
        )
        stagingInstrumentationArgs.forEach { (key, value) ->
            if (!value.isNullOrBlank()) {
                testInstrumentationRunnerArguments[key] = value
            }
        }

        val localE2eInstrumentationArgs = mapOf(
            "e2e_supabase_url" to System.getenv("E2E_SUPABASE_URL"),
            "e2e_anon_key" to System.getenv("E2E_SUPABASE_ANON_KEY"),
            "e2e_admin_email" to localE2eProperties.getProperty("e2e_admin_email"),
            "e2e_admin_password" to localE2eProperties.getProperty("e2e_admin_password"),
            "e2e_engineer_email" to localE2eProperties.getProperty("e2e_engineer_email"),
            "e2e_engineer_password" to localE2eProperties.getProperty("e2e_engineer_password"),
            "e2e_operator_email" to localE2eProperties.getProperty("e2e_operator_email"),
            "e2e_operator_password" to localE2eProperties.getProperty("e2e_operator_password"),
            "e2e_consumable_product_id" to localE2eProperties.getProperty("e2e_consumable_product_id")
        )
        localE2eInstrumentationArgs.forEach { (key, value) ->
            if (!value.isNullOrBlank()) {
                testInstrumentationRunnerArguments[key] = value
            }
        }

        buildConfigField("String", "SUPABASE_URL", "\"${prop("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${prop("SUPABASE_ANON_KEY")}\"")
        buildConfigField("String", "OFFLINE_LEASE_PUBLIC_KEY", "\"${prop("OFFLINE_LEASE_PUBLIC_KEY")}\"")
        buildConfigField("String", "OFFLINE_LEASE_PUBLIC_KEY_ID", "\"${prop("OFFLINE_LEASE_PUBLIC_KEY_ID", "solux-lease-1")}\"")
        buildConfigField("String", "CLOUDINARY_CLOUD_NAME", "\"${prop("CLOUDINARY_CLOUD_NAME")}\"")
        buildConfigField("String", "CLOUDINARY_UPLOAD_PRESET", "\"${prop("CLOUDINARY_UPLOAD_PRESET")}\"")
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.animation.core)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation(libs.androidx.material3)

    implementation(libs.navigation3.ui)
    implementation(libs.material3.adaptive)
    implementation(libs.material3.adaptive.layout)
    implementation(libs.material3.adaptive.navigation)
    implementation(libs.material3.adaptive.navigation3)

    implementation(libs.compose.material.icons.extended)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.room3.runtime)
    ksp(libs.room3.compiler)

    implementation(libs.work.runtime.ktx)

    implementation(libs.datastore.preferences.core)
    implementation(libs.datastore.preferences)

    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation("io.insert-koin:koin-androidx-compose:4.2.2")

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.lottie.animation)

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.realtime)
    implementation("org.bouncycastle:bcprov-jdk18on:1.84")
    implementation(libs.ktor.client.android)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

room3 {
    schemaDirectory("$projectDir/schemas")
}
