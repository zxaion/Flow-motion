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
| media | Import, metadata, proxy/cache management |
| tracking | AI/manual tracking and editable 2D/3D anchors |
| preview | Composition preview and render graph |
| export | Encoding, progress, cancellation, validation |
| ui | Compose screens and reusable UI components |

## Project persistence
- One project per JSON document under the app-private filesDir/projects directory.
- Schema version is stored in each document envelope.
- Schema-0 bare project documents are migrated on read to the current model defaults.
- Writes use a same-directory temporary file, fsync, then atomic replacement where supported.
- Corrupt documents are skipped in the project list and counted; they are never automatically deleted.
- Project IDs are validated before being used in file paths.
- Project structure, layer IDs, transforms, frame ranges, and parent references are validated before save/load.
- Media URI persistence is deliberately deferred until the media subsystem owns URI grants and recovery.

## Core invariants
- Timeline time uses integer frames; seconds derive from frame rate.
- Layer ranges are non-negative and ordered.
- Keyframe interpolation is deterministic at boundaries and between keys.
- UI state does not own decoding or rendering work.
- Long-running work is cancellable and reports progress.
- Persisted projects include a schema version.

## Security and reliability
- Request media access per user action; avoid broad storage permissions.
- Validate imported media metadata and enforce resource limits.
- Keep temporary render files in app-scoped storage.
- Never execute project-provided code or load untrusted native libraries.
- Use bounded caches and deterministic cleanup for decoded frames.

## Current implementation
Application home/project browser, project setup, lifecycle state holder, versioned JSON persistence, project/layer models, scalar keyframe interpolation, and the export foundation are implemented. Real composition preview, persistent imported-media URI management, media playback, tracking, undo/redo, and production export remain future work.
