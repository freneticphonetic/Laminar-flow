# Workshop 0.1.5 — visual authoring, field tests and general-purpose development roadmap
2026-12-22 · Alexandria / Frenetic Research

Revision 2 · 2026-12-22 · Expanded following field tests of My Paint 2 and Decker.

These are field-test findings and proposed follow-up requirements, not completed changes. Baseline source findings are carried forward from the earlier review of Workshop-0.1.4-source.zip, MyPaint 0.2 project and exported APK. This revision also inspects the My Paint 2 JSON and incorporates the previously inspected Decker decks, screenshots and screen recording, plus field-test observations of both authoring workflows. Repository findings are preliminary, not a dependency or security certification.

## Product direction
Workshop is a local-first, general-purpose Android software-authoring environment, not a drawing-app builder. Its core vocabulary remains objects, properties, events, actions and relationships. Drawing was an accessible test case, not a scope boundary. Preserve native execution, offline editing and export, editable project files, direct human authorship and the working APK builder. New capabilities should be composable across domains instead of hard-coded as whole applications.

The visual authoring environment should support understanding and expressing program behavior without requiring memorization of textual command names, signatures or tags. The visual programming page must be a real programming surface, not merely a catalog of disconnected event/action recipes. Comparative observations of ActionScript and Decker suggest readable, contextual event handlers with visible scope and control flow. Astralis is a potential future language-design collaborator, not a committed implementation dependency or an already-defined syntax.

## Field evidence: My Paint 2 and Decker
- My Paint 2: Slightly Broken Boogaloo is an early prototype retained as a compatibility fixture. Its formatVersion 3 JSON has four controls, no drawing-surface object, no variables, and four top-level rules. ON_TOUCH_START -> BEGIN_PATH and ON_TOUCH_MOVE -> APPEND_POINT both target @stage. BEGIN_PATH uses brushColor and brushSize; the color choice is initially violet, with white, black, violet, green and grey available. Save invokes SAVE_DRAWING and the button named Undo invokes CLEAR_DRAWING. There is no explicit END_PATH rule. The omission is intentional in this fixture; it does not establish that finalization is unnecessary for history, cancellation or future tools.
- Each action has repeatCountExpr and nestedSteps fields (empty nestedSteps in this project); their presence does not establish that cross-event composition is available in the visual editor. Do not confuse repeated action execution with a pointer lifecycle. Recheck current evaluator/editor support before extending existing repeat/condition machinery.
- Field testing identified a requirement to compose begin, append and end as one operation and classify taps using initial touch and subsequent movement or appended points. The tested visual workflow was simplified, indicating a need for more accessible lifecycle grouping and event-value comparisons.
- DaVinci Cut Pro is a Decker layout concept with a 512 × 342 card, six widgets (three grids, canvas, slider and Import Media button). Media bin, preview, scrubber and timeline are intended roles; playback/import/editing are not implemented. The prototype contains the nonfunctional placeholder 'open finder' and Decker-generated event-handler scaffolding. This illustrates contextual scripting affordances, not a complete editor implementation.
- Keep the original MyPaint 0.2 and Boogaloo JSON/APK files immutable as historical and compatibility fixtures. Use copies for new experiments; retain the overpowered Undo label and clear-all semantics in those originals.

## Highest-priority change: composable visual event programming
A touch-driven operation is a lifecycle: start once, react to zero or more movement events, finish or cancel once. It is not a synchronous while-loop; a blocking loop would prevent the UI from receiving subsequent input. Provide a visual behavior/handler group that expresses this lifecycle in one place while the runtime dispatches events asynchronously. The grouping is authored once and may be named, collapsed, expanded, reused and parameterized; events within it remain independently dispatched.

