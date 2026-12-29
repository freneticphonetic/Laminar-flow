package com.example.build

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.example.engine.ProjectSerializer
import com.example.engine.WorkshopProject
import java.io.File
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date
import javax.security.auth.x500.X500Principal

/** Creates an independent APK with the same native runtime as the editor preview. */
object OfflineApkBuilder {
  fun build(context: Context, project: WorkshopProject, output: File) {
    require(Build.VERSION.SDK_INT >= 26) { "APK export requires Android 8 or newer." }
    val work = File(context.cacheDir, "apk-build-" + java.util.UUID.randomUUID()).apply { mkdirs() }
    try {
      val template = File(work, "template.apk")
      context.assets.open("runner-template.apk").use { input -> template.outputStream().use { input.copyTo(it) } }
      val unsigned = File(work, "unsigned.apk")
      val expectedPackage = ApkTemplatePacker.packageFor(project.id)
      ApkTemplatePacker.pack(template, unsigned, project.id, project.name,
        ProjectSerializer.toJson(project).toByteArray(Charsets.UTF_8))
      signAndVerify(context, unsigned, output, expectedPackage, 24)
    } catch (e: Exception) {
      output.delete()
      throw e
    } finally { work.deleteRecursively() }
  }
  fun signAndVerify(context: Context, unsigned: File, output: File, expectedPackage: String, minSdk: Int) {
    val alias = "workshop-export-" + expectedPackage.substringAfterLast('.')
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    if (!store.containsAlias(alias)) {
      val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
      generator.initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
        .setKeySize(2048)
        .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
        .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
        .setCertificateSubject(X500Principal("CN=Workshop project"))
        .setCertificateSerialNumber(java.math.BigInteger.ONE)
        .setCertificateNotBefore(Date(System.currentTimeMillis() - 86400000L))
        .setCertificateNotAfter(Date(System.currentTimeMillis() + 25L * 365 * 86400000L))
        .build())
      generator.generateKeyPair()
    }
    val key = store.getKey(alias, null) as PrivateKey
    val cert = store.getCertificate(alias) as X509Certificate
    val signer = ApkSigner.SignerConfig.Builder("Workshop", key, listOf(cert)).build()
    ApkSigner.Builder(listOf(signer))
      .setInputApk(unsigned).setOutputApk(output)
      .setMinSdkVersion(minSdk)
      .setV1SigningEnabled(false).setV2SigningEnabled(true)
      .setV3SigningEnabled(false).build().sign()
    val result = ApkVerifier.Builder(output).setMinCheckedPlatformVersion(minSdk).build().verify()
    check(result.isVerified && result.isVerifiedUsingV2Scheme) { "APK signature verification failed: ${result.errors}" }
    val info = context.packageManager.getPackageArchiveInfo(output.absolutePath, 0)
    check(info?.packageName == expectedPackage) { "APK package identity verification failed." }
  }
}
