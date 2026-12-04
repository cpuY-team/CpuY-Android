import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Upload credentials are local. A project copied from another machine can still point at that
// machine's key, so only configure signing when the key is available here.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val uploadKeyPath = keystoreProperties.getProperty("storeFile")?.takeIf { it.isNotBlank() }
val uploadKey = uploadKeyPath?.let { file(it) }?.takeIf { it.isFile }
if (uploadKeyPath != null && uploadKey == null) {
    logger.warn("The upload keystore configured in keystore.properties is missing. Release artifacts will be unsigned.")
}

android {
    namespace = "com.cpuYteam.cpuycheapdeviceedition"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.cpuYteam.cpuycheapdeviceedition"
        minSdk = 25
        targetSdk = 37
        versionCode = 5
        versionName = "1.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (uploadKey != null) {
            create("upload") {
                storeFile = uploadKey
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8: shrink, optimize and obfuscate. Most of the download is Compose and the
            // extended icon set, and the bulk of both is unused at runtime.
            optimization {
                enable = true
            }
            isShrinkResources = true
            if (uploadKey != null) {
                signingConfig = signingConfigs.getByName("upload")
            }
        }
        debug {
            // So a debug build can sit alongside the Play build on the same phone.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // Root shell. Local process execution only — no network, no analytics.
    implementation(libs.libsu.core)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
