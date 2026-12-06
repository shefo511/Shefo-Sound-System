# Linux receiver

The receiver accepts sequenced stereo PCM16 datagrams, applies a bounded reorder/jitter buffer and software output gain, and plays audio through ALSA using `aplay`.

## Ports

| Port | Protocol | Purpose |
|---|---|---|
| 5010 | UDP | Stereo PCM audio |
| 5011 | TCP | Health, status and output-volume API |

The Android client and receiver share protocol v1: a 12-byte network-order header (`SHF2`, 32-bit sequence, 32-bit sample rate) followed by one 5 ms interleaved PCM16 stereo frame at 48 kHz.

## Requirements

- Linux with a working ALSA playback device.
- Docker Engine / Compose.
- `/dev/snd` exposed to the container.
- Host networking (required for mDNS and convenient LAN discovery).

## CasaOS deployment

1. Open CasaOS → App Store → Custom Install.
2. Choose Compose installation and paste the contents of `docker-compose.yml`.
3. Keep `network_mode: host` and the `/dev/snd` device mapping.
4. Deploy and inspect the container logs.
5. Verify from a LAN client: `http://SERVER_IP:5011/health`.
6. UDP audio is received on port 5010.

The initial configuration uses ALSA device `default`. If the host has multiple sound cards, identify the desired device with `aplay -l` on Debian and set `SHEFO_ALSA_DEVICE` accordingly.

## GHCR image access

The Compose file pulls `ghcr.io/shefo511/shefo-sound-system-server:latest`. Since the source repository is private, check the container package visibility in GitHub Packages before deploying. The easiest CasaOS setup is to make this container package **Public** in its package settings. If you keep it private, authenticate Docker on Debian with a GitHub token that has `read:packages` permission before deploying; never put that token in this repository or Compose file.

## API

- `GET /health` — container health.
- `GET /api/status` — streaming state, volume and audio format.
- `PUT /api/volume` — JSON body `{"volume":0..100}`; controls receiver output gain, not phone volume.

## Tests

From the repository root:

```bash
python -m pip install -r server/requirements.txt
cd server
python -m unittest discover -s tests -v
```

## Test tone

With the receiver running, execute this on any LAN machine that has Python 3:

```bash
python server/tools/send_test_tone.py SERVER_IP
```

A 440 Hz stereo tone should be audible from the server's selected ALSA output. Stop it with Ctrl+C.

The legacy receiver on UDP 5005 is not touched; this implementation uses UDP 5010 and HTTP 5011.
