plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.gallerycleanup"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.gallerycleanup"
        minSdk = 30 // the system trash starts at Android 11
        targetSdk = 34
        // CI passes the release number (see tools/next-version.sh); local builds are "0.0.0-dev".
        versionCode = (findProperty("cleanupVersionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("cleanupVersionName") as String?) ?: "0.0.0-dev"
    }

    // One committed key for every build, so an APK from CI or from any Mac installs over the last.
    // It is public: install APKs only from this repo's releases page.
    signingConfigs {
        create("shared") {
            storeFile = file("signing.keystore")
            storePassword = "cleanup"
            keyAlias = "cleanup"
            keyPassword = "cleanup"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("shared")
        }
        // The APK to install: not debuggable, so Compose runs at full speed.
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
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
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
