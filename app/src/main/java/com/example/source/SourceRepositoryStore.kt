package com.example.source

import android.content.Context
import com.android.apksig.ApkVerifier
import android.os.Build
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.Properties
import java.util.UUID

data class SourceProject(val id: String, val name: String, val gradleRoot: String, val source: File, val folder: File) {
  val apk: File get() = File(folder, "latest.apk")
}

class SourceRepositoryStore(private val context: Context) {
  private val base = File(context.filesDir, "source-projects").apply { mkdirs() }
  fun list(): List<SourceProject> = base.listFiles().orEmpty().mapNotNull { folder ->
    runCatching {
      val props = Properties().apply { File(folder, "project.properties").inputStream().use { load(it) } }
      SourceProject(folder.name, props.getProperty("name"), props.getProperty("gradleRoot", ""), File(folder,"source"),folder)
    }.getOrNull()
  }.sortedBy { it.name.lowercase() }

  fun importZip(input: InputStream, name: String): SourceProject {
    val id = UUID.randomUUID().toString()
    val folder = File(base,id)
    val source = File(folder,"source")
    try {
      SourceArchive.extract(input,source)
      val gradleRoot = SourceArchive.gradleRoot(source)
      val title = name.substringBeforeLast('.').ifBlank { "Android project" }.take(100)
      val props = Properties().apply { setProperty("name",title);setProperty("gradleRoot",gradleRoot) }
      File(folder,"project.properties").outputStream().use { props.store(it,null) }
      return SourceProject(id,title,gradleRoot,source,folder)
    } catch(e: Exception) { folder.deleteRecursively();throw e }
  }

  fun importUrl(raw: String): SourceProject {
    val parsed=URL(raw.trim())
    require(parsed.protocol=="https" && parsed.userInfo==null) { "Enter an HTTPS repository or ZIP URL" }
    val segments=parsed.path.trim('/').split('/')
    val github = parsed.host.equals("github.com",true) && segments.size==2
    val name=if(github) segments.last().removeSuffix(".git") else segments.lastOrNull()?.ifBlank { "Android project" } ?: "Android project"
    var target=if(github) URL("https://api.github.com/repos/${segments.first()}/${name}/zipball") else parsed
    repeat(6) {
      require(target.protocol=="https" && target.userInfo==null) { "Only HTTPS downloads are supported" }
      val conn=(target.openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects=false;connectTimeout=15000;readTimeout=60000
        setRequestProperty("User-Agent","Workshop/0.1.2")
      }
      try {
        val status=conn.responseCode
        if(status in 300..399) {
          target=URL(target,conn.getHeaderField("Location") ?: error("Invalid redirect"))
        } else {
          require(status==200) { "Download failed: HTTP $status" }
          return conn.inputStream.use { importZip(it,name) }
        }
      } finally { conn.disconnect() }
    }
    error("Too many redirects")
  }

  fun saveText(project: SourceProject, path: String, text: String) {
    SourceArchive.writeText(SourceArchive.resolve(project.source,path),text)
    project.apk.delete() // invalidate stale builds
  }
  fun export(project: SourceProject, output: OutputStream) = SourceArchive.pack(project.source,output)
  fun build(project: SourceProject) {
    SourceNativeBuilder.build(context,project)
  }
}
