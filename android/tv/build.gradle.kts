import java.util.Properties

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
        release {
            isMinifyEnabled = true
            signingConfig = signingConfigs.findByName("release")
        }
    }
    // Lists our languages in Android's own settings for each app.
    androidResources { generateLocaleConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
