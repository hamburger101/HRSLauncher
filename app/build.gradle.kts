import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

fun loadProperties(file: File): Properties? =
    if (file.exists()) Properties().apply { file.inputStream().use { load(it) } } else null

// Version of the next build; release.sh bumps it for every published update.
val versionProps = loadProperties(rootProject.file("version.properties")) ?: error("version.properties is missing")
// Permanent release key. Every update must be signed with it, or Android refuses to install it.
val keystoreDir = rootProject.file("signing")
val keystoreProps = loadProperties(File(keystoreDir, "keystore.properties"))

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.hrslauncher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.hrslauncher"
        minSdk = 26
        targetSdk = 35
        // -PversionCodeOverride=N builds an older-looking copy, for testing the updater.
        versionCode = (findProperty("versionCodeOverride") as String?)?.toInt()
            ?: versionProps.getProperty("versionCode").toInt()
        versionName = versionProps.getProperty("versionName")
    }

    signingConfigs {
        if (keystoreProps != null) {
            create("release") {
                storeFile = File(keystoreDir, keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the key (e.g. a fresh clone) debug builds still work; a release build comes out
            // unsigned and can't be installed or published (release.sh refuses to run without the key).
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.palette)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.work.runtime)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.serialization.json)
}