Proposed visual vocabulary (names illustrative, not syntax or implemented functionality):
- WHEN / ON event with a typed payload and object scope; ordered DO actions; IF / ELSE branches; bounded REPEAT / FOR EACH; call reusable action sequence/behavior; return/stop current sequence.
- Lifecycle groups with begin, update, end, cancel sections; state scoped to an invocation or active session, with explicit persistent object/project variables as appropriate. Multiple independent sessions must not accidentally share local state.
- Visual expression builder with property/event-value pickers, typed arithmetic, comparisons, logical operations, coordinate pairs, lists and distance; show defaults, units, types and what a value refers to. Include reusable built-in functions as discoverable operations, not magic property names.
- Introduce first-class event payloads: event identity, object, coordinates, delta, start position, elapsed time, pointer IDs/count, cancellation. A runtime gesture recognizer should emit semantic events; also expose sufficient raw gesture data for custom author logic.
- Allow chained and nested action blocks, visual grouping across handlers, comments/names, reusable behaviors and local variables; keep simple one-event/one-action authoring fast. Reuse existing schema structures where suitable rather than replacing the engine wholesale.
- Provide a local, opt-in event/variable/action inspector for preview: actual input event, resolved arguments, condition result, current session state, executed action and errors. Distinguish unknown properties from properties with no consumer; reveal silent defaults and failed bindings. Teach by showing what the program did, not by having an assistant author it.
- Define typed capability registry (objects, properties, events, action signatures, units, defaults, runtime support) shared by editor, validation, runtime and documentation.
- Long-term, test a common structured representation (e.g. typed AST/IR) with visual and readable textual projections. Keep round-trip semantics, stable identifiers, comments/unsupported constructs and clear diagnostics. Text should be optional; the advanced script page must never be required for a supported visual operation. Do not promise unrestricted text-to-visual round-trip or finalize Astralis syntax in 0.1.5.

### Worked example: tap versus drawing
The classification objective is to determine whether a touch travelled enough to be a stroke. Comparing raw X or Y with an appended point using equality or less-than is direction-dependent and touch jitter makes exact equality brittle. Track start position/time, max distance from start (or cumulative movement if a different policy is wanted), pointer count and cancellation. Use configurable movement slop in consistent dp or stage-local units and a time threshold. Evaluate after release, or classify a drag once movement exceeds slop. A return to the origin after a large drag is still a drag, not a tap. Do not require APPEND_POINT to occur to recognize a tap. Define whether a tap creates a brush dot or dispatches a separate command; author chooses.
    
Example group (conceptual visual hierarchy):
    
    Behavior: Brush input
      On touch start: capture initial position, reset movement, start tentative stroke
      On touch move: update displacement; append points
      On touch end:
        If within movement/time limits and one finger: commit dot or dispatch tap
        Else: finish stroke
      On touch cancel: discard tentative stroke
      On two-finger tap: undo latest committed stroke
      On three-finger tap: redo latest committed stroke

The engine must arbitrate multi-pointer input before committing ink. A semantic gesture event may simplify behavior composition, but raw data must remain available for custom behavior. No claim that this precise workflow was possible in 0.1.4: the prior source review found only initial-pointer coordinates in DrawingLayer's touch dispatcher. The JSON shows separate event triggers; exact existing condition, state and repeat limits still warrant a targeted source check. Do not infer impossibility of every possible single-touch workaround from the absence of built-in recognition.


## Existing functionality to preserve
- Screen itself is a drawing target: select Whole screen for touch start/move/end source and drawing action destination. Internal target: @stage. No drawing-surface or authoring-canvas object required. Uncovered screen receives gestures; controls above it retain input.
- Whole-screen drawing uses stageDrawing for persistence. The runner currently paints WorkshopSurface as the stage background independently of the saved stageBackground token.
- BEGIN_PATH accepts color and width expressions; bare object names resolve their value. MyPaint's selected colors work; its initial choice value is the literal 'color', which falls through to WorkshopSlate (#94A3B8), explaining the initial gray-blue brush. Setting the choice value to one of its actual options or including gray explicitly is an author choice.
- Drawing width is currently constrained by DrawingDocument.begin to 0.5–64 dp, irrespective of a slider's 0–100 range.
- Preserve manual authoring and experimentation; improvements should expose capabilities, not substitute an assistant for the author's decisions.

