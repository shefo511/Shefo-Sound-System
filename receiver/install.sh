#!/usr/bin/env bash
set -euo pipefail

if [[ "$(id -u)" -ne 0 ]]; then
  echo "Run with sudo: sudo bash receiver/install.sh" >&2
  exit 1
fi

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd -- "$SCRIPT_DIR/.." && pwd)"
DEST="/opt/shefo-sound-system"
SERVICE="/etc/systemd/system/shefo-sound-system.service"

if [[ ! -f "$SCRIPT_DIR/receiver.py" ]]; then
  echo "ERROR: receiver.py not found beside this installer." >&2
  exit 1
fi

export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y python3 alsa-utils

install -d -m 0755 "$DEST/receiver"
install -m 0755 "$SCRIPT_DIR/receiver.py" "$DEST/receiver/receiver.py"

cat > "$SERVICE" <<'UNIT'
[Unit]
Description=Shefo Sound System UDP Audio Receiver
After=network.target sound.target
Wants=network.target

[Service]
Type=simple
ExecStart=/usr/bin/python3 /opt/shefo-sound-system/receiver/receiver.py --host 0.0.0.0 --port 5005 --device default
Restart=on-failure
RestartSec=3
User=root
NoNewPrivileges=true

[Install]
WantedBy=multi-user.target
UNIT

systemctl daemon-reload
systemctl enable --now shefo-sound-system.service
systemctl --no-pager --full status shefo-sound-system.service
