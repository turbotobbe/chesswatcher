plugins {
    id("com.android.application")
    kotlin("android")
}
android {
    namespace = "chesswatcher.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "chesswatcher.app"
        minSdk = 27
        targetSdk = 34
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
        versionName = "0.3"
    }
    signingConfigs {
        // The same key every build, so a new version installs over the old one.
        val key = rootProject.file("signing.keystore")
        if (key.exists()) getByName("debug") { storeFile = key }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(project(":core"))
}
