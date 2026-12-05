// Swirvo for Android (docs/20). The engine is the Rust workspace one level up, built into
// app/src/main/jniLibs by scripts/build-android.sh.
buildscript {
    dependencies {
        // AGP 9 compiles Kotlin itself; this pins the Kotlin version it uses to match the
        // Compose compiler plugin below.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.5.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("io.github.takahirom.roborazzi") version "1.81.0" apply false
}
