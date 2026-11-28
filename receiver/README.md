# Debian UDP Receiver

This receiver is intentionally independent from Shairport Sync.

## Requirements

Install ALSA utilities:

```bash
sudo apt update
sudo apt install alsa-utils
```

## Run

From the repository root:

```bash
python3 receiver/receiver.py --port 5005 --device default
```

The receiver listens on UDP port 5005 and plays raw PCM audio through the default ALSA device. The initial format is signed 16-bit little-endian, 16 kHz, mono.

To select a specific ALSA device, pass its name with `--device`. List devices with:

```bash
aplay -l
```

Stop the receiver with Ctrl+C.
