plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()

android {
    namespace = "com.minimal.focusphone"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.minimal.focusphone"
        minSdk = 26
        targetSdk = 34
        versionCode = ciRunNumber ?: 1
        versionName = if (ciRunNumber != null) "1.$ciRunNumber" else "1.0"
    }

    signingConfigs {
        val keystorePath = System.getenv("FOCUS_KEYSTORE_PATH")
        if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
            create("persistent") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("FOCUS_KEYSTORE_PASS")
                keyAlias = System.getenv("FOCUS_KEY_ALIAS")
                keyPassword = System.getenv("FOCUS_KEY_PASS")
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfigs.findByName("persistent")?.let {
                signingConfig = it
            }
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
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
