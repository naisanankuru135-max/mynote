import java.net.URI

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.mynote.app"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.mynote.app"
    minSdk = 26
    targetSdk = 36
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    versionCode = 23
    versionName = "5.5.3"
  }

  buildTypes {
    debug {
      if (providers.gradleProperty("mynotePreview").orNull == "true") {
        applicationIdSuffix = ".preview"
        versionNameSuffix = "-preview"
        sourceSets.getByName("debug").res.srcDir("src/preview/res")
      }
    }
    release {
      // Opt in only for local updates to the existing sideloaded builds.
      if (providers.gradleProperty("mynoteLocalUpdate").orNull == "true") {
        signingConfig = signingConfigs.getByName("debug")
      }
      // Keep release code and resources intact for the startup compatibility build.
      isMinifyEnabled = false
      isShrinkResources = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "/META-INF/DEPENDENCIES"
      excludes += "/META-INF/LICENSE*"
      excludes += "/META-INF/NOTICE*"
    }
  }
  testOptions {
    unitTests.isIncludeAndroidResources = true
    unitTests.isReturnDefaultValues = true
    unitTests.all {
      it.maxHeapSize = "1536m"
    }
  }
}

kotlin {
  jvmToolchain(21)
}

val sherpaOnnxVersion = "2.0.4"
val sherpaOnnxAarName = "sherpa-onnx-static-link-onnxruntime-$sherpaOnnxVersion.aar"
val sherpaOnnxAarFile = file("libs/$sherpaOnnxAarName")
if (!sherpaOnnxAarFile.exists() || sherpaOnnxAarFile.length() < 10_000_000L) {
  sherpaOnnxAarFile.parentFile.mkdirs()
  val aarUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/$sherpaOnnxAarName"
  val tmpAar = file("libs/$sherpaOnnxAarName.tmp")
  logger.lifecycle("Downloading $sherpaOnnxAarName from GitHub Releases...")
  URI(aarUrl).toURL().openStream().use { input ->
    tmpAar.outputStream().use { output -> input.copyTo(output) }
  }
  if (!tmpAar.renameTo(sherpaOnnxAarFile)) {
    tmpAar.copyTo(sherpaOnnxAarFile, overwrite = true)
    tmpAar.delete()
  }
}

dependencies {
  implementation(files("libs/$sherpaOnnxAarName"))
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)
  testImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  // Ink & low-latency stylus
  implementation(libs.androidx.ink.authoring)
  implementation(libs.androidx.ink.authoring.android)
  implementation(libs.androidx.ink.authoring.compose)
  implementation(libs.androidx.ink.brush)
  implementation(libs.androidx.ink.brush.compose)
  implementation(libs.androidx.ink.geometry)
  implementation(libs.androidx.ink.geometry.compose)
  implementation(libs.androidx.ink.nativeloader)
  implementation(libs.androidx.ink.rendering)
  implementation(libs.androidx.ink.storage)
  implementation(libs.androidx.ink.strokes)
  implementation(libs.androidx.input.motionprediction)
  // Serialization
  implementation(libs.kotlinx.serialization.json)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Robolectric, Compose UI test
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.compose.ui.test.manifest)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // ML Kit Digital Ink Recognition & Document Scanner
  implementation(libs.mlkit.digital.ink.recognition)
  implementation(libs.play.services.mlkit.document.scanner)

  // Google Drive OAuth AuthorizationClient & PdfBox-Android (v2.1.0)
  implementation(libs.play.services.auth)
  implementation(libs.pdfbox.android)
  implementation(libs.androidx.window)
}
