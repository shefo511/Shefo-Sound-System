# Android application

The Android client is a native Kotlin application using Jetpack Compose.

## Requirements

- Android 10 / API 29 or newer.
- The phone and receiver must be on the same reachable LAN.
- The receiver must expose UDP 5010 and TCP 5011.

## Playback capture and privacy

- Captures eligible app/game playback through Android Audio Playback Capture.
- Does not initialize microphone input, camera capture, or video recording.
- Android requires the `RECORD_AUDIO` runtime permission for the playback-capture API and a separate MediaProjection approval dialog. The app uses the permission for playback capture only; it does not create a microphone AudioRecord.
- Capture is limited to eligible playback usages (media and games). Apps may opt out, and protected/DRM audio may be unavailable.
- Captured audio is streamed to the receiver and is not saved to phone storage.

## First launch

1. Install the debug APK from the latest successful **Android CI** workflow artifact.
2. Open Shefo Sound and allow the Android audio-capture permission.
3. Approve the Android capture dialog.
4. Wait for automatic receiver discovery. If it does not appear, enter the Debian server's LAN IP manually.
5. Confirm the receiver shows as online, then tap START.
6. Use OUTPUT VOLUME to adjust the receiver AUX output. This does not change the phone's own volume.

## Samsung background behavior

For long sessions with the screen locked, set the app battery usage to **Unrestricted** in Android app battery settings. Keep the foreground notification active while streaming. Samsung may still apply device-specific background restrictions.

## Network and troubleshooting

- Discovery uses mDNS/NSD. Guest Wi-Fi, VLAN separation, multicast filtering or AP/client isolation can block discovery.
- Manual IP entry bypasses discovery but does not bypass routing/firewall restrictions.
- The displayed server RTT measures the HTTP control endpoint round trip. It is not a measurement of full end-to-end audio latency.
- If a source app blocks playback capture, the stream can remain connected while that app produces silence. Try an app that permits playback capture.
- The receiver uses UDP 5010 for audio and TCP 5011 for control. The previous legacy receiver port 5005 is not changed.

## Build

GitHub Actions provisions JDK, Gradle and Android SDK, then builds `android/app/build/outputs/apk/debug/app-debug.apk`. No local Android SDK installation is required for the maintainer.
