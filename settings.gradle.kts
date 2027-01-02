pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "buddy"

// Pure-JVM modules: the ledger schema and the perception normalisers. These build and
// test anywhere with a JDK, which is how they are verified in CI and in sessions
// without an Android SDK.
include(":core:ledger")
include(":core:perception")
include(":core:triage")
include(":core:entities")
include(":core:cognition")
include(":core:audio")
include(":core:policy")
include(":core:tasks")
include(":core:actuation")
include(":core:style")
include(":core:automation")
include(":core:money")
include(":core:logistics")
include(":core:voice")
include(":core:profile")
include(":eval:replay")
include(":eval:injection")
include(":eval:mandate")
include(":eval:metrics")

// The Android app (core/android) is not a Gradle module. It uses platform and system
// APIs (the content capture service, for one) that the public SDK does not expose, so
// it is built by Soong inside the GrapheneOS tree from the Android.bp at the repo root.
// core/android-verify compiles its sources here anyway, against the full framework jar
// and the Compose API, so CI catches errors in it without the platform tree.
include(":core:android-verify")

// Renders the app's screens on the host as PNGs, from the same sources. Opt-in, so the
// default build does not compile the app twice:
//   ./gradlew -Pshots :core:android-shots:run --args=/tmp/shots
if (providers.gradleProperty("shots").isPresent) include(":core:android-shots")

// buddy as an installable APK, for the Android emulator. Opt-in, because it needs the Android
// SDK and Google's Maven, which nothing else here does. platform/emulator/run.sh drives it:
//   ./gradlew -Papp :core:android-app:assembleDebug
if (providers.gradleProperty("app").isPresent) include(":core:android-app")

// Draws the boot animation from the same face geometry and packs the zip the image ships.
// Pure JVM, so it stays in the default build:
//   ./gradlew :platform:bootanimation:bootAnimation
include(":platform:bootanimation")
