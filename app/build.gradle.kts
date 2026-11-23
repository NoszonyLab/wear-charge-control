plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "dev.jmc.chargecontrol"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "dev.jmc.chargecontrol"
        minSdk = 30
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // Release signing: set RELEASE_KEYSTORE (path), RELEASE_KEYSTORE_PASSWORD (also the key password)
    // and RELEASE_KEY_ALIAS. Without them the release build is signed with the debug key.
    val releaseKeystore = System.getenv("RELEASE_KEYSTORE")?.takeIf { it.isNotEmpty() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                    ?: error("RELEASE_KEYSTORE_PASSWORD is required with RELEASE_KEYSTORE")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                    ?: error("RELEASE_KEY_ALIAS is required with RELEASE_KEYSTORE")
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.tiles)
    implementation(libs.wear.protolayout)
    implementation(libs.wear.protolayout.expression)
    implementation(libs.wear.protolayout.material3)
    implementation(libs.concurrent.futures.ktx)

    testImplementation(libs.junit)
}
