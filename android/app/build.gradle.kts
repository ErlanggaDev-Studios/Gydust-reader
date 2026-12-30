import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val signingProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
    // Env dipakai workflow GitHub Actions.
    fun putEnv(key: String, env: String) {
        val value = System.getenv(env)?.trim().orEmpty()
        if (value.isNotEmpty() && !containsKey(key)) setProperty(key, value)
    }
    putEnv("storeFile", "READER_KEYSTORE_FILE")
    putEnv("storePassword", "READER_STORE_PASSWORD")
    putEnv("keyAlias", "READER_KEY_ALIAS")
    putEnv("keyPassword", "READER_KEY_PASSWORD")
}

val signingStoreFile = signingProperties.getProperty("storeFile")?.takeIf { it.isNotBlank() }
val signingFile = signingStoreFile?.let { rootProject.file(it) }

// Client secret OAuth Desktop (project Google Cloud "Gydust") untuk login cadangan lewat peramban.
// Tidak disimpan di repo: isi lewat env READER_GOOGLE_CLIENT_SECRET atau properti Gradle reader.googleClientSecret.
val googleClientSecret = ((project.findProperty("reader.googleClientSecret") as? String)
    ?: System.getenv("READER_GOOGLE_CLIENT_SECRET")
    ?: "").trim()

fun buildConfigString(value: String): String =
    "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

android {
    namespace = "id.gydust.reader"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.gydust.reader"
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "1.2.7"
        buildConfigField("String", "GOOGLE_CLIENT_SECRET", buildConfigString(googleClientSecret))
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (signingFile != null && signingFile.isFile) {
            create("release") {
                storeFile = signingFile
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = signingProperties.getProperty("keyAlias")
                keyPassword = signingProperties.getProperty("keyPassword")?.takeIf { it.isNotBlank() }
                    ?: signingProperties.getProperty("storePassword")
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("org.commonmark:commonmark:0.22.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
