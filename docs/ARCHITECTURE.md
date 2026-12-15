# Flow Motion — Architecture Foundation

## Product boundary
Flow Motion is an independent Android motion-graphics editor. The reference APK informs product workflow only; no proprietary source, branding, templates, or bundled assets are reused.

## Platform
- Native Android, Kotlin, and Jetpack Compose.
- Android API 26 minimum; compile/target SDK 35.
- Java 17 toolchain.
- Offline-first project model; media access through Android Storage Access Framework.

## Planned package boundaries
| Package | Responsibility |
| --- | --- |
| core/model | Project, layer, transform, keyframe contracts |
| core/timeline | Frame-time math and interpolation |
| media | Import, metadata, proxy/cache management |
| editor | Selection, tools, undo/redo, editor state |
| tracking | AI/manual tracking and editable 2D/3D anchors |
| preview | Composition preview and render graph |
| export | Encoding, progress, cancellation, validation |
| persistence | Versioned project serialization and migrations |

## Core invariants
- Timeline time uses integer frames; seconds derive from frame rate.
- Layer ranges are non-negative and ordered.
- Keyframes are strictly ordered by frame.
- UI state does not own decoding or rendering work.
- Long-running work is cancellable and reports progress.
- Persisted projects will include a schema version.

## Rendering direction
Keep rendering behind an interface. Benchmark Android Canvas for 2D overlays and OpenGL ES for GPU composition before selecting a production renderer. Video encoding belongs behind an export interface using MediaCodec/MediaMuxer.

## Security and reliability
- Request media access per user action; avoid broad storage permissions.
- Validate imported media metadata and enforce resource limits.
- Keep temporary render files in app-scoped storage.
- Never execute project-provided code or load untrusted native libraries.
- Use bounded caches and deterministic cleanup for decoded frames.

## Implemented in this foundation
Gradle configuration, Compose editor shell, project/layer models, and scalar keyframe interpolation. Preview rendering, persistence, media pipeline, tracking, undo/redo, and export are not yet implemented.
