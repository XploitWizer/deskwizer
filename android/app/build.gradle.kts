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
        versionName = "0.0.1"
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
