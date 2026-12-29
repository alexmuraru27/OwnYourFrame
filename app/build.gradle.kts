plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.github.alexmuraru27.ownyourframe"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.alexmuraru27.ownyourframe"
        minSdk = 30
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        disable += "ScopedStorage"
    }
}

dependencies {
    // QR code for the passwordless phone login on the Web server settings page.
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    // Android's org.json is a stub in plain JVM tests; the weather parser tests need the real one.
    testImplementation("org.json:json:20240303")
}
