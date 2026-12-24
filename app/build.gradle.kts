plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val compose = "1.9.5"

android {
    namespace = "io.github.aidem12.caratulas"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.aidem12.caratulas"
        minSdk = 28
        targetSdk = 36
        versionCode = 12
        versionName = "0.6.6"
    }

    // The same app with and without sending the phone's notifications to the watch.
    flavorDimensions += "avisos"
    productFlavors {
        create("completa") { dimension = "avisos"; buildConfigField("boolean", "NOTICES", "true") }
        create("sinAvisos") { dimension = "avisos"; buildConfigField("boolean", "NOTICES", "false") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Signed with the debug key so the APK installs as it is; use your own key to publish.
            signingConfig = signingConfigs.getByName("debug")
        }
        // As fast as the final one, but with the tools to try things on a real watch from the computer.
        create("ensayo") { initWith(getByName("release")); matchingFallbacks += "release" }
    }

    sourceSets.getByName("ensayo") { java.srcDir("src/debug/java"); assets.srcDir("src/debug/assets"); manifest.srcFile("src/debug/AndroidManifest.xml") }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.compose.ui:ui:$compose")
    implementation("androidx.compose.foundation:foundation:$compose")
    implementation("androidx.compose.animation:animation:$compose")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
