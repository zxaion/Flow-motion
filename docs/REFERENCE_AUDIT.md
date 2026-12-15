# Reference Application Audit — Flow Motion

## Scope and evidence

This audit uses the user-provided 1080×2408 Android screen recording (approximately 231.6 seconds, 40 FPS) as the workflow/UI reference and inspects the current `foundation/android-editor` source tree. The recording shows the Alight Motion application UI. Flow Motion must remain an independent implementation: reproduce general editing workflows and interaction patterns, not proprietary assets, branding, templates, or source code.

The recording is a visual walkthrough, not the reference application's source code or a complete product specification. Behaviors not visible in the recording are marked as requirements to validate during implementation.

## Reference workflow observed

1. **Home and navigation**
   - Home/project list with project thumbnails, names, metadata, and sorting.
   - Separate navigation destinations for Home, Tutorials, Create, Projects, and Templates.
   - Template discovery with categories and a browse-all entry.
   - Privacy consent, developer/settings screens, open-source licenses, and app information.

2. **Project creation**
   - Project and Element modes.
   - Project name, canvas aspect ratio, output resolution, frame rate, and background.
   - Resolution choices include multiple portrait/landscape sizes; project setup is not limited to one fixed portrait preset.

3. **Editor workspace**
   - Dark, compact, touch-oriented editing layout.
   - Preview canvas with selected-object handles and contextual tool panels.
   - Timeline/playhead with time ruler, layer clips, keyframe markers, and transport controls.
   - Contextual bottom tool shelf and property panels that change with the selected layer/tool.

4. **Layer/property editing**
   - Move & Transform.
   - Time Remapping.
   - Blending & Opacity.
   - Border & Shadow / Stroke.
   - Shape and object editing.
   - Keyframe authoring and easing/curve graph with editable handles.
   - Layer/property-specific panels and value controls.

5. **Effects**
   - Effect browser with categories such as Blur, Drawing & Edge, Procedural, 3D, Move/Transform, Repeat, Matte/Mask/Key, Opacity/Visibility, and Other.
   - Effect selection and parameter editing.

6. **Settings and supporting screens**
   - Preview quality, demo mode, default layer duration, audio response, privacy settings, licenses, support, and social links.

## Current repository baseline

- Default branch: `main`, currently contains only `README.md` and `LICENSE`; it does not contain an Android app.
- Working branch: `foundation/android-editor`, 45 commits ahead of `main`, with the current Android project foundation.
- Current feature tree: 24 tracked files including the Android app, models, export pipeline, tests, CI, and documentation.
- Latest CI run for commit `3de619e107b9f9820f25abf54599b00398bb05e2` passed the **debug APK assembly** job.
- CI currently does not execute unit tests, instrumentation tests, lint, or device-level media/export tests.
- No Gradle wrapper is committed; the workflow installs Gradle 8.9 directly.

## Findings

### Critical — application is still a prototype shell

- `MainActivity` always opens `EditorScreen`; there is no home/project browser or navigation flow.
- There is no persistent project repository, project serialization, save/open/duplicate/delete, or schema migration.
- The editor's project and layer list are generated in Compose memory. Imported media references and edits are not durable across process death/relaunch.

### Critical — core editor interactions are not implemented

- The Play/Pause button only toggles a Boolean; no playback clock advances the playhead.
- Timeline rows are display-only: no scrubbing, clip selection model, trim, reorder, visibility/lock, delete, or keyframe editing.
- Undo/Redo controls have empty callbacks.
- There is no actual shape/text creation workflow or layer inspector.
- The current preview displays a selected imported image or a video thumbnail, not a frame-accurate composition of all visible layers.

### Critical — export does not export the project composition

- `ProjectFrameRenderer` draws generic colored rounded rectangles and text placeholders.
- Imported image/video URIs, audio, effects, masks, animated properties, and parent transforms are not rendered.
- Export UI offers fixed 720p/1080p portrait presets; project aspect ratio is not honored.
- Cancellation/failure may leave an incomplete destination document; cleanup is not implemented.
- Encoder/EGL lifecycle has device-specific failure paths that have not been exercised on physical devices.
- Encoder resource creation has a narrow early-failure window before the cleanup block (e.g. encoder creation failure after opening the output descriptor).

### High — data/model contracts are incomplete

- Layer model has no media-source reference, text/shape payload, blend mode, effect stack, mask, audio settings, or animated property tracks.
- Keyframes cover only a scalar value; there is no typed property binding, graph handles, or layer-level keyframe collection.
- Parent relationships are stored but no parent graph evaluation exists.
- Tracking contracts exist, but no manual tracking UI, tracker, or AI runtime exists.
- No project validation/migration or undo command model exists.

### High — missing product surfaces shown in reference

- Home/project management and bottom navigation.
- Templates and template categories.
- Project setup dialog with aspect ratio/resolution/FPS/background.
- Inspector panels and contextual editing tools.
- Effects browser and effect parameter controls.
- Settings, privacy, licensing, and support pages.

### Medium — reliability and engineering gaps

- Only debug APK assembly is checked in CI; unit tests are not run by the workflow.
- No instrumentation/UI tests, crash tests, or device compatibility matrix.
- No Gradle wrapper for reproducible local builds.
- Media decoding/cache is not bounded as a reusable media subsystem.
- Export progress callback launches a new coroutine for each frame instead of using a conflated state stream.
- Video playback, audio playback, waveform generation, memory limits, and large-project performance are unverified.

## Implementation strategy

Implement in dependency order, keeping the app buildable after each vertical slice:

1. **Application shell and project lifecycle**
   - Home/project list, navigation, project creation, project settings, durable project persistence, migrations, and recovery.
2. **Editor state and timeline**
   - ViewModel/state holder, selection, playhead clock, scrubbing, clip operations, undo/redo, layer visibility/lock/reorder/trim.
3. **Composition model and preview**
   - Media-source-backed layers, text/shape content, transforms, aspect-ratio-aware canvas, frame renderer shared by preview/export.
4. **Inspector and motion authoring**
   - Move/Transform, opacity/blending, stroke/shadow, keyframe tracks, easing graph, parent graph, null objects, camera/3D anchors.
5. **Media and audio pipeline**
   - Frame-accurate video decoding, image sampling, audio playback/waveform, synchronized preview, bounded caches and lifecycle management.
6. **Effects and masks**
   - Effect graph, parameter schemas, compositing order, masks, blending, and GPU rendering.
7. **Production export**
   - Render actual project frames, mux audio, honor project aspect ratio/FPS, cleanup partial output, progress/cancellation, device compatibility and performance tests.
8. **Tracking and templates**
   - Manual point/anchor tracking first, optional pluggable AI tracker; template browser and importable project templates.
9. **Release verification**
   - Unit + instrumentation + UI tests, lint/static checks, reproducible Gradle wrapper, CI APK build, physical-device smoke tests, and final diff/security review.

## Merge gates for `main`

Do not merge until all agreed reference workflows above have real behavior rather than decorative controls, project data survives restart, media preview and export use the same composition model, export includes the supported audio/video/effects scope, automated tests pass, and at least one physical Android device smoke test passes. A green debug-APK assembly alone is not a production-readiness signal.

The final integration should use a pull request from `foundation/android-editor` to `main`, verify the exact head SHA and CI status, then merge only the verified head. Do not force-push or deploy automatically.
