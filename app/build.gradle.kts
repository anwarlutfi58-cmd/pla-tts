plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pla.tts"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.pla.tts"
        minSdk = 24
        targetSdk = 34
        versionCode = 34
        versionName = "3.0.4-fix-audio"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }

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

    packaging {
        resources.excludes += setOf(
            "META-INF/*.kotlin_module"
        )
    }
}

dependencies {
    implementation(
        files("libs/sherpa-onnx-1.13.8.aar")
    )

    implementation(
        "org.apache.commons:commons-compress:1.26.2"
    )
}