plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.baqalati.accounting"
    compileSdk = 35

    signingConfigs {
        create("release") {
            val storePath = providers.gradleProperty("RELEASE_STORE_FILE").orElse("../keystore/release.jks").get()
            storeFile = file(storePath)
            storePassword = providers.gradleProperty("RELEASE_STORE_PASSWORD").orElse("").get()
            keyAlias = providers.gradleProperty("RELEASE_KEY_ALIAS").orElse("").get()
            keyPassword = providers.gradleProperty("RELEASE_KEY_PASSWORD").orElse("").get()
        }
    }

    defaultConfig {
        applicationId = "com.baqalati.accounting"
        minSdk = 24
        targetSdk = 35
        versionCode = 11
        versionName = "0.8.2-alpha"
    }

    buildTypes {
        release {
            val hasReleaseStore = file(providers.gradleProperty("RELEASE_STORE_FILE").orElse("../keystore/release.jks").get()).exists()
            if (hasReleaseStore) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
        }
        debug {
            applicationIdSuffix = ".restoretest"
            signingConfig = signingConfigs.getByName("debug")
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
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class:1.3.2")
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
