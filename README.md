# Shefo Sound System

Low-latency stereo audio streaming from Android apps and games to a Linux audio receiver over the local network.

This repository is the clean production codebase for Shefo Sound System. The previous implementation has been removed from the active branches; its Git history remains available.

## Product goals

- Capture eligible Android app/game playback using Android Audio Playback Capture (Android 10 / API 29+).
- Never open or record the microphone.
- Stream stereo audio over the local network with low and predictable latency.
- Discover the receiver automatically through mDNS, with manual IP entry as a fallback.
- Continue in a foreground service while the phone is locked, subject to Android system restrictions.
- Reconnect safely after temporary network interruptions.
- Control receiver output volume from the Android app.
- Run the receiver in Docker with ALSA access and CasaOS-friendly deployment instructions.
- Build signed/release-ready Android artifacts and publish versioned server images through GitHub Actions.

## Repository layout

```
android/       Android application (Kotlin, Jetpack Compose)
server/        Linux audio receiver and Docker deployment
docs/          Architecture, protocol, operations and troubleshooting
.github/       CI, release and container publishing workflows
```

## Compatibility

- Android: API 29+ (Android 10+). Actual playback capture depends on the source app allowing capture.
- Receiver: Linux with ALSA playback device; Docker Engine with host networking and /dev/snd passthrough.
- Network: phone and receiver must be reachable on the same LAN/VLAN. Wi-Fi client isolation can prevent discovery and streaming.

## Important Android limitation

Android playback capture is not universal. Apps can opt out of capture, and DRM/protected playback may be unavailable. Android requires user approval for MediaProjection and the RECORD_AUDIO runtime permission for the playback-capture API, but this application must not create a microphone AudioRecord or request microphone input.

## Development and releases

The project is designed around reproducible GitHub Actions builds. Pushes and pull requests run validation; version tags (for example, `v2.0.0`) publish release artifacts and the receiver container image.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [android/README.md](android/README.md), and [server/README.md](server/README.md).

## Project status

The clean production implementation is now in place for the first end-to-end milestone: Android playback capture client, UDP receiver, mDNS discovery, control API, persistent output volume, Docker/CasaOS deployment, test-tone utility and CI/release workflows. Server unit tests and container build have passed in GitHub Actions. Android APK compilation is still being validated, and real-device end-to-end playback has not yet been certified. A release is not considered ready until Android CI passes and audio is verified on the target phone and receiver.
