plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// CI passes the GitHub Actions run number so every build installs over the previous one.
val buildNumber: Int = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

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
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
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
