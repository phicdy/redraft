plugins {
    // AGP 9 has built-in Kotlin support, so org.jetbrains.kotlin.android is not applied.
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Release builds pass the version from the git tag (v1.2.3 → 1.2.3) and the workflow run number.
val appVersion: String = providers.environmentVariable("REDRAFT_VERSION").orElse("0.1.0").get()
val appVersionCode: Int = providers.environmentVariable("REDRAFT_VERSION_CODE").orElse("1").get().toInt()

// Upload key for release builds, provided by the release workflow from repository secrets.
val releaseKeystore: String? = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull

android {
    namespace = "com.phicdy.redraft"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.phicdy.redraft"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersion
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            // Without the secrets (forks, local builds) the release build is left unsigned.
            signingConfig = signingConfigs.findByName("release")
            // R8 stays off until Koin, kotlinx.serialization and Room keep rules are verified on a device.
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(projects.shared.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
}
