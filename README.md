# Flow Motion

An independent native Android motion-graphics editor built with Kotlin and Jetpack Compose.

## Current implementation status
- Home screen and project browser with create, open, rename, duplicate, and delete actions.
- Project setup for aspect ratio, resolution, frame rate, duration, and background.
- Versioned JSON project storage in app-private storage with atomic writes, validation, and schema-0 migration.
- Editor shell with image, video, and audio import through Android Storage Access Framework.
- Initial motion data contracts for tracking points, 3D anchors, transforms, and keyframe interpolation.
- Export foundation: frame scheduler, fallback Canvas renderer, Android MediaCodec AVC encoder, MP4 muxing, progress callbacks, cancellation checks, and output validation.
- Editor export flow connected to MP4 destination selection, progress, cancellation, and result status.

**Current limitations:** imported media URI grants are not yet persisted with projects. The renderer draws a fallback layer composition; imported media, audio, effects, masks, and animated motion are not yet composited into exported video. The editor's transport and timeline are still prototype interactions.

## Build
Open the repository in Android Studio with JDK 17 and Android SDK 35. CI runs JVM unit tests and assembles the debug APK using Gradle 8.9.

See Architecture, Reference Audit, and Roadmap documentation.
