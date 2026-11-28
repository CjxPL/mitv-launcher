plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "pl.fouroptima.parktube"
    compileSdk = 35

    defaultConfig {
        applicationId = "pl.fouroptima.parktube"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0"
    }

    // Dwie wersje do porównania w aucie:
    //  nav – pełny ekran, ale zajmuje miejsce nawigacji (dotychczasowa)
    //  poi – zwykła aplikacja z panelem bocznym, instaluje się obok jako "ParkTube 2"
    flavorDimensions += "layout"
    productFlavors {
        create("nav") {
            dimension = "layout"
            resValue("bool", "side_panel", "false")
            resValue("string", "app_name", "ParkTube")
        }
        create("poi") {
            dimension = "layout"
            applicationIdSuffix = ".poi"
            resValue("bool", "side_panel", "true")
            resValue("string", "app_name", "ParkTube 2")
        }
    }

    // Stały klucz, żeby kolejne wersje instalowały się jako aktualizacja.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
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

dependencies {
    implementation("androidx.car.app:app:1.7.0")
    implementation("androidx.car.app:app-projected:1.7.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-common:2.8.7")
}