## Requested runtime gesture capabilities
- In MyPaint, two-finger tap to undo, three-finger tap to redo; no button required.
- Current DrawingLayer.drawingTouch selects only the initial pointer ID and emits ON_TOUCH_START/MOVE/END with touchX, touchY, touchObject. No pointer count/gesture rule input.
- Add reusable multi-pointer handling and authorable gesture events, including finger count, tap, pinch, pan, rotation; define gesture precedence so a multi-finger command does not accidentally leave ink.
- Add REDO_DRAWING action and per-drawing undo/redo history; new strokes invalidate redo. Test independent drawing surfaces and whole screen, and exported APK behavior.
- Maintain existing single-touch compatibility; ensure overlying controls keep independent input.

## Requested Assemble-stage authoring capabilities
- Directly drag, pinch-resize, and rotate selected components in the first authoring stage. Support precision via handles/numeric inspector as well as gestures. Distinguish stage navigation from object manipulation.
- Current geometry stores x/y, widthFraction, heightDp, no rotation. Inspector width is 12–94%, height is 36–520 dp for authoring canvas/drawing surface, 36–280 dp otherwise, vertical position 0–86%. Replace arbitrary limits with useful exact dimensions, fill-parent/available-stage sizing, and deliberately larger/scrollable canvas dimensions when needed.
- Persist geometry, orientation and sizing model through serialization, preview, execution and APK export. Validate portrait/landscape and phone/tablet.
- Separate viewport zoom/rotation from object geometry and drawing-document coordinates.

## General-purpose capability roadmap
The priority is an extensible authoring system; do not bundle a finished nonlinear editor, drawing editor or other specialized application as a substitute for authorable primitives.
- Core next step: persistent/local variables, typed expressions, nested condition/action execution, scoped handlers, reusable behaviors, typed lists/records and explicit bindings; audit what already exists before implementing new primitives.
- Data/UI: editable lists and grids, selection events, typed collections, sorting/filtering, repeating component instances, custom component composition, import/export of structured data. A media bin, library and inventory can share these mechanisms.
- Time/media (follow-up milestones, not a promise for 0.1.5): clock and timer events, durations and timestamps, play/pause/seek, playback state and position, asynchronous file picking/read/write and media metadata, local image/audio/video playback, time-based layout and editable ranges. Use Android Storage Access Framework with explicit selections/persisted grants where supported; portable project references and missing-file diagnostics. No broad storage permission or network dependency by default.
- Later: timeline authoring using general collections/time/bindings, clip ranges and source/output time mapping, audio/video synchronization and export via audited native libraries. A nonlinear editor adds difficult requirements (multi-track composition, accurate seek, decode/encode performance, editing state); avoid pretending that a slider and canvas are a complete editor.
- Other reference applications: small database, document reader, musical sequencer, general form or calculator, eventually authorable components and Workshop itself. Use these independently to test domain neutrality.
- Keep existing APK/JSON export and toolchain working. New native capabilities must exist in exported runtime as well as preview; no expansion of SDK/toolchain packaging required for this work.

## Supplemental repository reconnaissance
Companion: Workshop-Repository-Reconnaissance.md (previous audit retained). Existing recommendations for Compose and gestures, Decker, App Inventor, GDevelop, Catrobat and SDK tooling still apply. Additional candidates broaden scope specifically toward programming structure and general media. Upstream repository pages/documentation checked 2026-12-22; nothing cloned, executed, integrated or security-certified; license labels are upstream project-level, not a transitive license review.

