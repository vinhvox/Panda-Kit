import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.panda.kit.sample"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.panda.kit.sample"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        create("minified") {
            initWith(getByName("release"))
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":kit-reminder"))
    implementation(project(":kit-reminder-compose"))
    implementation(project(":kit-rate"))
    implementation(project(":kit-rate-compose"))
    implementation(project(":kit-update"))
    implementation(project(":kit-update-compose"))
    implementation(project(":kit-permission"))
    implementation(project(":kit-permission-compose"))
    implementation(project(":kit-feedback"))
    implementation(project(":kit-feedback-compose"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(project(":kit-reminder-testing"))
    testImplementation(project(":kit-rate-testing"))
    testImplementation(project(":kit-update-testing"))
    testImplementation(project(":kit-permission-testing"))
    testImplementation(project(":kit-feedback-testing"))
    testImplementation(libs.junit)
}
