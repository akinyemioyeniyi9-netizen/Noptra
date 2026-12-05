plugins { id("com.android.library") version "9.4.0" }
android {
    namespace = "com.skime.pro.feature.settings"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
