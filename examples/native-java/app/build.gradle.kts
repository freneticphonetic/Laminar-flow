// Illustrative source module. Workshop's restricted builder compiles Java directly, not Gradle.
plugins { id("com.android.application") version "9.1.1" }
android {
  namespace = "com.example.hello"
  compileSdk = 36
  defaultConfig { applicationId = "com.example.hello"; minSdk = 26; targetSdk = 36; versionCode = 1; versionName = "1.0" }
}
