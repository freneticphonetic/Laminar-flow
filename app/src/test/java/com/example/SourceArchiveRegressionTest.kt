package com.example

import com.example.source.SourceArchive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test
class SourceArchiveRegressionTest {
  private fun zip(vararg entries: Pair<String,String>): ByteArray {
    val bytes=ByteArrayOutputStream()
    ZipOutputStream(bytes).use { z -> entries.forEach{(path,text)->z.putNextEntry(ZipEntry(path));z.write(text.toByteArray());z.closeEntry()} }
    return bytes.toByteArray()
  }
  @Test fun importEditAndExportPreservesSource() {
    val temp=Files.createTempDirectory("workspace-test").toFile()
    try {
      val root=java.io.File(temp,"repo")
      SourceArchive.extract(ByteArrayInputStream(zip("root/settings.gradle.kts" to "original","root/app/src/main/AndroidManifest.xml" to "<manifest/>")),root)
      assertEquals("root",SourceArchive.gradleRoot(root))
      val path=SourceArchive.resolve(root,"root/settings.gradle.kts")
      SourceArchive.writeText(path,"changed")
      val out=ByteArrayOutputStream();SourceArchive.pack(root,out)
      val restored=java.io.File(temp,"restored")
      SourceArchive.extract(ByteArrayInputStream(out.toByteArray()),restored)
      assertEquals("changed",SourceArchive.readText(SourceArchive.resolve(restored,"root/settings.gradle.kts")))
    } finally {temp.deleteRecursively()}
  }
  @Test fun rejectsTraversal() {
    val temp=Files.createTempDirectory("workspace-test").toFile()
    try { assertThrows(java.io.IOException::class.java){SourceArchive.extract(ByteArrayInputStream(zip("../bad" to "no")),temp)} } finally {temp.deleteRecursively()}
  }
}
