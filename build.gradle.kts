// Top-level build file. Kotlin support comes built into the Android Gradle plugin (AGP 9+);
// the Compose compiler plugin also pins the Kotlin Gradle plugin version for the whole build.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
