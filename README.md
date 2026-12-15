# Flow Motion

An independent native Android motion-graphics editor foundation built with Kotlin and Jetpack Compose.

## Current implementation status
- Editor shell with image, video, and audio import through Android Storage Access Framework.
- Initial motion data contracts for tracking points, 3D anchors, transforms, and keyframe interpolation.
- Export foundation: frame scheduler, fallback Canvas renderer, Android MediaCodec AVC encoder, MP4 muxing, progress callbacks, cancellation checks, and output validation.
- Portrait 720p and 1080p export presets.

**Export limitation:** the current renderer draws the project layer model as a fallback composition. Imported media URIs, audio, effects, masks, and animated motion are not yet composited into the exported video. The export pipeline is not yet connected to the editor's EXPORT button.

## Build
Open the repository in Android Studio with JDK 17 and Android SDK 35, then run the `app` configuration. GitHub Actions runs the debug APK assembly workflow on pushes to `main` and `foundation/**`.

See [Architecture](docs/ARCHITECTURE.md) and [Roadmap](docs/ROADMAP.md).
