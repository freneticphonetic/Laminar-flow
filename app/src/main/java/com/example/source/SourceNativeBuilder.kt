package com.example.source

import android.content.Context
import com.example.build.ApkTemplatePacker
import com.example.build.OfflineApkBuilder
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

data class NativeSourceProfile(val entryClass: String, val javaFiles: List<File>)

/** Initial deliberately restricted source profile. All imported bytes remain intact even when unsupported. */
object SourceNativeBuilder {
  private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
  fun inspect(project: SourceProject): NativeSourceProfile {
    val root = SourceArchive.resolve(project.source,project.gradleRoot)
    val sourceSets = root.walkTopDown().filter { it.isDirectory && it.name == "main" && it.parentFile?.name == "src" && File(it,"AndroidManifest.xml").isFile }.toList()
    require(sourceSets.size==1) {"Local build currently supports one Android application module."}
    val main=sourceSets.single()
    val module = requireNotNull(main.parentFile?.parentFile) {"Invalid source-set path"}
    require(!main.walkTopDown().any { it.isFile && it.extension=="kt" }) {"Kotlin/Compose source is not supported by the initial local Java compiler."}
    require(!File(main,"res").walkTopDown().any { it.isFile } && !File(main,"assets").walkTopDown().any { it.isFile } && !File(main,"jniLibs").walkTopDown().any { it.isFile }) {"Local Java profile requires programmatic UI without custom resources, assets or native libraries."}
    require(!module.walkTopDown().any { it.isFile && it.extension in setOf("aar","jar") && it.parentFile?.name=="libs" }) {"External library dependencies are not supported by the local Java profile."}
    val xml=SourceArchive.readText(File(main,"AndroidManifest.xml"))
    require(!xml.contains("<!DOCTYPE",ignoreCase=true)) {"DTD is not supported"}
    val factory=DocumentBuilderFactory.newInstance().apply {
      isNamespaceAware=true
      runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl",true) }
      runCatching { setFeature("http://xml.org/sax/features/external-general-entities",false) }
      runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities",false) }
      isExpandEntityReferences=false
    }
    val doc=factory.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(xml)))
    for(tag in listOf("uses-permission","uses-permission-sdk-23","service","provider","receiver","activity-alias","uses-feature","uses-library","meta-data"))
      require(doc.getElementsByTagName(tag).length == 0) {"Local Java profile cannot preserve manifest element <$tag>."}
    val apps=doc.getElementsByTagName("application")
    require(apps.length==1) {"An application manifest is required."}
    require((apps.item(0) as org.w3c.dom.Element).getAttributeNS(ANDROID_NS,"name").isBlank()) { "Custom Application classes are not supported." }
    val activities=doc.getElementsByTagName("activity")
    require(activities.length==1) {"Local Java profile supports exactly one activity."}
    val activity=activities.item(0) as org.w3c.dom.Element
    val actions=activity.getElementsByTagName("action")
    val cats=activity.getElementsByTagName("category")
    require((0 until actions.length).any { (actions.item(it) as org.w3c.dom.Element).getAttributeNS(ANDROID_NS,"name")=="android.intent.action.MAIN" } &&
      (0 until cats.length).any { (cats.item(it) as org.w3c.dom.Element).getAttributeNS(ANDROID_NS,"name")=="android.intent.category.LAUNCHER" }) {"A MAIN/LAUNCHER activity is required."}
    val rawName=activity.getAttributeNS(ANDROID_NS,"name")
    val sources=File(main,"java").walkTopDown().filter { it.isFile && it.extension=="java" }.toList()
    require(sources.isNotEmpty() && sources.size<=300) {"Local Java profile requires 1–300 .java source files."}
    val namespace=doc.documentElement.getAttribute("package").ifBlank {
      val text=listOf(File(module,"build.gradle.kts"),File(module,"build.gradle")).firstOrNull { it.isFile }?.readText().orEmpty()
      Regex("""namespace\s*(?:=\s*)?["']([^"']+)["']""").find(text)?.groupValues?.get(1).orEmpty()
    }
    val entryClass=if(rawName.startsWith(".")) namespace+rawName else if(!rawName.contains('.')) "$namespace.$rawName" else rawName
    require(entryClass.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+"))) {"Cannot determine launcher class."}
    return NativeSourceProfile(entryClass,sources)
  }
  fun build(context: Context, project: SourceProject) {
    val profile = inspect(project)
    val workDir = File(context.cacheDir, "native-src-${System.nanoTime()}").apply { mkdirs() }
    try {
      val androidJar = File(workDir, OfflineApkBuilder.ANDROID_STUBS_ASSET)
      val template = File(workDir, OfflineApkBuilder.SOURCE_TEMPLATE_ASSET)
      OfflineApkBuilder.copyAsset(context, OfflineApkBuilder.ANDROID_STUBS_ASSET, androidJar)
      OfflineApkBuilder.copyAsset(context, OfflineApkBuilder.SOURCE_TEMPLATE_ASSET, template)

      val dexFiles = NativeJavaCompiler.compile(
        androidJar,
        File(workDir, "compile").apply { mkdirs() },
        profile.javaFiles,
        profile.entryClass,
      )

      val unsigned = File(workDir, "unsigned.apk")
      val metadataJson = "{\"id\":\"${project.id.replace("\"", "")}\",\"name\":\"${project.name.replace("\"", "")}\"}".toByteArray(Charsets.UTF_8)
      ApkTemplatePacker.packWithDex(template, unsigned, project.id, project.name, metadataJson, dexFiles)

      OfflineApkBuilder.signAndVerify(unsigned, project.apk, minSdkVersion = 26)
    } finally {
      workDir.deleteRecursively()
    }
  }
}
