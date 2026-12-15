# Implementation Roadmap

## Phase 1 — Application foundation
- [x] Native Android + Kotlin + Compose skeleton
- [x] Home screen and project browser
- [x] Create, open, rename, duplicate, and delete projects
- [x] Project setup: aspect ratio, resolution, FPS, duration, and background
- [x] Versioned JSON project documents in app-private storage
- [x] Atomic project writes and schema-0 migration
- [x] Project validation and persistence regression tests
- [x] CI executes JVM unit tests and assembles the debug APK

- [x] Restore last project and editor route after process recreation; fall back safely if the project is missing
- [x] Persist editor-session route and active project ID; imported-media URI grants are implemented in Phase 3

## Phase 2 — Editor core
- [x] Frame-based timeline conversion and bounded playback clock
- [x] Stable-ID layer selection, reorder, visibility, lock, trim, duplicate, and delete operations
- [x] Bounded project snapshot undo/redo history, including duplicate operations
- [x] Composite preview canvas for visible image, text, and shape layers; selected video source preview
- [x] Timeline clip blocks positioned from each layer's actual in/out frames, dynamic time ruler, and visible playhead
- [x] Playback reads the latest frame state, pauses at project end, and respects selected media layer in/out points
- [x] Transform inspector controls for X/Y, scale, rotation, and opacity
- [x] Timeline playhead scrubbing and frame stepping
- [x] Keyframe authoring and deterministic animated transform evaluation
- [ ] Direct touch drag/reorder and edge-trim gestures (button-based reorder and trim controls are available)

## Phase 2 acceptance criteria — Editor workspace
- [x] Preview canvas renders visible still-image, text, and shape layers in project order; video preview is available for the selected video layer.
- [x] Timeline exposes project duration, per-layer clip in/out placement, current playhead, and seek control.
- [x] Frame navigation supports single-frame, ten-frame, start, and end stepping.
- [x] Layer selection remains attached to stable layer IDs after reorder, delete, undo, and redo.
- [x] Layer reorder, duplicate, and delete are available from the workspace.
- [x] Playback advances from the latest frame state and respects project and media-layer bounds.
- [x] Undo/redo covers layer duplication and existing project edits.

## Phase 3 — Media and preview
- [x] Import image, video, and audio through Storage Access Framework
- [x] Generate a sampled image preview and video thumbnail on demand
- [x] Show imported media as timeline layers
- [x] Persist media URI, MIME type, and source duration on project layers
- [x] Bounded multi-item thumbnail cache with image/video-specific cache keys
- [x] Persisted media source references and URI permission retention (re-import if revoked)
- [x] Schema migration imports media sources from older timeline-only project documents into the independent media library
- [x] Independent project Media Library persists unique imported sources even after timeline clips are deleted; assets can be reused as new timeline instances
- [x] Selected video/audio source playback with timeline transport synchronization and media in/out bounds
- [x] Audio waveform extraction and selected audio playback synchronization
- [x] Waveform cache bounded by memory size and keyed by source plus waveform resolution
- [x] Thumbnail and waveform caches trim or clear retained data on Android memory-pressure callbacks
- [ ] Multi-layer real-time video composition preview (only the selected video source is played in the preview)
- [ ] Validate URI permission recovery, codec compatibility, waveform decoding, and playback sync on physical Android devices

## Phase 3 acceptance criteria — Media engine
- [x] SAF import supports image, video, and audio source records with persisted URI, MIME type, and duration metadata.
- [x] Imported sources appear in a project-scoped Media Library; duplicate references to one URI are represented once.
- [x] A library asset can be reused as another timeline layer without re-importing its source file.
- [x] Image/video thumbnails are sampled and retained in a bounded LRU cache.
- [x] Audio waveform extraction emits a compact peak envelope and uses a memory-bounded cache.
- [x] Selected video/audio source playback follows the timeline playhead and layer in/out range.
- [x] Cache retention responds to Android low-memory callbacks.

## Phase 4 — Motion systems
- [x] Track point and confidence data contracts
- [x] Track smoothing utility
- [x] Optional AI tracking provider interface (inference implementation not included)
- [x] Editable 3D anchor model and X/Y/Z editor controls
- [x] 3D layer transform and parent reference fields
- [x] Cubic spline scalar interpolation
- [x] Manual point placement and tracking UI
- [x] Parent/child constraint validation, assignment workflow, and world-position evaluation
- [x] Null-object layer creation and parent workflow
- [ ] Easing graph UI with editable visual spline handles (preset easing graph preview is available)
- [ ] AI tracking provider implementation and runtime integration

## Phase 5 — Export
- [x] Frame scheduler with deterministic microsecond presentation timestamps
- [x] Canvas-based fallback project frame renderer
- [x] Android MediaCodec AVC surface encoder with EGL/OpenGL frame submission
- [x] MP4 muxing and export progress callbacks
- [x] Coroutine cancellation checks and encoder resource cleanup
- [x] Output validation for dimensions, duration, and first-frame decode
- [x] 720p and 1080p portrait export presets
- [x] Composite imported image/video assets into export frames
- [x] AAC audio passthrough with timeline offsets (one MP4 audio track per audio layer; no mixing/transcoding)
- [ ] Multi-track audio mixing and non-AAC transcoding
- [ ] Full effects and masks render graph
- [x] Animated 2D transform channels and parent-position graph in export frames
- [ ] Device-level encoder compatibility tests and memory/performance profiling

## Phase 6 — Export UI integration
- [x] Connect editor EXPORT action to 720p/1080p preset selection
- [x] Select MP4 destination through Android Storage Access Framework
- [x] Run export asynchronously and display frame progress
- [x] Allow cancellation and surface success/failure status
- [ ] Delete or safely clean up incomplete destination files after cancellation/failure
- [ ] Add end-to-end export tests on physical Android devices

## Phase 1 acceptance criteria — Application foundation
- [x] Modular native Android/Kotlin/Compose application structure is defined.
- [x] Home screen and primary navigation are available.
- [x] Project browser and project manager support create, open, rename, duplicate, and delete.
- [x] Project creation stores aspect ratio-derived resolution, FPS, duration, and background.
- [x] Project documents use versioned JSON, validation, atomic writes, and legacy schema migration.
- [x] The app restores the last active project and editor route after process recreation; missing projects recover to Home.
- [x] Persistence and session-recovery regression tests cover success and stale-session cases.

## Developer tooling follow-up
- [ ] Add Gradle Wrapper scripts and wrapper JAR to support reproducible builds without a preinstalled Gradle CLI.

## Cross-phase engineering invariants
- Timeline time uses integer frame indices; seconds derive from frame rate.
- Keyframe interpolation is deterministic at boundaries and between keys.
- UI state does not own decoding or rendering work.
- No claim of production-ready rendering or tracking until implemented and tested.
