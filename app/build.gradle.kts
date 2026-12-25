import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

// Every update adds 0.01.
val appVersion = "0.912"

// Release signing is supplied by protected environment variables, never by a committed file.
val signingKeystoreBase64 = providers.environmentVariable("ANDROID_SIGNING_KEYSTORE_BASE64").orNull
val signingStorePassword = providers.environmentVariable("ANDROID_SIGNING_STORE_PASSWORD").orNull
val signingKeyAlias = providers.environmentVariable("ANDROID_SIGNING_KEY_ALIAS").orNull
val signingKeyPassword = providers.environmentVariable("ANDROID_SIGNING_KEY_PASSWORD").orNull
val signingValues = listOf(signingKeystoreBase64, signingStorePassword, signingKeyAlias, signingKeyPassword)
val hasAnySigningValue = signingValues.any { !it.isNullOrBlank() }
val hasAllSigningValues = signingValues.all { !it.isNullOrBlank() }

if (hasAnySigningValue && !hasAllSigningValues) {
    throw GradleException("Android release signing is partially configured. Set all four ANDROID_SIGNING_* variables.")
}

val releaseKeystoreFile = if (hasAllSigningValues) {
    val bytes = try {
        Base64.getDecoder().decode(signingKeystoreBase64)
    } catch (error: IllegalArgumentException) {
        throw GradleException("ANDROID_SIGNING_KEYSTORE_BASE64 is not valid Base64.", error)
    }
    if (bytes.isEmpty()) throw GradleException("The Android release keystore is empty.")
    layout.buildDirectory.file("secure-signing/joyfulnotes-release.keystore").get().asFile.apply {
        parentFile.mkdirs()
        writeBytes(bytes)
    }
} else {
    null
}

android {
    namespace = "app.inkpdf"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.inkpdf"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersion.replace(".", "").toInt()
        versionName = appVersion
    }
    // One APK per processor, so a phone only carries its own native code. Phones take arm64; the
    // x86_64 one is for the emulator that tests each build.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }
    signingConfigs {
        if (releaseKeystoreFile != null) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }
    buildTypes {
        release {
            // Without secrets this is an unsigned test build; the release workflow must not publish it.
            signingConfig = releaseKeystoreFile?.let { signingConfigs.getByName("release") }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Debug builds use Android's standard debug key, never the release key.
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false }
    packaging { resources.excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-android-compiler:2.52")
    implementation("androidx.graphics:graphics-core:1.0.2")
    // The scanner's own viewfinder. AndroidX, works offline.
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    // Reads text from scanned pages, offline. The language files are in assets/tessdata.
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.7.0")
    implementation(project(":core-ink"))
    implementation(project(":core-pdf"))
}
