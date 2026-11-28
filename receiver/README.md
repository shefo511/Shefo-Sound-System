# Debian UDP Receiver

This receiver is intentionally independent from Shairport Sync and does not change or stop any existing audio service.

## One-time installation (Debian 12)

From the repository root, run:

```bash
sudo bash receiver/install.sh
```

The installer installs `python3` and `alsa-utils`, places the receiver under `/opt/shefo-sound-system`, creates a dedicated systemd service, and enables it at boot. It listens on UDP `0.0.0.0:5005` and plays signed 16-bit little-endian PCM, 16 kHz, mono, through ALSA's `default` device.

## Check the service

```bash
sudo systemctl status shefo-sound-system --no-pager
sudo journalctl -u shefo-sound-system -f
```

To restart or stop only this receiver:

```bash
sudo systemctl restart shefo-sound-system
sudo systemctl stop shefo-sound-system
```

## Audio device selection

List ALSA playback devices:

```bash
aplay -l
aplay -L
```

The service initially uses `default`. If the server's default ALSA route is not the AUX-connected output, edit only the `ExecStart` device argument in `/etc/systemd/system/shefo-sound-system.service`, then run `sudo systemctl daemon-reload && sudo systemctl restart shefo-sound-system`.

## Manual foreground run (optional)

```bash
python3 receiver/receiver.py --port 5005 --device default
```

Stop the foreground receiver with Ctrl+C.
