import org.gradle.kotlin.dsl.implementation

val cloudinaryCloudName = providers.gradleProperty("CLOUDINARY_CLOUD_NAME").orElse("").get()
val cloudinaryImageUploadPreset = providers.gradleProperty("CLOUDINARY_IMAGE_UPLOAD_PRESET").orElse("").get()
val cloudinaryVideoUploadPreset = providers.gradleProperty("CLOUDINARY_VIDEO_UPLOAD_PRESET").orElse("").get()
fun buildConfigString(value: String) = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)

    id("com.google.gms.google-services")
}

android {
    namespace = "com.rpdevelopment.exchat"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.rpdevelopment.exchat"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "1.11.10"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "CLOUDINARY_CLOUD_NAME", buildConfigString(cloudinaryCloudName))
        buildConfigField("String", "CLOUDINARY_IMAGE_UPLOAD_PRESET", buildConfigString(cloudinaryImageUploadPreset))
        buildConfigField("String", "CLOUDINARY_VIDEO_UPLOAD_PRESET", buildConfigString(cloudinaryVideoUploadPreset))
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
        compose = true
        viewBinding = true
    }
}

dependencies {

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation (libs.firebase.auth)
    implementation(libs.firebase.database)
    implementation(libs.coil.compose)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.0")
}