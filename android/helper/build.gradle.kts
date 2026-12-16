plugins { id("com.android.library") }

android {
    namespace = "com.xploitwizer.deskwizer.helper"
    compileSdk = 37
    defaultConfig { minSdk = 30 }
    buildFeatures { aidl = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
