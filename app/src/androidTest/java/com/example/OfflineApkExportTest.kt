package com.example

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.build.OfflineApkBuilder
import com.example.build.ApkTemplatePacker
import com.example.engine.StarterTemplates
import com.example.engine.ProjectSerializer
import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineApkExportTest {
  @Test fun templatePackagesAndSignsAnIndependentProject() {
    assumeTrue(Build.VERSION.SDK_INT >= 26)
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val project = StarterTemplates.createApplicationStarter("Test App").copy(id = "export-regression")
    val apk = File(context.cacheDir, "export-regression.apk")
    try {
      OfflineApkBuilder.build(context, project, apk)
      val packageInfo = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
      assertEquals(ApkTemplatePacker.packageFor(project.id), packageInfo?.packageName)
      ZipFile(apk).use { zip ->
        val json = zip.getInputStream(zip.getEntry("assets/project.json")).bufferedReader().use { it.readText() }
        assertEquals(project.id, ProjectSerializer.fromJson(json).id)
      }
    } finally { apk.delete() }
  }
}
