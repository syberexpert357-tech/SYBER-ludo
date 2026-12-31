plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Offline assets: the game itself lives in ../web (single source of truth,
// same files GitHub Pages serves). Copy it into assets before every build so
// the APK is 100% offline and can never drift from the web edition.
val copyWebAssets = tasks.register<Copy>("copyWebAssets") {
    from(rootProject.file("../web"))
    into(layout.projectDirectory.dir("src/main/assets/web"))
}
tasks.named("preBuild") { dependsOn(copyWebAssets) }

// Fixed signing identity: CI decodes the existing SYBER Ludo keystore from
// GitHub Secrets and passes its path/password via env, so every build of this
// package installs over the previous one. Local builds without the env vars
// fall back to the default debug key.
val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
val keystorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val keystoreAlias = System.getenv("ANDROID_KEYSTORE_ALIAS") ?: "syberludo"

android {
    namespace = "com.syber.ludo.web3d"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.syber.ludo.web3d"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        if (!keystorePath.isNullOrBlank() && !keystorePassword.isNullOrBlank()) {
            create("fixed") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = keystoreAlias
                keyPassword = keystorePassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("fixed")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("fixed") ?: signingConfigs.getByName("debug")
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
    implementation("androidx.webkit:webkit:1.11.0")
}
