#!/usr/bin/env python3
"""Minimal UDP PCM receiver for Shefo Sound System.

Protocol: raw signed 16-bit little-endian PCM, 16 kHz, mono.
Each UDP datagram contains an audio chunk (no custom header).
"""

import argparse
import signal
import socket
import subprocess
import sys

SAMPLE_RATE = 16000
CHANNELS = 1
SAMPLE_WIDTH = 2
DEFAULT_PORT = 5005
MAX_DATAGRAM = 4096


def main() -> int:
    parser = argparse.ArgumentParser(description="Receive Shefo Sound System UDP audio")
    parser.add_argument("--host", default="0.0.0.0", help="Address to bind (default: 0.0.0.0)")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="UDP port (default: 5005)")
    parser.add_argument("--device", default="default", help="ALSA device name for aplay")
    args = parser.parse_args()

    if not 1 <= args.port <= 65535:
        parser.error("port must be between 1 and 65535")

    try:
        player = subprocess.Popen(
            [
                "aplay", "-q", "-D", args.device,
                "-t", "raw", "-f", "S16_LE",
                "-r", str(SAMPLE_RATE), "-c", str(CHANNELS),
            ],
            stdin=subprocess.PIPE,
            bufsize=0,
        )
    except FileNotFoundError:
        print("ERROR: aplay was not found. Install it with: sudo apt install alsa-utils", file=sys.stderr)
        return 1
    except OSError as exc:
        print(f"ERROR: could not start aplay: {exc}", file=sys.stderr)
        return 1

    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        sock.bind((args.host, args.port))
    except OSError as exc:
        player.terminate()
        print(f"ERROR: could not bind UDP {args.host}:{args.port}: {exc}", file=sys.stderr)
        return 1

    running = True

    def stop(_signum, _frame):
        nonlocal running
        running = False

    signal.signal(signal.SIGINT, stop)
    signal.signal(signal.SIGTERM, stop)
    print(f"Listening on UDP {args.host}:{args.port}; PCM S16_LE {SAMPLE_RATE} Hz mono -> ALSA {args.device}", flush=True)

    try:
        while running:
            try:
                data, _address = sock.recvfrom(MAX_DATAGRAM)
            except InterruptedError:
                continue
            if not data:
                continue
            # Keep each write aligned to a complete 16-bit PCM sample.
            if len(data) % SAMPLE_WIDTH:
                data = data[:-1]
            if data and player.stdin is not None:
                try:
                    player.stdin.write(data)
                except (BrokenPipeError, OSError):
                    print("ERROR: aplay stopped unexpectedly", file=sys.stderr)
                    return_code = player.poll()
                    print(f"aplay exit code: {return_code}", file=sys.stderr)
                    return 1
    except OSError as exc:
        if running:
            print(f"ERROR: UDP receive failed: {exc}", file=sys.stderr)
            return 1
    finally:
        sock.close()
        if player.stdin is not None:
            try:
                player.stdin.close()
            except OSError:
                pass
        if player.poll() is None:
            player.terminate()
            try:
                player.wait(timeout=2)
            except subprocess.TimeoutExpired:
                player.kill()
                player.wait()
        print("Receiver stopped.", flush=True)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
