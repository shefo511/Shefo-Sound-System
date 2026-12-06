# Linux receiver

The receiver accepts sequenced stereo audio packets from the Android client, applies a bounded jitter buffer and output gain, and writes audio to the selected ALSA device.

## Deployment requirements

- Linux host with a working ALSA playback device.
- Docker Engine and Docker Compose.
- Container access to `/dev/snd`.
- Host networking for LAN discovery and low-friction UDP reception.
- A dedicated UDP audio port and HTTP control/status port.

## Operational requirements

- Graceful startup/shutdown and useful health/status reporting.
- Bounded memory use and no unbounded packet queue.
- Configurable jitter-buffer target and output device.
- Server-side software volume control from 0–100%.
- mDNS service advertisement for automatic Android discovery.
- Clear logs for audio device and network failures.

See [CasaOS deployment documentation](../docs/ARCHITECTURE.md) while the deployable receiver is implemented.
