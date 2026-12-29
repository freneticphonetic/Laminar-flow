package com.example
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.source.SourceRepositoryStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class LocalSourceBuildTest {
  @Test fun compilesAndSignsJavaActivityOnDevice() {
    val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    val out=ByteArrayOutputStream()
    ZipOutputStream(out).use { z ->
      mapOf(
        "settings.gradle" to "rootProject.name='NativeTest'",
        "app/src/main/AndroidManifest.xml" to """<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.nativeapp"><application><activity android:name=".MainActivity" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity></application></manifest>""",
        "app/src/main/java/com/example/nativeapp/MainActivity.java" to "package com.example.nativeapp; public class MainActivity extends android.app.Activity {}"
      ).forEach { (p,v)->z.putNextEntry(ZipEntry(p));z.write(v.toByteArray());z.closeEntry() }
    }
    val store=SourceRepositoryStore(ctx)
    val project=store.importZip(ByteArrayInputStream(out.toByteArray()),"NativeTest.zip")
    try {store.build(project);assertTrue(project.apk.isFile)} finally {project.folder.deleteRecursively()}
  }
}
