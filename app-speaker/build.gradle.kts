plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.android")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

base {
    archivesName.set("upiSpeaker")
}

// The release APK is distributed as upiSpeaker.apk; the default name carries the
// build type and module name. The legacy variant API is still the only AGP hook that
// renames the APK *and* updates output-metadata.json used by install tasks.
@Suppress("DEPRECATION")
android.applicationVariants.all {
    if (buildType.name == "release") {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
                .outputFileName = "upiSpeaker.apk"
        }
    }
}

// The bundle has no metadata file, so renaming it after the build is safe. Keeping
// archivesName above means the intermediate name is upiSpeaker-release.aab.
val renameReleaseBundle by tasks.registering {
    doLast {
        val dir = layout.buildDirectory.dir("outputs/bundle/release").get().asFile
        val target = dir.resolve("upiSpeaker.aab")
        dir.listFiles { file -> file.extension == "aab" && file != target }
            ?.forEach { it.renameTo(target) }
    }
}

tasks.matching { it.name == "bundleRelease" }.configureEach {
    finalizedBy(renameReleaseBundle)
}

android {
    namespace = "com.example.upispeaker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.upispeaker"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // TEST-ONLY keystore for local release builds. Never use it for Play Store uploads.
        // Keystore: app-speaker/keystore/test-release.jks
        // Alias: upispeaker-test
        // Store password: upispeaker
        // Key password: upispeaker
        create("testRelease") {
            storeFile = file("keystore/test-release.jks")
            storePassword = "upispeaker"
            keyAlias = "upispeaker-test"
            keyPassword = "upispeaker"
            // Keep the JAR signature too: some installers only understand v1.
            enableV1Signing = true
            enableV2Signing = true
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("testRelease")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:database"))
    implementation(project(":core:tx-interceptor"))
    implementation(project(":feature:qr"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