1. **[Blockly](https://github.com/RaspberryPiFoundation/blockly)** — Apache-2.0. Strong reference for nested typed block inputs, event/statement composition, expression sockets, block definitions and serialization. Borrow interaction semantics/data model, not a wholesale WebView editor or generated JavaScript runtime. Native Compose remains preferred; inspect relevant small modules and test fixtures before any adaptation.
2. **[Microsoft MakeCode / PXT](https://github.com/microsoft/pxt)** — MIT. [Architecture overview](https://makecode.com/about) describes its Blockly-based editor, Static TypeScript conversion and annotation-derived blocks; [blocks documentation](https://microsoft.github.io/pxt-sample/docs/blocks.html) illustrates event roots, loops and logic. Best supplemental reference for a shared capability registry and textual/visual representations; study mapping/unsupported construct handling, not import the target-specific compiler or assume arbitrary round-trip support.
3. **[Node-RED](https://github.com/node-red/node-red)** — Apache-2.0. [Subflows](https://nodered.org/docs/user-guide/editor/workspace/subflows) and [context](https://nodered.org/docs/user-guide/concepts) distinguish reusable workflows, visual grouping and node/flow/global state. Excellent reference for named, collapsible behavior groups and scoped state. Don't introduce Node.js, a web server, network services or third-party node downloads into Workshop; use conceptual design and evaluate small algorithms only.
4. **[AndroidX Media3](https://github.com/androidx/media)** — Apache-2.0. Native Android library family including ExoPlayer and Transformer. The strongest prospective direct dependency of this supplemental list for local playback, media editing/export primitives and media event adapters. Integrate only the necessary modules after a minimal local playback/seek/export test, API/license/permission/dependency verification, offline build and size/performance measurement. Not a ready-made NLE/timeline UI.

Prioritize the visual semantics from Blockly/PXT and grouping/scoping from Node-RED now; prioritize actual Media3 integration only when core media primitives are scheduled. Existing Compose/gesture candidates remain closer direct donors for 0.1.5. Decker is an architectural inspiration; no dependency on its renderer or language is assumed. Any upstream code reuse requires pinned revision, file-level notices, transitive licensing, dependency/manifest/network audit, isolated build and tests before adoption. Keep generated APKs free of unnecessary tooling, telemetry, and runtime network dependencies.

## Proposed implementation sequence
P0 — 0.1.5 core: compatibility fixtures; event/capability inventory and diagnostics; visual handler grouping, nested conditional expressions and scoped state using existing rule evaluator where practical; gesture recognizer and cancellation; explicit drawing history; Assemble transforms and sizing. Stage these in small verified increments if necessary rather than making a release conditional on every long-term goal.
P1 — generalized visual programming: reusable behavior calls, collection actions and bindings, robust asynchronous task completion/error events; inspectability and visual/text representation spike.
P2 — general media/file components, clock and timeline primitives; small author-created projects with local playback and seek.
P3 — broader compositional media/editing support and recursive authoring; Astralis exploration only after program semantics are stable.

## Acceptance examples
1. Start a blank application and draw on Whole screen with no separate canvas or drawing-surface object; toolbar remains actionable.
2. Two-finger tap removes exactly the latest stroke and leaves no accidental mark. Three-finger tap restores it; new drawing invalidates redo.
3. Pinch and rotate selected objects directly in Assemble; dimensions and rotation survive saving/reopening and export.
4. Set a full-width/full-available-height drawing surface, and a deliberately oversized canvas where needed.
5. Run old MyPaint 0.2 without behavior regressions; repeat with its newly authored gesture-based successor.

6. Author touch start/move/end/cancel in one visual behavior group without opening advanced scripting. Reuse it on a different target; inspect session-local values and event sequence; export and verify identical behavior.
7. Visually express tap versus drag with a movement/time threshold; stationary touch, jitter, drag in either direction, drag returning to origin, cancellation, and mixed pointer counts all behave as specified. A tap can optionally make a dot; no accidental ink for undo/redo.
8. Compose a non-drawing test: select a row in a local list, conditionally update a field, call a reusable behavior, then refresh a bound label. All through the visual interface.
9. Preview debugging exposes actual event inputs, chosen branch, action inputs and value changes; invalid/missing bindings produce actionable diagnostics rather than silently inert controls.
10. Save/reopen original Boogaloo without changing its clear-all Undo button, omitted END_PATH or original controls; exported copies preserve old semantics. Test new behaviors separately and ensure old and new schema compatibility.
11. Later milestone: author a local media browser (file picker -> collection -> selected media -> play/pause/seek) entirely with general-purpose components. This is the first useful DaVinci Cut Pro-inspired test, not a full NLE acceptance gate for 0.1.5.
12. Later representation spike: visual edit -> readable textual view -> supported text edit -> visual view preserves semantics, scope and identifiers; unsupported constructs remain intact or explicitly diagnosed.

## Release boundary
All of the above is a proposed roadmap, not completed work. The scope expansion deliberately makes visual programming and general software composition central; media and advanced language features are phased. No source/APK changes or historical artifact modifications are authorized by this document revision.
