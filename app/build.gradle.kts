plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// CI passes the GitHub Actions run number so every build installs over the previous one.
// The Play Store release workflow passes its own NUDGE_VERSION_CODE (docs/PLAY_STORE.md).
val buildNumber: Int = System.getenv("NUDGE_VERSION_CODE")?.toIntOrNull()
    ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
    ?: 1

// Private release key, only in CI secrets (never committed). Absent = release builds unsigned.
val releaseKeystore: String? = System.getenv("NUDGE_RELEASE_KEYSTORE")?.takeIf { it.isNotBlank() }

// Address of latest.json for in-app updates (docs/RELEASES.md). Empty = updater hidden.
// Override with -Pnudge.updateUrl=... or the NUDGE_UPDATE_URL environment variable.
val updateUrl: String = System.getenv("NUDGE_UPDATE_URL")?.takeIf { it.isNotBlank() }
    ?: (project.findProperty("nudge.updateUrl") as String?).orEmpty()

// Address of the tutor proxy (docs/PROXY_SETUP.md), pre-filled when connecting a device.
val proxyUrl: String = System.getenv("NUDGE_PROXY_URL")?.takeIf { it.isNotBlank() }
    ?: (project.findProperty("nudge.proxyUrl") as String?).orEmpty()

android {
    namespace = "app.nudge.tutor"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "app.nudge.tutor"
        minSdk = 29
        targetSdk = 36
        versionCode = buildNumber
        versionName = "0.0.1"
        buildConfigField("String", "UPDATE_URL", "\"$updateUrl\"")
        buildConfigField("String", "PROXY_URL", "\"$proxyUrl\"")
    }

    signingConfigs {
        // Shared debug key committed to the repo, so APKs from different CI runs
        // are signed the same way and can be installed as updates. Debug only:
        // the release key will never be committed.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("NUDGE_RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("NUDGE_RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("NUDGE_RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        // Release = Play Store build: Google Play updates it, so the in-app updater is off and
        // its install permissions are removed (src/release/AndroidManifest.xml).
        release {
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
            buildConfigField("String", "UPDATE_URL", "\"\"")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    lint {
        warningsAsErrors = false
        abortOnError = true
    }
}

// The Play Store build has its own application id (Ipazia's final name), fixed for ever once
// uploaded. Test builds keep app.nudge.tutor so devices that already have them still update in
// place; the two can be installed side by side (the test one is labelled "Ipazia test").
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.applicationId.set("app.ipazia.tutor")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Real org.json for JVM unit tests (Android's copy is a stub there).
    testImplementation(libs.json)
}
