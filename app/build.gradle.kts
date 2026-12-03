plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.metavitae.marblation"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.metavitae.marblation"
        minSdk = 29
        targetSdk = 34
        versionCode = 22
        versionName = "0.13.0"
    }
    buildFeatures { buildConfig = true }
    // Test-only key (not a release key) kept in the repo so every CI build installs over the last one.
    signingConfigs {
        getByName("debug") {
            storeFile = file("marble-debug.jks")
            storePassword = "android"
            keyAlias = "marble"
            keyPassword = "android"
        }
    }
    buildTypes { getByName("debug") { signingConfig = signingConfigs.getByName("debug") } }
    // The race rules are plain Java, shared with the computer tests and the in-app Lab.
    sourceSets["main"].java.srcDirs("src/main/java", "../engine/src/main/java")
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("com.google.ar:core:1.44.0")
}
