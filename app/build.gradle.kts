import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }
  buildToolsVersion = "36.1.0"

  defaultConfig {
    applicationId = "com.aistudio.workshop.mkpzqr"
    minSdk = 24
    targetSdk = 36
    versionCode = 7
    versionName = "0.1.6"
    manifestPlaceholders["appLabel"] = "Workshop"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  packaging { resources.excludes.addAll(listOf("META-INF/INDEX.LIST", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "META-INF/DEPENDENCIES")) }
  signingConfigs {
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }
  buildTypes {
    debug {
      applicationIdSuffix = ".preview016"
      manifestPlaceholders["appLabel"] = "Workshop 0.1.6"
      signingConfig = signingConfigs.getByName("debugConfig")
    }
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

dependencies {
  implementation(project(":runtime"))
  implementation("org.eclipse.jdt.core.compiler:ecj:4.6.1")
  implementation("com.android.tools:r8:8.3.37")
  implementation("com.android.tools.build:apksig:" + libs.versions.agp.get())
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)

  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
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
}


// AGP 9 requires generated assets to be connected with the Variant API.
abstract class BundleRunnerTemplate : DefaultTask() {
  @get:InputFile abstract val templateApk: RegularFileProperty
  @get:InputFile abstract val nativeTemplate: RegularFileProperty
  @get:InputFile abstract val androidStubs: RegularFileProperty
  @get:OutputDirectory abstract val outputDirectory: DirectoryProperty
  @TaskAction fun bundle() {
    val target = outputDirectory.file("runner-template.apk").get().asFile
    target.parentFile.mkdirs()
    templateApk.get().asFile.copyTo(target, overwrite = true)
    nativeTemplate.get().asFile.copyTo(outputDirectory.file("source-template.apk").get().asFile, overwrite = true)
    androidStubs.get().asFile.copyTo(outputDirectory.file("android-stubs.jar").get().asFile, overwrite = true)
  }
}
val bundleRunnerTemplate by tasks.registering(BundleRunnerTemplate::class) {
  dependsOn(":runner:assembleRelease", ":sourceRunner:assembleRelease")
  templateApk.set(project(":runner").layout.buildDirectory.file("outputs/apk/release/runner-release-unsigned.apk"))
  nativeTemplate.set(project(":sourceRunner").layout.buildDirectory.file("outputs/apk/release/sourceRunner-release-unsigned.apk"))
  androidStubs.set(androidComponents.sdkComponents.bootClasspath.map { files -> files.first { it.asFile.name == "android.jar" } })
  outputDirectory.set(layout.buildDirectory.dir("generated/runnerAssets"))
}
androidComponents.onVariants { variant ->
  variant.sources.assets?.addGeneratedSourceDirectory(bundleRunnerTemplate, BundleRunnerTemplate::outputDirectory)
}
