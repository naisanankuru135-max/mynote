import java.net.URI
import java.security.MessageDigest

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
    versionCode = 50
    versionName = "7.6.0"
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
      isMinifyEnabled = providers.gradleProperty("mynoteR8Trial").orNull == "true"
      isShrinkResources = isMinifyEnabled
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
    buildConfig = true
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
fun verifySherpa(file: File) {
  val digest = MessageDigest.getInstance("SHA-256")
  file.inputStream().use { stream ->
    val block = ByteArray(65536)
    while (true) {
      val count = stream.read(block)
      if (count < 0) break
      digest.update(block, 0, count)
    }
  }
  check(digest.digest().joinToString("") { "%02x".format(it) } ==
    "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087") {
    "sherpa-onnx AAR checksum mismatch"
  }
}
if (!sherpaOnnxAarFile.exists()) {
  sherpaOnnxAarFile.parentFile.mkdirs()
  val aarUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/$sherpaOnnxAarName"
  val tmpAar = file("libs/$sherpaOnnxAarName.tmp")
  logger.lifecycle("Downloading $sherpaOnnxAarName from GitHub Releases...")
  URI(aarUrl).toURL().openStream().use { input ->
    tmpAar.outputStream().use { output -> input.copyTo(output) }
  }
  verifySherpa(tmpAar)
  if (!tmpAar.renameTo(sherpaOnnxAarFile)) {
    tmpAar.copyTo(sherpaOnnxAarFile, overwrite = true)
    tmpAar.delete()
  }
}

verifySherpa(sherpaOnnxAarFile)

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

  implementation(libs.pdfbox.android)
  implementation(libs.androidx.window)
}
