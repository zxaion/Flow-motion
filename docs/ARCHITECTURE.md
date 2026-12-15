# Flow Motion — Architecture Foundation

## Product boundary
Flow Motion is an independent Android motion-graphics editor. The user-provided recording informs general workflow and interaction patterns only. Do not reuse proprietary branding, artwork, templates, or source code.

## Platform
- Native Android, Kotlin, and Jetpack Compose.
- Android API 26 minimum; compile/target SDK 35.
- Java 17 toolchain.
- Offline-first project model; media access through Android Storage Access Framework.

## Package boundaries
| Package | Responsibility |
| --- | --- |
| core/model | Project, layer, transform, keyframe contracts |
| core/timeline | Frame-time math and interpolation |
| editor | Project lifecycle ViewModel and application state |
| persistence | Versioned JSON documents, migrations, validation, atomic storage |
| media | Import, project media library, metadata, waveform and thumbnail cache management |
| tracking | AI/manual tracking and editable 2D/3D anchors |
| preview | Composition preview and render graph |
| export | Encoding, progress, cancellation, validation |
| ui | Compose screens and reusable UI components |

## Project persistence
- One project per JSON document under the app-private filesDir/projects directory.
- Schema version is stored in each document envelope.
- Schema-0 bare project documents are migrated on read to the current model defaults.
- Schema-1 projects migrate timeline-embedded media sources into the independent project media library (schema 2).
- Writes use a same-directory temporary file, fsync, then atomic replacement where supported.
- Corrupt documents are skipped in the project list and counted; they are never automatically deleted.
- Project IDs are validated before being used in file paths.
- Project structure, layer IDs, transforms, frame ranges, and parent references are validated before save/load.
- Media assets are persisted independently from timeline clips, including URI, MIME type, and source duration. Timeline layers retain their own source references. SAF read grants are retained at import; revoked provider grants require re-import.

## Core invariants
- Timeline time uses integer frames; seconds derive from frame rate.
- Layer ranges are non-negative and ordered.
- Keyframe interpolation is deterministic at boundaries and between keys.
- UI state does not own decoding or rendering work.
- Long-running work is cancellable and reports progress.
- Persisted projects include a schema version.
- The last navigation route and active project ID are stored separately from project content. On process recreation, the app reloads the active project from the repository; stale or deleted project references safely fall back to Home.

## Security and reliability
- Request media access per user action; avoid broad storage permissions.
- Validate imported media metadata and enforce resource limits.
- Keep temporary render files in app-scoped storage.
- Never execute project-provided code or load untrusted native libraries.
- Use bounded caches and deterministic cleanup for decoded frames.

## Current implementation
Application home/project browser, project setup, project lifecycle management, versioned JSON persistence, process-recreation session recovery, project/layer models, scalar keyframe interpolation, media import, editor workspace, tracking authoring, and the export foundation are implemented. The editor workspace composites visible still-image, text, and shape layers in project order and previews one selected video source. Multi-video live composition, mixed audio buses, AI tracking inference, and the remaining production-rendering capabilities are still incomplete.


## Media source and preview pipeline

- Imported media is stored in the project-level media library independently of timeline clips: persisted SAF content URI, MIME type, and optional source duration.
- Adding a library asset to the timeline creates a new layer instance referencing the same source; deleting a timeline clip does not delete the library asset.
- Schema-1 projects migrate unique media URIs from existing timeline layers into the schema-2 project media library.
- URI read grants are persisted at import so project reopen can access the original provider-backed asset. If Android or the provider revokes a grant, the source must be re-imported.
- Image/video thumbnails are decoded off the UI thread and retained in a bounded 24 MiB LRU bitmap cache with distinct image/video keys.
- Audio waveform envelopes use a separate memory-sized LRU cache (2 MiB maximum) keyed by source URI and waveform resolution. Both caches trim or clear retained entries on Android memory-pressure callbacks.
- Media3 ExoPlayer provides selected video/audio preview. Timeline frame position is the synchronization reference; playback drift is corrected periodically and media playback respects layer in/out frames.
- Still-image layers are decoded off the UI thread through the bounded thumbnail cache and composited with text/shape layers in the editor canvas using visibility, frame range, transform, and opacity.
- Audio waveform extraction decodes PCM incrementally and retains only a bounded peak envelope, not the decoded audio stream.
- The workspace timeline displays actual per-layer in/out placement, a dynamic time ruler, and the current playhead. Layer selection is keyed by stable IDs; duplicate/reorder/delete edits participate in bounded undo/redo.
- Multiple simultaneous video decoders, transitions, effects, and mixed audio buses remain separate renderer work and are not represented as complete.

## Motion authoring and hierarchy

- Each layer stores independent keyframe channels for X, Y, scale X/Y, rotation, and opacity. Older project documents are migrated to empty channels and retain their static transforms.
- Scalar evaluation is deterministic at boundaries and between keys. The left keyframe controls interpolation for its outgoing segment; easing presets use normalized progress.
- The editor exposes keyframe insertion/removal at the current playhead, easing preset selection, and a curve preview. This is an authoring preview only; the export renderer does not yet evaluate animated channels.
- Parent assignment rejects self-parenting and cycles. World-position evaluation resolves animated local X/Y through the parent chain without mutating persisted local transforms.
- Manual point placement is stored as normalized, frame-indexed track points and can be edited at the current playhead. Null-object layers can be created and used as parents.
- The editor exposes 3D translation/rotation axes and editable 3D anchor coordinates; these values are persisted with the layer.
- Editable spline handles, AI inference/runtime integration, and wiring evaluated motion into preview/export remain outstanding.

## Export composition pipeline

- The export frame renderer composites imported still images and decoded video frames in project layer order. Media sources are resolved from persisted Storage Access Framework URIs; unavailable or revoked sources fail export with the affected layer identified.
- Image bitmaps are held in a per-export LRU cache capped at 48 MiB. Video retrievers are retained per source layer and released when the renderer closes; decoded video frames are recycled after each draw.
- Per-frame export transforms evaluate X/Y, scale X/Y, rotation, and opacity keyframe channels. Parent translation is accumulated through the layer parent chain. The 3D anchor X/Y values define the local rotation pivot when present.
- Current renderer limits: parent scale/rotation inheritance, perspective/3D projection, audio track muxing/mixing, effects, masks, and editable spline-handle curves are not yet implemented. Physical-device codec and memory profiling remain required.
