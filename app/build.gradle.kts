plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val runNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "id.confie.rekam"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.confie.rekam"
        minSdk = 29
        targetSdk = 34
        versionCode = runNumber
        versionName = "1.0.$runNumber"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // Fixed key so every new build installs over the old one without uninstalling (which would wipe recordings).
    signingConfigs {
        create("rel") {
            storeFile = file("../release.keystore")
            storePassword = "rekam123"
            keyAlias = "rekam"
            keyPassword = "rekam123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("rel")
        }
    }

    // Models are loaded straight from assets; compressed assets would be decompressed into RAM.
    androidResources { noCompress.add("onnx") }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
