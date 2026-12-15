# Implementation Roadmap

## Phase 1 — Foundation
- [x] Native Android + Kotlin + Compose skeleton
- [x] Project, layer, transform, and keyframe contracts
- [x] Frame-based scalar interpolation
- [x] Initial editor shell with preview placeholder and layer timeline
- [ ] Add Gradle wrapper and CI build verification
- [ ] Add unit tests for interpolation and model invariants

## Phase 2 — Editor core
- Project create/open/save with versioned JSON format
- Layer selection, reorder, visibility, lock, trim, and delete
- Playhead scrubbing and frame/time conversion
- Undo/redo command stack
- Transform inspector and keyframe authoring

## Phase 3 — Media and preview
- [x] Import image, video, and audio through Storage Access Framework
- [x] Generate a sampled image preview and video thumbnail on demand
- [x] Show imported media as timeline layers
- [ ] Bounded multi-item thumbnail cache
- [ ] Real-time video composition preview and playback synchronization
- [ ] Audio waveform generation and playback synchronization

## Phase 4 — Motion systems
- Manual point tracking and track smoothing
- AI-assisted tracking behind an optional inference interface
- Custom anchors with editable X/Y/Z coordinates
- Parent/child layer constraints and null objects
- Easing graph and spline interpolation

## Phase 5 — Export
- Render graph and frame scheduler
- Hardware-accelerated video encoding
- Export presets, progress, cancellation, and error recovery
- Automated output validation

## Foundation acceptance criteria
- App module and package structure are defined.
- Timeline time uses integer frame indices; seconds derive from frame rate.
- Keyframe interpolation is deterministic at boundaries and between keys.
- UI state does not own decoding or rendering work.
- No claim of production-ready rendering or tracking until implemented and tested.
