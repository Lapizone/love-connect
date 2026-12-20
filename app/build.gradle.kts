import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun localProp(key: String, default: String = ""): String =
    (localProps.getProperty(key) ?: System.getenv(key.uppercase().replace('.', '_')) ?: default)
        .trim()
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

// Apply google-services plugin automatically whenever app/google-services.json is present
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.loveconnect.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.loveconnect.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "1.0.13"

        buildConfigField("String", "GITHUB_UPDATES_REPO", "\"${localProp("loveconnect.githubUpdatesRepo", "Lapizone/love-connect")}\"")
        buildConfigField("String", "PUSH_RELAY_BASE_URL", "\"${localProp("loveconnect.pushRelayUrl", "")}\"")
        buildConfigField("String", "KLIPY_API_KEY", "\"${localProp("loveconnect.klipyApiKey", "")}\"")
        buildConfigField("String", "GIPHY_API_KEY", "\"${localProp("loveconnect.giphyApiKey", "")}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Pass -PphoneAbiOnly=true to produce a slim ~45 MB arm64-v8a APK for real Android phones
        if (project.findProperty("phoneAbiOnly")?.toString()?.toBoolean() == true) {
            ndk {
                abiFilters += "arm64-v8a"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:crypto"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)
    annotationProcessor(libs.kotlin.metadata.jvm)
    implementation(libs.androidx.hilt.navigation.compose)

    // Auth & Google Sign-In
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.identity.googleid)
    implementation(libs.play.services.auth)

    // QR Code Generation & Live CameraX + ML Kit Scanner
    implementation(libs.zxing.core)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.camerax.video)
    implementation(libs.mlkit.barcode.scanning)

    // Vault Biometrics & In-RAM Encrypted Video Player
    implementation(libs.androidx.biometric)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.gif)

    // Free Vector Maps (MapLibre + OpenFreeMap)
    implementation(libs.maplibre.android)
    implementation(libs.play.services.location)

    // Home Screen Glance Widgets & Background Alarms/Work
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.work.runtime)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
