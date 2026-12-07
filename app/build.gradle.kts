import java.util.Base64

plugins {
  // AGP 9 provides built-in Kotlin support, so the standalone
  // org.jetbrains.kotlin.android plugin must NOT be applied (it casts AGP's
  // extension to the removed BaseExtension class). The Compose compiler plugin
  // is separate and is still required.
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
}

// Upload key for Google Play. CI passes it through environment variables (see
// .github/workflows/release.yml); locally you can set the same variables, or keep
// the keystore at <project>/my-upload-key.jks (it is git-ignored).
val uploadKeystore = file(System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks")
val hasUploadKey = uploadKeystore.exists() &&
  !System.getenv("STORE_PASSWORD").isNullOrBlank() &&
  !System.getenv("KEY_PASSWORD").isNullOrBlank()

android {
  // The Kotlin package stays com.aistudio.khmercalendar; the Play Store ID is applicationId.
  namespace = "com.aistudio.khmercalendar"
  compileSdk = 36

  defaultConfig {
    // Permanent Google Play ID: it can never change once the app is published.
    applicationId = "com.sophanit.khmercalender"
    minSdk = 24
    targetSdk = 36
    // Increase versionCode by 1 for every upload to Play; versionName is what users see.
    versionCode = 3
    versionName = "1.0.2"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      storeFile = uploadKeystore
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      val keystoreFile = file("${rootDir}/debug.keystore")
      val base64File = file("${rootDir}/debug.keystore.base64")
      if (!keystoreFile.exists() && base64File.exists()) {
        val bytes = Base64.getMimeDecoder().decode(base64File.readText())
        keystoreFile.writeBytes(bytes)
      }
      storeFile = keystoreFile
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Sign with the upload key when it and its passwords are available.
      // Without them (a fresh clone, CI without secrets) a release APK is signed
      // with the debug key so it can still be tested; such an APK cannot go to
      // Play, and building the Play bundle (bundleRelease) is refused below.
      signingConfig = if (hasUploadKey) signingConfigs.getByName("release") else signingConfigs.getByName("debugConfig")
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    isCoreLibraryDesugaringEnabled = true
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
}

// A Play bundle signed with the public debug key would be rejected by Play (or,
// as a first upload, would make that key the app's upload key). Stop before
// packaging the bundle when the upload key is missing.
val checkUploadKey = tasks.register("checkUploadKey") {
  val configured = hasUploadKey
  val keystorePath = uploadKeystore.path
  doLast {
    if (!configured) {
      throw GradleException(
        "No upload key: bundleRelease needs the keystore at $keystorePath (or KEYSTORE_PATH) " +
          "and the STORE_PASSWORD and KEY_PASSWORD environment variables. See docs/RELEASE.md."
      )
    }
  }
}
tasks.named { it == "packageReleaseBundle" || it == "signReleaseBundle" || it == "bundleRelease" }
  .configureEach { dependsOn(checkUploadKey) }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  // implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.text.google.fonts)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // Room
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  "ksp"(libs.androidx.room.compiler)

  implementation(libs.coil.compose)
  // Retrofit/Moshi/OkHttp — not yet used; re-enable when network layer is added
  // implementation(libs.converter.moshi)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.retrofit)
  // Glance — home-screen App Widget written in Compose-style code
  implementation(libs.glance.appwidget)
  // On-device text recognition (bundled model) for importing a roster photo
  implementation(libs.mlkit.text.recognition)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  coreLibraryDesugaring(libs.desugar.jdk.libs)
  // implementation(libs.play.services.location)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.work.testing)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Logging interceptor — debug only to keep it out of release APK
  debugImplementation(libs.logging.interceptor)
  // KSP processors — only needed if Room or Moshi codegen are active
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
