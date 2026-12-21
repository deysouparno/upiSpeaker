plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.android")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

base {
    archivesName.set("expenseTracker")
}

// Release APK is distributed as expenseTracker.apk. The legacy variant API is the
// only AGP 8 hook that renames the APK and updates output-metadata.json together.
@Suppress("DEPRECATION")
android.applicationVariants.all {
    if (buildType.name == "release") {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
                .outputFileName = "expenseTracker.apk"
        }
    }
}

// The bundle has no metadata file, so it can be renamed after the build.
val renameReleaseBundle by tasks.registering {
    doLast {
        val dir = layout.buildDirectory.dir("outputs/bundle/release").get().asFile
        val target = dir.resolve("expenseTracker.aab")
        dir.listFiles { file -> file.extension == "aab" && file != target }
            ?.forEach { it.renameTo(target) }
    }
}

tasks.matching { it.name == "bundleRelease" }.configureEach {
    finalizedBy(renameReleaseBundle)
}

android {
    namespace = "com.example.upispeaker.expense"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.upispeaker.expense"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // TEST-ONLY keystore shared with :app-speaker. Never use it for Play uploads.
        create("testRelease") {
            storeFile = rootProject.file("app-speaker/keystore/test-release.jks")
            storePassword = "upispeaker"
            keyAlias = "upispeaker-test"
            keyPassword = "upispeaker"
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
            // Same test-only keystore as :app-speaker, so the release APK is installable.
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
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:database"))
    implementation(project(":core:tx-interceptor"))
    implementation(project(":core:ai-categorizer"))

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
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
