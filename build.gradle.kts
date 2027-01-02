// The Android plugin, only when the emulator build is asked for (settings.gradle.kts): it comes
// from Google's Maven, and it has to sit on the same classpath as the Kotlin plugin.
buildscript {
    if (providers.gradleProperty("app").isPresent) {
        repositories {
            google()
            mavenCentral()
        }
        dependencies { classpath(libs.android.gradle) }
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

allprojects {
    group = "buddy"
    version = "0.0.1"
}
