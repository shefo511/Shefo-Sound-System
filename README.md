# Shefo Sound System

A lightweight Android-to-Debian Wi-Fi audio streaming project.

## MVP 0.1

The first milestone validates the complete audio path before adding advanced capture modes:

1. Android app requests microphone permission and captures microphone audio.
2. The app sends mono PCM audio frames over the local network using UDP.
3. A lightweight Python receiver on Debian accepts the frames and plays them through ALSA.

## Planned architecture

- `android/` — Android app (Kotlin, Gradle).
- `receiver/` — lightweight Debian receiver.
- `.github/workflows/` — GitHub Actions Android APK build.
- `docs/` — protocol and setup notes.

## Initial audio protocol

- Transport: UDP
- Default port: `5005`
- Audio format: PCM signed 16-bit little-endian
- Sample rate: `16000 Hz`
- Channels: mono

This simple format is for the first connectivity/audio-path test. Opus compression, buffering controls, system-audio capture, app-audio capture, file playback, and URL streaming are later milestones.

## Debian receiver

The receiver will be standalone and will not modify or replace any existing Shairport Sync configuration.

## Android limitations

Microphone capture requires runtime permission. System/app playback capture will be evaluated separately because Android versions and individual apps can restrict playback capture.

## Status

Project initialized. MVP implementation is next.