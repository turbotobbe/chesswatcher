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
        versionCode = 1
        versionName = "0.2"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(project(":core"))
    implementation("org.opencv:opencv:4.10.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
}
