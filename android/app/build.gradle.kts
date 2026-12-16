import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.xploitwizer.deskwizer"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.xploitwizer.deskwizer"
        minSdk = 30
        // 37 asks the user for access to the local network just to find the phone's own debugging port.
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    // The key is kept outside the project; see docs/releasing.md. Without it a release is built unsigned.
    val signing = Properties().apply {
        file(System.getenv("DESKWIZER_SIGNING") ?: "${System.getProperty("user.home")}/.config/deskwizer/signing.properties")
            .takeIf { it.exists() }?.inputStream()?.use(::load)
    }
    if (!signing.isEmpty) signingConfigs.create("release") {
        storeFile = file(signing.getProperty("storeFile"))
        storePassword = signing.getProperty("storePassword")
        keyAlias = signing.getProperty("keyAlias")
        keyPassword = signing.getProperty("keyPassword")
    }
    buildTypes {
        // The engine exists for 64-bit phones only. Naming them keeps Android from installing the app on others.
        debug { ndk { abiFilters += listOf("arm64-v8a", "x86_64") } }
        release {
            ndk { abiFilters += "arm64-v8a" }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "keep.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures { compose = true }
    // Lists our languages in Android's own settings for each app.
    androidResources { generateLocaleConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // The helper runs outside the app and loads the engine from the extracted library folder.
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    implementation(project(":helper"))
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("com.google.zxing:core:3.5.4")
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
