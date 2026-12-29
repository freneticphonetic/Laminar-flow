# Workshop 0.1.6 — build and verification

Frenetic Research · December 23, 2026

## Input and build
- Baseline: Workshop 0.1.5 source archive, SHA-256 299abeaceed197088e90fd3ded87c0ba763dc72ef8e4666419f4c1be927a5894.
- Recovered pinned Gradle and JDK 21 distributions, Android SDK platform/build tools 36.1; verified distribution checksums. Android SDK terms accepted with user's authorization. No SDK or signing keys included in source.
- Final Gradle :app:assembleDebug :app:testDebugUnitTest offline rebuild: successful.
- APK package com.aistudio.workshop.mkpzqr.preview016, version 0.1.6, versionCode 7, min SDK 24, target SDK 36.
- APK size: 74,054,742 bytes. SHA-256: c3faaec6b4d6444c21d6acddc9851181279de49ba84dd7131e0cac128e8acf3a.
- APK Signature Scheme v2 verified, Android debug certificate SHA-256 7cf9900e6e14ed73acea6ef5da57b6df1e9cb1a1e9f70a5283f085d4a5dabb1d. zipalign verification passed. This is a separate debug preview, not a production-signed upgrade.

## Checks performed
- Final Android Gradle unit tests: 29 passed, zero failures/errors/skips (includes eight new regression tests).
- Independent direct JVM tests: 25 passed. Temporary host-only harness stripped Robolectric runner annotations, with fixtures resolved from the original test resources; it did not modify the distributed test source.
- Java packager checks: 10 passed. Source archive checks: 9 passed.
- Three historical My Paint JSON fixtures match their preserved SHA-256 digests.
- Both embedded APK templates exactly match the generated release templates byte-for-byte.
- Final runner packaging: actual inventory model embedded byte-for-byte, native runtime DEX unchanged; resulting host test APK aligned and v2/v3 signature verified. Exported runner does not request INTERNET.
- Final native Java packaging: compiled HelloActivity using ECJ and D8; patched actual source template, signed and aligned; v2/v3 verified. Native source template remains version 0.1.5; this was a regression check, not a rewrite.
- License assets checked byte-for-byte against the APK and runner. App contains 88 resolved external artifacts and separate SDK-stub entries; native JSON runner contains 56 external artifacts (see docs/PROVENANCE-0.1.6.md). No new third-party dependency or source copied from audited reference projects.

## Limits and next checks
No connected physical device or usable hardware-accelerated emulator. No assertion that the visual UI, gesture behavior, Android on-device export, data migration/persistence through actual process death, or standalone app execution has passed hands-on acceptance. Host packaging used temporary signing keys, not the phone's existing keys. Follow the device acceptance checklist in docs/WORKSHOP-0.1.6.md and keep 0.1.5 installed so its private signing keys and editable projects remain accessible. The provenance inventory is not a comprehensive legal certification; upstream repackaged protobuf revision remains unverified.
