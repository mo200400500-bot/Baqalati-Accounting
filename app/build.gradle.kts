plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val supabaseAnonKey = providers.gradleProperty("SUPABASE_ANON_KEY").orElse(providers.environmentVariable("SUPABASE_ANON_KEY")).orElse("").get()
val escapedSupabaseAnonKey = supabaseAnonKey.replace("\\", "\\\\").replace("\"", "\\\"")
val configuredReleaseStorePath = providers.gradleProperty("RELEASE_STORE_FILE").orElse("../keystore/release.jks").get()
val configuredReleaseStoreFile = file(configuredReleaseStorePath)

android {
    namespace = "com.baqalati.accounting"
    compileSdk = 35

    signingConfigs {
        create("release") {
            storeFile = configuredReleaseStoreFile
            storePassword = providers.gradleProperty("RELEASE_STORE_PASSWORD").orElse("").get()
            keyAlias = providers.gradleProperty("RELEASE_KEY_ALIAS").orElse("").get()
            keyPassword = providers.gradleProperty("RELEASE_KEY_PASSWORD").orElse("").get()
        }
    }

    defaultConfig {
        applicationId = "com.baqalati.accounting"
        minSdk = 24
        targetSdk = 35
        versionCode = 19
        versionName = "0.9.6-alpha"
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$escapedSupabaseAnonKey\"")
    }

    buildTypes {
        release {
            // Never sign a Release variant with the Debug certificate.
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
        debug {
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
        buildConfig = true
    }
}

dependencies {
    implementation(project(":sync-core"))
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
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

android.testOptions.unitTests.isIncludeAndroidResources = true

// Never publish a Release APK signed with the debug certificate.
tasks.configureEach {
    // Guard the packaging tasks themselves: assembleRelease runs after its dependencies,
    // so guarding only assembleRelease would be too late to prevent a signed APK being emitted.
    if (name == "packageRelease" || name == "bundleRelease" || name == "assembleRelease") {
        doFirst {
            if (!configuredReleaseStoreFile.exists() || configuredReleaseStoreFile.length() == 0L) {
                throw GradleException("مفتاح توقيع Release غير موجود. لا يجوز إصدار نسخة Release موقعة بمفتاح Debug.")
            }
        }
    }
}
