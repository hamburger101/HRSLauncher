import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Throwaway "Sample Game" used only to test HRSLauncher's Browse APK -> install flow.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.hrslauncher.samplegame"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.hrslauncher.samplegame"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}
