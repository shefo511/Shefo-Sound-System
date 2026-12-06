# Android application

The Android client is a native Kotlin application using Jetpack Compose.

## Product requirements

- Android 10 / API 29 minimum.
- Capture eligible app/game playback with `AudioPlaybackCaptureConfiguration` and `AudioRecord` configured for playback capture only.
- Do not initialize microphone input, camera capture, or video recording.
- Obtain MediaProjection consent explicitly and run capture inside a correctly declared foreground service.
- Support stereo PCM capture, packet sequencing, receiver discovery, manual IP configuration, reconnect handling and a server-volume control.
- Present clear capture-blocked, permission, connection and audio-stream states.

## Capture limitations

Playback capture requires the source application to permit it. Some games, streaming apps, DRM-protected content and apps using restrictive audio policies may not be capturable. The UI must explain this rather than pretending that audio is streaming.

## Build

The Gradle project and CI workflow will be added in the implementation phase. No local Android SDK installation should be required for the maintainer; GitHub Actions will provision the build environment.
