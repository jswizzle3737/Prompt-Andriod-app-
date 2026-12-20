import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Local-only builds do not require a Firebase project configuration.
if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
}

fun releaseKeystoreFile(): File? {
    System.getenv("RELEASE_KEYSTORE_BASE64")?.takeIf { it.isNotBlank() }?.let { encoded ->
        val directory = layout.buildDirectory.dir("signing").get().asFile
        directory.mkdirs()
        val output = File.createTempFile("upload-", ".jks", directory)
        output.setReadable(false, false)
        output.setWritable(false, false)
        output.setReadable(true, true)
        output.setWritable(true, true)
        output.writeBytes(Base64.getDecoder().decode(encoded.filterNot(Char::isWhitespace)))
        output.deleteOnExit()
        return output
    }
    val path = System.getenv("RELEASE_KEYSTORE_PATH")
        ?: System.getenv("KEYSTORE_FILE")
        ?: (project.findProperty("RELEASE_STORE_FILE") as? String)
        ?: "${rootDir}/release.keystore"
    return file(path).takeIf { it.isFile }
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
        versionCode = 7
        versionName = "3.2.1"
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
    implementation(libs.play.review.ktx)
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    compileOnly("org.checkerframework:checker-qual:3.43.0")
    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

gradle.taskGraph.whenReady {
    val packagesRelease = allTasks.any { task ->
        task.project == project && task.name in setOf("bundleRelease", "assembleRelease", "packageRelease", "packageReleaseBundle")
    }
    if (packagesRelease && android.signingConfigs.findByName("release") == null) {
        throw GradleException("Release signing missing: set RELEASE_KEYSTORE_BASE64 or RELEASE_KEYSTORE_PATH and its signing credentials.")
    }
}
