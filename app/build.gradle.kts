plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.santosh.alya.personal"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.santosh.alya.personal"
        minSdk = 26
        targetSdk = 34
        versionCode = 8
        versionName = "8.0-PowerTask"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("alya_personal.keystore")
            storePassword = "alya1234"
            keyAlias = "alyapersonal"
            keyPassword = "alya1234"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
