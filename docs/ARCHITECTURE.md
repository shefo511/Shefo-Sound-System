# Architecture and engineering decisions

## Components

1. **Android client** — Kotlin + Jetpack Compose UI, MediaProjection-backed playback capture, foreground streaming service, NSD/mDNS discovery, manual receiver configuration and reconnect logic.
2. **Linux receiver** — lightweight UDP receiver, packet validation/reordering, bounded jitter buffer, software gain and ALSA output.
3. **Control plane** — small HTTP API for health, receiver status and output-volume updates. Audio remains on UDP.
4. **Deployment** — Docker image, Compose configuration, ALSA device passthrough and CasaOS instructions.
5. **Delivery** — GitHub Actions for Android validation/artifacts and versioned GHCR images.

## Audio pipeline

Android playback capture -> stereo PCM frames -> sequenced UDP datagrams -> receiver packet validation -> bounded jitter buffer -> software gain -> ALSA playback.

PCM is the initial reference transport because it avoids codec delay and keeps the first end-to-end implementation deterministic. The packet format must be versioned and include a sequence number and stream/session identifier. Packet size must stay within a safe LAN MTU; the initial target is short frames (around 5 ms) and a configurable 20–40 ms receiver buffer.

A codec such as Opus may be introduced only after measurements show a practical benefit on the target hardware. The design must not claim zero latency; capture, scheduling, network and ALSA buffering all contribute.

## Android capture and privacy

- Minimum API: 29.
- Use Audio Playback Capture, not microphone recording.
- Request MediaProjection consent for each capture session as required by Android.
- Declare and run the appropriate media-projection foreground service for supported Android versions.
- Capture only eligible playback usages and surface source-app capture restrictions to the user.
- Never save captured audio to persistent storage.

## Discovery and resilience

Advertise and discover a dedicated mDNS/NSD service. Provide manual IPv4/hostname entry when multicast discovery is blocked. Treat discovery, control-plane health and UDP audio as separate states. On network changes, stop stale streaming state, rediscover/revalidate the receiver and resume only while the active MediaProjection session remains valid.

## Volume

The Android slider controls receiver output volume, not phone media volume. The receiver applies software gain before ALSA output so it works even when the host mixer has no usable hardware volume control. Volume is clamped to 0–100 and persisted by the receiver.

## Performance and release criteria

- Bounded packet and audio buffers.
- No unbounded allocations in the hot audio path.
- Explicit sample rate, channel count, sample format and protocol version.
- CI build and static validation pass.
- End-to-end test on the target Android phone and Debian receiver.
- Verified lockscreen behavior, reconnect behavior, source-app capture restrictions and volume control.
- Documented measured latency; do not publish a latency promise without measurement.

## Target deployment

The current home receiver is a low-power Debian 12 machine. Keep the server dependency footprint small, avoid heavyweight media frameworks and expose only the LAN ports needed for audio and control.
