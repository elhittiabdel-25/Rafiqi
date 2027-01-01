import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// The signing key is never in the repository: GitHub Actions takes it from the secret UPLOAD_KEY (build.yml). Without it a
// build is signed with the debug key of the computer it is made on, and won't install over the real app.
val signingKey: String? = System.getenv("UPLOAD_KEY_PATH")

android {
    namespace = "com.ael.rafiqi"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.ael.rafiqi"
        minSdk = 29
        targetSdk = 36
        versionCode = buildNumber
        versionName = "1.2.$buildNumber"
        resValue("string", "voices", "https://rafiqi-voices.abdelhit24.workers.dev") // where recitations are sent (voices/worker.js); empty, the app has no button for it
    }
    signingConfigs {
        if (signingKey != null) create("release") {
            storeFile = file(signingKey)
            storeType = "pkcs12"
            storePassword = System.getenv("UPLOAD_KEY_PASSWORD")
            keyAlias = "rafiqi"
            keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (signingKey != null) "release" else "debug")
            ndk { abiFilters += "arm64-v8a" }
        }
        // the release build for tools/try_app.py: made for the emulator's processor, and able to hear a recording
        create("trial") {
            initWith(getByName("release"))
            isDebuggable = true
            resValue("string", "voices", "http://10.0.2.2:8080") // voices/local.mjs, on the computer that runs the emulator
            ndk { abiFilters.clear(); abiFilters += "x86_64" }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    bundle { language { enableSplit = false } } // Google Play would install only the phone's language, and the app is in Arabic on every phone
    buildFeatures { compose = true }
    packaging { jniLibs { useLegacyPackaging = true } } // compressed native code: a third off the download
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation("dev.tilawa:tilawa-android:2.5.1")
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
