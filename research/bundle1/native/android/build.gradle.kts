plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.3.10"
}
android {
    namespace = "com.optovox.research"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.optovox.research.probe"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    sourceSets.getByName("main").java.srcDir(".")
    sourceSets.getByName("main").java.exclude("build/**", ".gradle/**", ".kotlin/**")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
