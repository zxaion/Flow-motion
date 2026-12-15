# Flow Motion

An independent native Android motion-graphics editor built with Kotlin and Jetpack Compose.

## Current implementation status
- Home screen and project browser with create, open, rename, duplicate, and delete actions.
- Project setup for aspect ratio, resolution, frame rate, duration, and background.
- Versioned JSON project storage in app-private storage with atomic writes, validation, schema-0 migration, and recovery after process recreation.
- Last active project and navigation route are restored on relaunch; stale or deleted project references safely return to Home.
- Editor shell with image, video, and audio import through Android Storage Access Framework.
- Persisted media source references (URI, MIME type, duration) with retained read grants.
- Bounded thumbnail and waveform caches, selected video/audio playback preview, and timeline synchronization.
- Motion authoring for X/Y/scale/rotation/opacity keyframes, easing preset graph preview, manual tracking-point placement, editable 3D transform/anchor axes, null-object layers, and validated parent hierarchy.
- Export pipeline: frame scheduler, Canvas multi-layer image/video compositor, animated 2D transform evaluation, parent-position inheritance, Android MediaCodec AVC encoding, MP4 muxing, progress callbacks, cancellation checks, and output validation.
- Editor export flow connected to MP4 destination selection, progress, cancellation, and result status.

**Current limitations:** export now composites imported images/videos and evaluates animated 2D transforms, and it can passthrough AAC audio sources as separate tracks with timeline offsets. It does not mix audio tracks or transcode non-AAC sources, render effects or masks, inherit parent scale/rotation, or perform perspective 3D rendering. The live preview still handles one selected media source at a time. If Android or a document provider revokes a persisted URI grant, the source must be re-imported. Device-level provider/codec tests and memory/performance profiling remain outstanding.

## Build
Open the repository in Android Studio with JDK 17 and Android SDK 35. CI runs JVM unit tests and assembles the debug APK using Gradle 8.9.

See Architecture, Reference Audit, and Roadmap documentation.

Editable spline handles, AI tracking inference, evaluated animated motion in the live composition preview, and animated motion in MP4 export are not yet implemented.
