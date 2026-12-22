plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example"
    compileSdk {
        // Compose 1.13 requires compiling against API 37.1.
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.aistudio.promptoptimizer.qxvmkp"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "3.2.2"
    }

    signingConfigs {
        // The custom debug keystore is optional (gitignored). Without this
        // guard, clean checkouts and CI runners that lack debug.keystore fail
        // at :app:validateSigningDebug.
        val debugKeystore = file("${rootDir}/debug.keystore")
        if (debugKeystore.exists()) {
            create("debugConfig") {
                storeFile = debugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        val releaseStorePath = System.getenv("RELEASE_KEYSTORE_PATH")
            ?: System.getenv("KEYSTORE_FILE")
            ?: (project.findProperty("RELEASE_STORE_FILE") as? String)
            ?: "${rootDir}/release.keystore"
        val releaseStoreFile = file(releaseStorePath)
        if (releaseStoreFile.exists()) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                    ?: System.getenv("KEYSTORE_PASSWORD")
                    ?: (project.findProperty("RELEASE_STORE_PASSWORD") as? String)
                    ?: ""
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                    ?: System.getenv("KEY_ALIAS")
                    ?: (project.findProperty("RELEASE_KEY_ALIAS") as? String)
                    ?: ""
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
                    ?: System.getenv("KEY_PASSWORD")
                    ?: (project.findProperty("RELEASE_KEY_PASSWORD") as? String)
                    ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let {
                signingConfig = it
            }
        }
        debug {
            // Use the custom debug keystore when present; otherwise fall back
            // to AGP's default debug signing config.
            signingConfigs.findByName("debugConfig")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

ksp {
    // Committed schema JSON lets future versions write and test real Room migrations.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.play.review)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.okhttp.mockwebserver)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
