import java.io.FileInputStream
import java.io.File
import java.util.Properties

val configuredReleaseBackendUrl = providers.gradleProperty("RELEASE_BACKEND_URL").orNull
    ?: System.getenv("RELEASE_BACKEND_URL")
val releaseTaskRequested = gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }
val releaseKeystorePath = providers.environmentVariable("RELEASE_KEYSTORE_PATH").orNull?.trim()
val releaseKeystorePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").orNull?.trim()
val releaseKeyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").orNull
val releaseSigningConfigured = !releaseKeystorePath.isNullOrBlank()
    && !releaseKeystorePassword.isNullOrBlank()
    && !releaseKeyAlias.isNullOrBlank()
    && !releaseKeyPassword.isNullOrBlank()

if (releaseTaskRequested) {
    require(releaseSigningConfigured) {
        "RELEASE_KEYSTORE_PATH, RELEASE_KEYSTORE_PASSWORD, RELEASE_KEY_ALIAS, and RELEASE_KEY_PASSWORD are required for release builds"
    }
    require(File(releaseKeystorePath!!).isFile) {
        "RELEASE_KEYSTORE_PATH must point to an existing keystore file"
    }
}

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.example.medicare"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.medicare"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        val localProperties = Properties()
        val localPropertiesFile = rootProject.file("local.properties")
        if (localPropertiesFile.exists()) {
            localProperties.load(FileInputStream(localPropertiesFile))
        }
        val hostIp: String = localProperties.getProperty("HOST_IP") ?: "10.0.2.2"
        val aiChatEnabled: String = localProperties.getProperty("AI_CHAT_ENABLED") ?: "false"
        buildConfigField("String", "HOST_IP", "\"$hostIp\"")
        buildConfigField("Boolean", "AI_CHAT_ENABLED", aiChatEnabled)
        buildConfigField("String", "BACKEND_URL", "\"http://$hostIp:8080/\"")
        buildConfigField("String", "WEBSOCKET_URL", "\"ws://$hostIp:8080/api/v1/ws\"")
    }

    signingConfigs {
        create("release") {
            if (releaseSigningConfigured) {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release {
            val releaseBackendUrl = configuredReleaseBackendUrl ?: "https://invalid.invalid/"
            val normalizedReleaseBackendUrl = releaseBackendUrl.trimEnd('/') + "/"
            require(normalizedReleaseBackendUrl.startsWith("https://")) {
                "RELEASE_BACKEND_URL must use HTTPS"
            }
            val releaseWebSocketUrl = normalizedReleaseBackendUrl.replaceFirst("https://", "wss://") + "api/v1/ws"
            buildConfigField("String", "BACKEND_URL", "\"$normalizedReleaseBackendUrl\"")
            buildConfigField("String", "WEBSOCKET_URL", "\"$releaseWebSocketUrl\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = true
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }
}

if (gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }) {
    val releaseUrl = configuredReleaseBackendUrl
        ?: throw GradleException("RELEASE_BACKEND_URL is required for release builds")
    require(releaseUrl.trimEnd('/').startsWith("https://")) {
        "RELEASE_BACKEND_URL must use HTTPS"
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)
  
  coreLibraryDesugaring(libs.desugar.jdk.libs)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.paging.runtime.ktx)
  implementation(libs.androidx.paging.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // Networking
  implementation(libs.retrofit)
  implementation(libs.retrofit.converter.gson)
  implementation(libs.okhttp)
  implementation(libs.okhttp.logging)

  // DataStore
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.security.crypto)

  // CameraX
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)

  // ML Kit Text Recognition (Vietnamese is included in standard latin)
  implementation(libs.play.services.mlkit.text.recognition)

  // Coil for image loading (might be useful for OCR previews)
  implementation(libs.coil.compose)

  // STOMP WebSocket for Chat
  implementation(libs.stomp.protocol.android)
  implementation(libs.rxjava)

  // Google Sign-In
  implementation(libs.play.services.auth)
}
