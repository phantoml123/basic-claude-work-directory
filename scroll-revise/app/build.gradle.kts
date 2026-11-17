plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.scrollrevise.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.scrollrevise.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 21
        versionName = "0.10.2"
        // The AI marking runtime is native code; phones are arm64 (this drops the emulator-only x86_64 copy).
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    signingConfigs {
        // A fixed key that lives in the repo, so every build (local or GitHub Actions)
        // has the same signature and a new APK installs over the old one without
        // wiping your progress. It's only for sideloading onto your own phone.
        create("sideload") {
            storeFile = file("sideload.keystore")
            storePassword = "scrollrevise"
            keyAlias = "scrollrevise"
            keyPassword = "scrollrevise"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("sideload")
        }
        debug {
            signingConfig = signingConfigs.getByName("sideload")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // 3D models load faster when they aren't compressed inside the APK.
    androidResources { noCompress += listOf("glb") }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Screenshot tests of game screens (Robolectric draws Compose for real, without a phone).
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    // On-device AI marking of written answers (Gemma 4 E2B, downloaded separately).
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")

    // The moon-base game's 3D graphics: Filament renders the glTF models made by tools/models.
    implementation("com.google.android.filament:filament-android:1.75.0")
    implementation("com.google.android.filament:gltfio-android:1.75.0")
    implementation("com.google.android.filament:filament-utils-android:1.75.0")
    // Compiles Venus's cloud shader on the phone (once; then it's kept).
    implementation("com.google.android.filament:filamat-android:1.75.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
