# Workshop 0.1.5 — verification record

## Host environment
- Verified Gradle 9.3.1 archive and complete Temurin JDK 21.0.13.1+2 using their published SHA-256 checksums.
- Verified official Android command-line tools archive against Google's published SHA-1. Installed SDK Platform 36.1, Build Tools 36.1.0 and Platform Tools via Android CLI with metrics disabled. SDK license acceptance authorized by Alexandria. The SDK XML schema warning did not prevent task execution.
- Kept the existing AGP 9.1.1, Kotlin 2.4.21, Compose BOM and dependency catalog intact. No new dependencies in the application or runners.

## Independent checks
- Direct JVM compilation of the actual engine with Kotlin 2.2.21 (bundled with Gradle) and compatible org.json implementation; 17 JUnit tests passed, zero failures. Includes 4 new Workshop015Test cases and 13 existing engine/recursive/expressive tests. Robolectric annotations removed only in temporary copies for the independent harness, not from the delivered tests.
- Existing APK packager Java test: 10 checks passed.
- Existing SourceArchive standalone Java test: 9 checks passed.
- NativeSourcePackTest compiled the original Java Activity with ECJ/D8 and replaced DEX in the real newly built native source template.
- Historical JSON fixture SHA-256 checks: 3 of 3 matched.

## Device boundaries
ADB device list empty; no /dev/kvm. Device install, launch, actual pointer interactions, persistence across process restart, and AndroidKeyStore signing/install not tested. Verify using the procedures in WORKSHOP-0.1.5.md.

## Final Android build
- Gradle :app:assembleDebug :app:testDebugUnitTest: BUILD SUCCESSFUL in 2m 50s (194 actionable tasks: 120 executed, 9 from cache, 65 up-to-date).
- 21 Android Gradle unit tests passed (0 failures, 0 errors, 0 skipped); includes 4 new 0.1.5 regression cases. Runtime and both native export templates compiled.
- Authoring APK: 63,530,174 bytes; SHA-256 9b8d4f3c1f9678c2d080d9279e4adacc937b1b82444a798576da359db7ac9477.
- Package com.aistudio.workshop.mkpzqr.preview015; versionCode 6, versionName 0.1.5; minimum API 24, target API 36. INTERNET permission retained for optional HTTPS source import; no new runtime permission or dependency.
- Verified authoring APK signature v2 with apksigner, and zipalign -c -P 16 4. All three embedded build inputs byte-matched their actual compiled/installed originals:
  - runner-template.apk: 10,804,534 bytes; SHA-256 fd5caeb9205f81ea6c0443378a5fcf72747fff01af7cbf1b47b072fc25dccc2d
  - source-template.apk: 680,403 bytes; SHA-256 77e6981bdb672cb3fcec669fd2bbe1d4466bc5510efc9564aae25e3014783f87
  - android-stubs.jar: 27,906,008 bytes; SHA-256 2981111371989ae7141868d6162070c89f0f1d505f66ac9dc7fdfd4d8c744264
- Exercised real visual runner packaging with a synthetic v4 project: project asset bytes and native runner DEX preserved; package identity, API bounds, v2/v3 signatures and 16 KiB alignment verified. The synthetic native Java source output was also aligned, signed, and verified. Temporary smoke-test APKs and signing keys are not distributed.
- Gradle reported nonblocking SDK XML version and native strip warnings. Device runtime acceptance remains unperformed, as described above. No claims about physical multi-touch or installation beyond host package verification.
