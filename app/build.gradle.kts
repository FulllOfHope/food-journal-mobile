plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.messledger.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.messledger.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 12
        versionName = "2.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystorePath = providers.gradleProperty("foodjournal.keystore")
                .orElse(providers.environmentVariable("FOODJOURNAL_KEYSTORE"))
            val storePass = providers.gradleProperty("foodjournal.storePassword")
                .orElse(providers.environmentVariable("FOODJOURNAL_STORE_PASSWORD"))
            val alias = providers.gradleProperty("foodjournal.keyAlias")
                .orElse(providers.environmentVariable("FOODJOURNAL_KEY_ALIAS"))
            val keyPass = providers.gradleProperty("foodjournal.keyPassword")
                .orElse(providers.environmentVariable("FOODJOURNAL_KEY_PASSWORD"))
            if (keystorePath.isPresent) {
                storeFile = file(keystorePath.get())
                storePassword = storePass.orNull
                keyAlias = alias.orNull
                keyPassword = keyPass.orNull
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Sync Engine Networking & Serialization
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit.core)
    implementation(libs.okhttp.core)
    implementation(libs.retrofit.converter.kotlinx)

    // Glance Home-Screen Widget
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // Tests & Debug
    // org.json is part of the Android platform; local JVM tests need the
    // matching real implementation because android.jar only carries stubs.
    testImplementation("org.json:json:20240303")
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}