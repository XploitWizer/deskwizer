plugins { id("com.android.application") }

// The app for the TV itself: Android TV, Google TV and Fire TV. No libraries, so it stays tiny.
android {
    namespace = "com.xploitwizer.deskwizer.receiver"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.xploitwizer.deskwizer.tv"
        // Fire TV sticks from 2017 still run Android 7.1.
        minSdk = 25
        targetSdk = 36
        versionCode = 1
        versionName = "0.0.1"
    }
    buildTypes { release { isMinifyEnabled = true } }
    // Lists our languages in Android's own settings for each app.
    androidResources { generateLocaleConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
