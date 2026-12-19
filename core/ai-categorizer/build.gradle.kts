plugins {
    alias(libs.plugins.android.library)
    id("org.jetbrains.kotlin.android")
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.upispeaker.core.ai"
    compileSdk = 35

    defaultConfig {
        minSdk = 31
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:database"))
    api(project(":core:tx-interceptor"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // On-device AI (Gemini Nano)
    implementation(libs.mlkit.genai.prompt)
    // Structured output: the KSP compiler generates the schema provider for @Generable classes.
    implementation(libs.mlkit.genai.schema)
    ksp(libs.mlkit.genai.schema.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.core)
}
