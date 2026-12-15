plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val vc: Int = (project.findProperty("vcode") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "com.shai.volumescheduler"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.shai.volumescheduler"
        minSdk = 24
        targetSdk = 34
        versionCode = vc
        versionName = "1.$vc"
    }

    signingConfigs {
        create("main") {
            storeFile = file("../keystore.jks")
            storePassword = "volsched123"
            keyAlias = "vs"
            keyPassword = "volsched123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("main")
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core:1.13.1")
}
