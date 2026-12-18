import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

/** First non-blank value among the env vars [envPrimary], [envLegacy] and the Gradle property [property]. */
fun envOrProperty(envPrimary: String, envLegacy: String, property: String): String =
    listOf(System.getenv(envPrimary), System.getenv(envLegacy), project.findProperty(property) as? String)
        .firstOrNull { !it.isNullOrBlank() }
        .orEmpty()

/**
 * Release upload key, in this order:
 * 1. RELEASE_KEYSTORE_BASE64 (a base64 .jks from a CI secret), decoded into build/signing/upload.jks
 * 2. RELEASE_KEYSTORE_PATH / KEYSTORE_FILE env var, or the RELEASE_STORE_FILE Gradle property
 * 3. release.keystore at the repo root
 * Returns null when none exists. Never commit the keystore or its base64 text.
 */
fun releaseKeystoreFile(): File? {
    System.getenv("RELEASE_KEYSTORE_BASE64")?.takeIf { it.isNotBlank() }?.let { b64 ->
        return layout.buildDirectory.file("signing/upload.jks").get().asFile.apply {
            parentFile.mkdirs()
            writeBytes(Base64.getMimeDecoder().decode(b64))
        }
    }
    val path = listOf(
        System.getenv("RELEASE_KEYSTORE_PATH"),
        System.getenv("KEYSTORE_FILE"),
        project.findProperty("RELEASE_STORE_FILE") as? String
    ).firstOrNull { !it.isNullOrBlank() } ?: "${rootDir}/release.keystore"
    return file(path).takeIf { it.exists() }
}

android {
    namespace = "com.example"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.promptoptimizer.qxvmkp"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "3.1.0"
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        val releaseStoreFile = releaseKeystoreFile()
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = envOrProperty("RELEASE_KEYSTORE_PASSWORD", "KEYSTORE_PASSWORD", "RELEASE_STORE_PASSWORD")
                keyAlias = envOrProperty("RELEASE_KEY_ALIAS", "KEY_ALIAS", "RELEASE_KEY_ALIAS")
                keyPassword = envOrProperty("RELEASE_KEY_PASSWORD", "KEY_PASSWORD", "RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let {
                signingConfig = it
            }
        }
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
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
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// Fail release packaging without the upload key, so an unsigned bundle never reaches Play.
gradle.taskGraph.whenReady {
    val packagesRelease = allTasks.any { task ->
        task.project == project && (task.name == "bundleRelease" || task.name == "assembleRelease" ||
            task.name == "packageRelease" || task.name == "packageReleaseBundle")
    }
    if (packagesRelease && android.signingConfigs.findByName("release") == null) {
        throw GradleException(
            "Release signing missing: set RELEASE_KEYSTORE_BASE64 (or RELEASE_KEYSTORE_PATH) " +
                "plus RELEASE_KEYSTORE_PASSWORD, RELEASE_KEY_ALIAS and RELEASE_KEY_PASSWORD."
        )
    }
}
