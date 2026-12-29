<div align="center">

<img src="docs/workshop-banner.svg" alt="Laminar Flow — The means of software production, in your pocket." width="100%">

**An independent, local-first visual software authoring environment for Android.**

*Formerly Workshop · Current build metadata: 0.1.6 preview*

[![Version](https://img.shields.io/badge/version-0.1.6_preview-76529e)](docs/WORKSHOP-0.1.6.md)
[![Platform](https://img.shields.io/badge/platform-Android-55406d)](#build-from-source)
[![License](https://img.shields.io/badge/license-MIT-55406d)](LICENSE)

[Philosophy](#philosophy) · [Authoring](#the-authoring-environment) · [Architecture](#architecture) · [Build](#build-from-source) · [Roadmap](docs/ROADMAP.md)

</div>

---

## The computer you already have

A phone is a general-purpose computer. It should also be a place where its owner can make software.

Laminar Flow (formerly Workshop) brings software construction, experimentation, execution and distribution into a native Android environment. Begin with a blank project, compose objects and their behavior, inspect the results, and build an independently installable application — without a mandatory desktop, cloud build service, account or AI dependency.

Laminar Flow is not a collection of application templates disguised as a programming environment. Its ambition is to provide reusable primitives from which applications, databases, games, documents and eventually new authoring environments can emerge.

## Philosophy

| Principle | Design commitment |
| :--- | :--- |
| **Create offline** | Local authoring and native APK generation without a required network connection. |
| **Understand** | Expose program structure, event inputs, state and execution rather than hiding behavior behind automation. |
| **Modify** | Preserve editable project definitions and imported source files. |
| **Distribute independently** | Produce native APKs that run without Laminar Flow installed. |
| **Learn by making** | Make programming concepts accessible through useful, personally authored software. |

Simplicity is an entry point, not a ceiling. The author remains responsible for creative and programmatic decisions; the environment should expand what can be expressed, not substitute its own decisions.

## The authoring environment

```mermaid
flowchart LR
    A[Assemble] --> B[Connect] --> C[Program] --> D[Extend]
    C --> E[Run and inspect]
    E --> A
    D --> F[Independent APK]
```

These are complementary perspectives, not a mandatory linear wizard.

| Perspective | Purpose |
| :--- | :--- |
| **Assemble** | Construct interfaces from objects; edit geometry, properties and relationships. |
| **Connect** | Relate data, expressions, records and object values. |
| **Program** | Compose event handlers, conditions, actions and reusable behaviors. |
| **Extend** | Export editable projects or build independently installable native applications. |

The shared vocabulary is **objects · properties · events · actions · relationships**. Drawing, inventory management and other examples exercise that vocabulary rather than defining the limits of the system.

## Current capabilities · development snapshot

- Blank projects and optional starters; native preview and local project storage.
- Direct object manipulation, exact sizing, rotation, whole-screen input and drawing.
- Touch lifecycle groups, multi-pointer event data, author-defined gesture rules and drawing undo/redo.
- Visual expressions, reusable action procedures with typed input, scoped values and persistent variables.
- Record selection, field updates, deletion, bounded iteration and formula-backed labels.
- Expandable execution trace and a shared capability registry.
- Editable JSON import/export, native APK packaging and restricted source-backed Java builds.
- First-level recursive authoring through editable canvases and object inspectors.

### Expanded composable primitives

The current development tree extends the shared authoring model with:

- **Media:** playback, transport controls, position, volume, metadata, local and remote media, and playlists.
- **Networking and data:** HTTP/API requests, configurable authentication, headers and parameters, JSON path extraction and data binding.
- **Storage:** user-selected files, import/export and persistent key-value data.
- **Drawing and games:** brushes, layers, opacity, undo/redo, pixel sprites, animation, collision detection and touch controls.
- **Behavior:** reusable actions, expressions, conditions, timers and custom events.

These are intended to compose across applications, databases, games and documents, rather than define separate restricted toolsets. The development tree includes expanded runtime and authoring code; full end-to-end acceptance of every combination, especially in independently installed APKs, remains outstanding. The application version metadata still identifies the 0.1.6 preview; this is not an announcement of a verified 0.2.0 release.

See the [0.1.6 release notes](docs/WORKSHOP-0.1.6.md) for precise implementation boundaries and device acceptance procedures. The preview is not a universal Android compiler or a complete visual programming language.

## Example projects

- [**My Paint 2.O**](examples/My-Paint-2.O.workshop.json) — independently authored by Alexandria within Workshop (now Laminar Flow); a full-screen drawing app with adjustable brush size, five colors, Save and Clear. Import the editable JSON to inspect its four objects and four event rules, run it, modify it or export an independent APK.
- [**Inventory**](examples/Inventory-0.1.6.workshop.json) — demonstrates records, expressions and reusable behaviors.

Download the project JSON and import it into Laminar Flow. These are editable examples, not required application templates.

## From project to independent application

1. Create a blank project or choose an optional starter.
2. Assemble objects, connect data and program behavior.
3. Run and inspect the application locally.
4. Choose **Extend → Build Android APK** and select an output file.
5. Install the resulting APK using Android's installer.

The native packager embeds the project in a precompiled runtime, derives a stable package ID, applies the launcher label, aligns resources, signs with a per-project Android Keystore RSA key and verifies the v2 signature and package identity. The resulting app runs independently and stores its records locally.

Keep an editable JSON copy separately from the executable. Re-exporting the same project preserves its package identity; importing as a new copy creates a new identity. On-device signing keys are non-exportable and installation-specific. Preserve the original authoring-app installation to retain update compatibility, or use a portable desktop keystore.

APK export requires API 26+. The visual runner targets API 36 and supports API 24+. Launcher labels currently have printable-ASCII and length restrictions, and exports use the Workshop icon. AAB export and Google Play publishing are not promised.

## Architecture

```mermaid
flowchart TD
    A["app · authoring workspace"] --> R["runtime · shared native engine"]
    A --> P["local APK packager"]
    P --> N["runner · independent application"]
    N --> R
    A --> S["restricted Java source builder"]
    S --> T["sourceRunner template"]
```

| Module | Responsibility |
| :--- | :--- |
| `:app` | Authoring UI, Room storage, source workspace and APK packaging. |
| `:runtime` | Object model, expressions, event interpreter, serialization and native rendering. |
| `:runner` | Independent execution of embedded visual projects. |
| `:sourceRunner` | Minimal native template for supported Java source builds. |
| `tools/build-export.sh` | Desktop packaging and portable signing. |

Preview and exported visual applications share the native runtime. Behavioral parity is a core requirement, including media, networking, storage and timers. The legacy HTML projection is not an equivalent execution target and must not replace native APK export.

The offline build pipeline includes `ApkTemplatePacker`, `OfflineApkBuilder`, `SourceNativeBuilder`, local Java/DEX tooling, runner templates and signature verification. These are protected architectural capabilities, not optional preview conveniences. See [AGENTS.md](AGENTS.md) for repository-wide preservation and verification requirements.

### Source-backed projects

Import Android source ZIPs, public GitHub default-branch archives or direct HTTPS ZIP URLs. Browse and edit UTF-8 files up to 1 MiB; preserve binary files and re-export the repository structure. Unsafe or oversized archives are rejected. Authenticated Git, branch checkout, TAR, Git history and automatic Gradle execution are not supported.

The experimental local compiler bundles ECJ, D8, Android API stubs and an unsigned native template. Its supported profile is one module with one public non-final programmatic Java Activity, a Java 8 subset without lambdas, and no third-party dependencies, Kotlin, custom resources/assets, native libraries, custom Application, permissions or other Android components. It does not reproduce arbitrary Gradle or manifest semantics. Unsupported projects remain editable.

Try [the native Java example](examples/native-java) or the supplied Hello Workshop ZIP. Internet access is optional for explicit HTTPS imports; local authoring and APK generation do not require it.

## Build from source

Requirements: Android Studio or a compatible JDK, Gradle 9.3.1 (wrapper), AGP 9.1.1, Android SDK API 36.1 and Build Tools 36.1.0.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

After dependencies are cached:

```sh
./gradlew --offline :app:assembleDebug :app:testDebugUnitTest
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

The build embeds unsigned runner templates and Android API stubs. Standard debug signing is used. The 0.1.6 preview has a separate `.preview016` application ID suffix and versionCode 7, allowing it to coexist with 0.1.5. Export editable projects before uninstalling older builds; their signing keys and private data are installation-specific. The serializer supports project format versions 1–6 in the development tree, selecting the minimum required version for the features used. Older released builds may not understand newer formats.

### Desktop packaging

With cached dependencies, JDK, Python 3, SDK build tools and a user-managed keystore:

```sh
./tools/build-export.sh examples/QuickLog.workshop.json QuickLog.apk /path/to/key.jks myalias
```

Set `GRADLE_OFFLINE=0` for the first dependency download. The script aligns, signs and verifies the APK. Preserve the keystore and project ID for updates; desktop and on-device signing keys are distinct.

### Verification

```sh
./tests/test-packer.sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

Host tests cover packaging and runtime logic; instrumentation and physical-device acceptance remain distinct. Test Quick Log persistence, independent installation, re-export updates, coexistence and airplane-mode operation. See the [build validation](docs/BUILD-VALIDATION.md) and [0.1.6 validation](docs/BUILD-VALIDATION-0.1.6.md) for recorded results and outstanding checks.

## Toward a more expressive Laminar Flow

The long-term direction is a general-purpose, composable environment: richer layouts, reusable behaviors, typed program representations, deeper media and time integration, expanded local source toolchains, and recursive authoring.

The strongest test of Laminar Flow is not whether it can reproduce a predetermined demonstration. It is whether someone can use the ordinary authoring tools to build something the original developers did not anticipate — including a better Laminar Flow.

[Read the roadmap →](docs/ROADMAP.md)

## Documentation

| Document | Focus |
| :--- | :--- |
| [Agent and contributor instructions](AGENTS.md) | Architectural preservation and verification |
| [0.1.6 preview](docs/WORKSHOP-0.1.6.md) | Historical release features, credits and acceptance |
| [0.1.6 implementation plan](docs/WORKSHOP-0.1.6-PLAN.md) | Proposed design and deferred work |
| [0.1.5 release](docs/WORKSHOP-0.1.5.md) | Touch behaviors and geometry |
| [Field notes](docs/FIELD-NOTES-0.1.5.md) | Technical observations and requirements |
| [Expressive environment](docs/EXPRESSIVE-ENVIRONMENT.md) | Whole-screen input and visual programming |
| [Recursive authoring](docs/RECURSIVE-AUTHORING.md) | Build a Little Workshop |
| [Roadmap](docs/ROADMAP.md) | Long-term product direction |

## Credits and license

**Alexandria (Alex)** — project conception and direction, interaction design, independent authoring and field testing.

**Calliope (ChatGPT)** — AI-assisted architecture, implementation, integration, regression testing and documentation.

Laminar Flow is distributed under the [MIT License](LICENSE). Third-party notices are available offline in **Settings → About Workshop → Open-source licenses**.

---

<div align="center">

**FRENETIC RESEARCH**

*Software should be something you can make, not merely something you consume.*

</div>
