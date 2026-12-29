# Workshop 0.1.4 — verified host build

## Results
- Gradle 9.3.1, AGP 9.1.1, JDK 21, Android SDK 36.1, Build Tools 36.1.0.
- Final :app:assembleDebug :app:testDebugUnitTest: BUILD SUCCESSFUL in 52s (194 actionable tasks, 39 executed, 155 up-to-date).
- 17 tests passed, zero failures, errors or skips: seven shared engine tests, three recursive authoring, three expressive environment (screen/surface paths, save/reopen, bounds, undo, branching and repeat), two source archive, one Robolectric example and one original example.
- Independent direct JVM run of actual engine source with equivalent JSON implementation: 13 tests passed.
- Real signed authoring APK verified by apksigner v2 and zipalign -c -P 16 4. Native visual runner, native Java source build template and SDK API stubs embedded byte-for-byte from final build inputs.
- Existing native export packager exercised with actual 0.1.4 runner and a temporary v3 project; exact embedded project, DEX, package ID, signature and alignment verified. Temporary smoke output not included as user application.
- Workshop-0.1.4-preview.apk: 73,857,005 bytes, SHA-256 07bebef55022034d27427b473d8de7407e03fe22caff15536fc28afd9c01a4e3; package com.aistudio.workshop.mkpzqr.preview014; versionCode 5, versionName 0.1.4; minimum API 24. Distinct preview ID preserves earlier installations.
- No private signing keys, SDK, transient proxy settings or caches are delivered in source archive.

## Acceptance remaining
No connected Android device or accelerated emulator was available. Real touch interactions, appearance/gesture discoverability, process restart, AndroidKeyStore signing, native install and offline execution must be tested on a physical device. Host build and engine tests are not device acceptance. Follow EXPRESSIVE-ENVIRONMENT.md. No drawing app is supplied; the user constructs their own. Previous versions remain intact.
