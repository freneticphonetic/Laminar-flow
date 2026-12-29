# Workshop — product direction

The phone becomes the development workstation. Preserve the five foundational user principles: offline creation, understanding, full modification, independent distribution, and learning programming through creating useful software.

## Visual authoring
Grow the intuitive shared object/property/event/action/relationship model. Add hierarchical rows, columns, grids and containers; multi-screen navigation; responsive layouts; richer visual styling; media and drawing tools; charts/lists/forms and device capabilities with explicit permissions. Keep progressive Assemble → Connect → Program → Extend, a clean home, no unnecessary demo clutter, and manually editable source. Simplicity is an entry point, not a ceiling.

## Imported Android projects
Treat a source-backed project as a first-class project in the same library, while preserving its native files, resources, manifests, and build configuration. Eventually support more source archives, repository URLs and Git operations, multi-module Java/Kotlin/Compose builds, resource linking, dependency resolution/cache, accurate native previews, and visual editing where a native interface can be mapped faithfully to Workshop's intermediate representation. Never discard unsupported code; report limitations and retain the source. Do not claim arbitrary source-to-visual conversion.

## Build architecture
Retain offline native runtime packaging for Workshop visual projects. Expand the restricted on-device Java compiler profile incrementally toward resource support, manifest preservation, additional languages, and more complete locally installed toolchains. No required desktop companion, no cloud build requirement, no forced AI dependency. Internet is optional for explicit repository import or future dependency downloads. Never execute imported build scripts automatically; distinguish untrusted source inspection, compilation, installing an app, and running it.

Native source preview and universal Gradle support are deferred, not promised in 0.1.2.

## Recursive foundations (0.1.3)
Workshop should increasingly be built out of the things that Workshop allows users to build with. The decisive acceptance criterion is an independent app, authored with the same ordinary component palette, property inspector, rule builder and project export available to every user, that can create, select, inspect, modify, undo/delete and persist its own authored objects. Do not implement demonstration-specific branches or privileged capabilities. A user who builds a better Workshop is evidence of success.

The first implementation supports a one-level freeform editable canvas; shared object editing services and reusable inspector; standard create/select/inspect/save/undo/delete actions; explicit child-definition persistence; and a canvas 'editable' property that distinguishes editing from normal child interaction. Authoring operations cannot delete the parent application controls. More general nested layouts, multiple screens, rules attached dynamically to new objects, authoring entire project libraries and recursively exporting new independent APKs remain future stages. No mandatory desktop, cloud or AI dependency.

## Expressive environment (0.1.4)
Assemble becomes the primary authoring view; Connect, Program and Extend remain specialized perspectives. Expand the shared vocabulary before adding app-specific examples. The screen itself can be a touch and drawing target without requiring a canvas. The automatic flow representation is a first step toward an editable typed graph. See EXPRESSIVE-ENVIRONMENT.md for supported features and remaining work.
