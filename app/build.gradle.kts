plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// -Phooks=true builds the copy used only by the automatic test on the emulator
val hooks = (project.findProperty("hooks") as String?) == "true"

android {
    namespace = "app.xiaobao"
    compileSdk = 34
    defaultConfig {
        applicationId = "app.xiaobao"
        minSdk = 21
        targetSdk = 22      // the tablet runs Android 5; permissions are granted at install
        versionCode = 21
        versionName = "2.1"
        buildConfigField("boolean", "HOOKS", "$hooks")
        ndk { abiFilters += listOf("x86", "x86_64") }
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        getByName("debug") {
            storeFile = file("xiaobao.jks")
            storePassword = "xiaobao123"
            keyAlias = "xiaobao"
            keyPassword = "xiaobao123"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += listOf("onnx", "wav") }
    packaging {
        jniLibs.useLegacyPackaging = true
        jniLibs.excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    implementation(files("libs/sherpa-onnx.aar"))
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-tls:4.12.0")
}
