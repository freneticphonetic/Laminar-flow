plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}
android {
  namespace = "com.workshop.runner"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  buildToolsVersion = "36.1.0"
  defaultConfig {
    applicationId = "com.workshop.export.p00000000000000000000000000000000"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "0.1.6"
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures { compose = true }
  // Native libraries may be compressed in the offline repackaging step.
  packaging { jniLibs { useLegacyPackaging = true } }
  buildTypes { release { isMinifyEnabled = false } }
}
dependencies { implementation(project(":runtime")) }
