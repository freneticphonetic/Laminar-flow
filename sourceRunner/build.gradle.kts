plugins { alias(libs.plugins.android.application) }
android {
  namespace = "com.workshop.source"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  buildToolsVersion = "36.1.0"
  defaultConfig {
    applicationId = "com.workshop.export.p00000000000000000000000000000000"
    minSdk = 26
    targetSdk = 36
    versionCode = 1
    versionName = "0.1.5"
  }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
  buildTypes { release { isMinifyEnabled = false } }
}
