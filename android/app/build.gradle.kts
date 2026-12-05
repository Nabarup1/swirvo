import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

// Google's published test ids: they only ever serve test ads.
val testAppId = "ca-app-pub-3940256099942544~3347511713"
val testBanner = "ca-app-pub-3940256099942544/9214589741"
val testInterstitial = "ca-app-pub-3940256099942544/1033173712"

fun prop(name: String, fallback: String): String =
    (findProperty(name) as String?)?.trim()?.takeIf { it.isNotEmpty() } ?: fallback

// Release signing: private/android-signing.properties (git-ignored) names the keystore.
val signingProps = Properties().apply {
    val f = rootProject.file("../private/android-signing.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

android {
    namespace = "app.swirvo"
    // Compose 1.13 needs the Android 17 QPR (37.2) APIs to compile; the app still targets 36.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.swirvo"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.2"
        ndk {
            // The CPU types the engine is built for (scripts/build-android.sh). Without this,
            // a library's own x86 copy would let 32-bit x86 devices install an app with no engine.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        if (signingProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file("../private/" + signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = testAppId
            buildConfigField("String", "AD_BANNER", "\"$testBanner\"")
            buildConfigField("String", "AD_INTERSTITIAL", "\"$testInterstitial\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            manifestPlaceholders["admobAppId"] = prop("swirvo.admob.appId", testAppId)
            buildConfigField("String", "AD_BANNER", "\"${prop("swirvo.admob.banner", testBanner)}\"")
            buildConfigField(
                "String",
                "AD_INTERSTITIAL",
                "\"${prop("swirvo.admob.interstitial", testInterstitial)}\"",
            )
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        // Builds res/xml/locales_config from the values-* folders (per-app language).
        generateLocaleConfig = true
    }

    bundle {
        // Every language stays in the base download, so switching language in Settings
        // works offline. Strings are small.
        language { enableSplit = false }
    }

    lint {
        // The tests aren't shipped, and lint's BidiSpoofing check never finishes walking
        // them (AGP 9.5): it ran for 48 minutes on a 6 KB file.
        ignoreTestSources = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // EngineTest drives the real Rust engine: the PC build of the same library
            // (cargo build -p swirvo-android). It keeps its settings in build/, never in
            // the desktop app's folder. Without the library, EngineTest is skipped.
            all { test ->
                // A native library loads in one class loader per JVM, and the screen tests'
                // app start loads the engine inside Robolectric's sandbox: one JVM per class.
                test.forkEvery = 1
                // The engine is an input, so a rebuilt library never gets cached results.
                test.inputs.files(rootProject.fileTree("../target/debug") { include("libswirvo.so") })
                    .withPropertyName("engineLibrary")
                test.systemProperty("java.library.path", rootProject.file("../target/debug").path)
                test.environment("SWIRVO_DATA_DIR", layout.buildDirectory.dir("test-engine").get().asFile.path)
            }
        }
    }
}

dependencies {
    val compose = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(compose)
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    // Frozen at 1.7.8 (no longer in the BOM); R8 keeps only the icons used.
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    // Scanner and text recognition run on the phone, delivered by Google Play services.
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.2")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-devanagari:16.0.2")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-chinese:16.0.2")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-japanese:16.0.2")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-korean:16.0.2")

    // Ads and the consent message that must come before them.
    implementation("com.google.android.gms:play-services-ads:25.5.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")

    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation(compose)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.81.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.81.0")
}
