# AGENTS.md — Laminar Flow

Repository-wide development instructions for human and automated contributors.

## Architectural preservation

Do not remove our fucking shit. — Architectural Preservation Principle, December 2026.

Changes must preserve existing capabilities unless the project maintainer explicitly authorizes their removal. Do not delete, disable, stub out, degrade, or silently substitute working functionality to satisfy a build, preview environment, migration, or unrelated feature request. If a platform constraint prevents implementation, report the specific blocker and preserve the affected code.

## Project mission

Laminar Flow (formerly Workshop) is a local-first, general-purpose visual software authoring environment for Android. Its purpose is to put independent software production within reach of people who do not write code.

Simplicity is an entry point, not a ceiling. Software should be something you can make, not merely something you consume.

- Preserve user ownership of projects, data, source, and distributable applications.
- Keep authoring, execution, and native application generation available offline; network access is optional for user-selected capabilities.
- Extend the shared object, property, event, action, and relationship model with interoperable primitives, not restrictive application templates.
- Preserve the existing obsidian-plum aesthetic, navigation, and Assemble / Connect / Program / Extend interaction model. Make minor layout changes only when necessary for requested functionality.

## Native APK production is a core requirement

Preserve and maintain the complete on-device APK generation pipeline, including:

- ApkTemplatePacker.java and OfflineApkBuilder.kt.
- SourceNativeBuilder.kt and NativeJavaCompiler, including the supported local Java compilation profile.
- The app, runtime, runner, and sourceRunner modules and their build relationships.
- Runner APK templates, Android compilation stubs, generated assets, ECJ, DEX tooling (R8/D8), apksig, local signing and signature verification.
- Gradle wrapper, build scripts, template bundling tasks, manifests, required resources, and packer regression tests.

Preserve the ability to produce signed, independently installable Android APKs without a remote build service, mandatory account, or dependence on the authoring app at runtime. Keep package identity, application labels, resource alignment, project payloads, and signing integrity correct.

HTML5, JSON, and other export formats are not substitutes for native APK production. Do not replace native export with them or introduce alternative export mechanisms without authorization.

If required files are missing from an imported snapshot, inspect the authoritative repository and history, restore the original implementation where available, and verify its contracts. Do not treat unexplained file disappearance as authorization to remove a capability. Do not commit private signing keys or credentials.

## Runtime and authoring parity

Every new capability must be usable through visual authoring and execute correctly both in Workshop/Laminar Flow preview and in independently exported applications, where applicable.

Maintain media playback, local and remote files, playlists, HTTP/API integration, authentication, JSON parsing, data binding, persistent storage, drawing, layers, sprite editing, animation, collision detection, game controls, variables, expressions, timers, and custom events. Keep these freely composable across project types.

Preserve existing project formats and backward compatibility, including formats 1–6. Do not silently discard unsupported data. Use appropriate Android permissions and user-directed file selection; protect credentials and private data. Avoid unnecessary dependencies and mandatory cloud services.

## Development and verification

- Inspect existing implementation, tests, and build contracts before editing.
- Keep changes additive or behavior-preserving unless explicitly authorized otherwise. Avoid unrelated redesigns and destructive migrations.
- Review the final diff for unintended deletions, missing assets, disabled paths, and regressions.
- Run existing and new regression tests, including tests/test-packer.sh, applicable Gradle tests, and Android builds when the environment permits.
- For changes affecting export or runtime, verify actual APK packing, signing, signature verification, installation and independent execution, including new capabilities. Test offline operation where applicable.
- Never weaken tests merely to obtain a passing result. Distinguish compilation success from functional verification.
- Report actual changes, tests executed, results, and remaining blockers. Do not claim unperformed verification.
- If an external environment removes or restricts essential files, disclose the conflict promptly and preserve the project scope; do not silently adapt the project into a less capable product.

The maintainer defines the project's objectives and architectural direction. Tools and contributors serve those objectives, not the reverse.
