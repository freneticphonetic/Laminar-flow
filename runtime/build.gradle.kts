plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.compose)
}
android {
  namespace = "com.example.runtime"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  buildToolsVersion = "36.1.0"
  defaultConfig { minSdk = 24 }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures { compose = true }
}
dependencies {
  api(platform(libs.androidx.compose.bom))
  api(libs.androidx.activity.compose)
  api(libs.androidx.compose.material.icons.core)
  api(libs.androidx.compose.material.icons.extended)
  api(libs.androidx.compose.material3)
  api(libs.androidx.compose.ui)
  api(libs.androidx.compose.ui.graphics)
  api(libs.androidx.core.ktx)
  api(libs.kotlinx.coroutines.android)
}
