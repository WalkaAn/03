plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.sidiksuara"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.sidiksuara"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "0.3-nada"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
