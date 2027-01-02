// buddy as an APK, for trying him in the Android emulator without building Android. Same
// sources, manifest and resources as the system app Soong builds (Android.bp); this only
// packages them. Driven by platform/emulator/run.sh, which also sets up what the platform
// build would: the roles, the grants and content capture.
//
// He needs permissions only the platform's own apps get. The emulator's plain Android images
// are signed with AOSP's public test key, so an APK signed with that key is one of them. It is
// worthless as a secret and must never sign anything for a real phone; run.sh fetches it.
plugins {
    // Versions come from the root build script, which has both on its classpath.
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val testKey = rootProject.file("platform/emulator/build/platform.p12")

android {
    namespace = "app.buddy"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.buddy"
        minSdk = 36
        targetSdk = 36
        versionCode = 1
        versionName = "emulator"
    }
    signingConfigs {
        getByName("debug") {
            storeFile = testKey
            storeType = "pkcs12"
            storePassword = "android"
            keyAlias = "platform"
            keyPassword = "android"
        }
    }
    sourceSets["main"].apply {
        val app = "../android/src/main"
        manifest.srcFile("$app/AndroidManifest.xml")
        kotlin.srcDirs("$app/kotlin")
        res.srcDirs("$app/res")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging.resources.excludes += listOf("META-INF/*", "META-INF/versions/**", "mozilla/**")
    // The manifest asks for signature permissions on purpose; the platform build has its own checks.
    lint.checkReleaseBuilds = false
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// The whole framework, hidden parts included, as Soong gives the app with platform_apis. It has
// to come before the SDK's android.jar, which has the same classes with those parts taken out.
val framework: Configuration by configurations.creating
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    val sdk = libraries.from.toList()
    libraries.setFrom(framework, sdk)
}

dependencies {
    framework(libs.robolectric.android.all) { isTransitive = false }
    for (m in listOf("ledger", "perception", "triage", "entities", "audio", "policy", "tasks", "actuation", "style", "cognition", "automation", "money", "logistics", "voice", "profile")) {
        implementation(project(":core:$m"))
    }
    implementation(libs.anthropic.java)
    implementation(libs.jackson.annotations)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.kotlinx.coroutines.android)
}
