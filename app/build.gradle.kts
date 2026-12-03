plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
  val baseVersionName = "0.1.0"
  val appVersionName = System.getenv("APP_VERSION")
    ?.trim()
    ?.removePrefix("v")
    ?.takeIf { it.isNotEmpty() }
    ?: baseVersionName

  defaultConfig {
    applicationId = "com.aistudio.kernovm.rkvmpq"
    minSdk = 24
    targetSdk = 36
    versionCode = runNumber
    versionName = appVersionName
    buildConfigField("int", "BUILD_NUMBER", "$runNumber")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Release signing keystore is NEVER committed to the repo.
  // Provide it externally via KEYSTORE_PATH (+ STORE_PASSWORD / KEY_PASSWORD, optional KEY_ALIAS).
  val releaseKeystorePath = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
  val releaseKeystoreFile = releaseKeystorePath?.let { file(it) }?.takeIf { it.exists() }

  signingConfigs {
    create("release") {
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
      // Only set storeFile when KEYSTORE_PATH is provided and the file exists;
      // never fall back to a keystore committed in the repo. No default passwords.
      if (releaseKeystoreFile != null) {
        storeFile = releaseKeystoreFile
      }
    }
    // No custom debugConfig: debug builds use Android's default debug keystore
    // (~/.android/debug.keystore) via signingConfigs.getByName("debug").
  }

  buildTypes {
    release {
      isCrunchPngs = false
      // K-11: shrink + obfuscate release builds. Keep rules ship in app/proguard-rules.pro
      // (applied below); Room and Compose need keep rules there for reflection/generated code.
      isMinifyEnabled = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Only assign release signing when a keystore is explicitly provided via KEYSTORE_PATH
      // and exists; otherwise leave unsigned (null) rather than silently using a committed key.
      if (releaseKeystoreFile != null) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
    debug {
      // Android default debug keystore (~/.android/debug.keystore); no committed/generated custom key.
      signingConfig = signingConfigs.getByName("debug")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// K-5: export Room schemas; app/schemas is intentionally committed (NOT gitignored).
ksp {
  arg("room.schemaLocation", "${projectDir}/schemas")
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.okhttp)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
