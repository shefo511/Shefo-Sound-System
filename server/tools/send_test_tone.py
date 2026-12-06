#!/usr/bin/env python3
"""Send a 440 Hz stereo PCM test tone to a running Shefo receiver."""
import math
import socket
import struct
import sys
import time

HOST = sys.argv[1] if len(sys.argv) > 1 else "127.0.0.1"
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 5010
RATE = 48_000
FRAME_MS = 5
SAMPLES = RATE * FRAME_MS // 1000
HEADER = struct.Struct("!4sII")
sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
sequence = 0
phase = 0
print(f"Sending 440 Hz stereo test tone to {HOST}:{PORT}; Ctrl+C to stop")
try:
    while True:
        samples = []
        for _ in range(SAMPLES):
            value = int(math.sin(phase) * 6000)
            samples.extend((value, value))
            phase += 2 * math.pi * 440 / RATE
            if phase >= 2 * math.pi:
                phase -= 2 * math.pi
        payload = struct.pack("<" + "h" * len(samples), *samples)
        sock.sendto(HEADER.pack(b"SHF2", sequence & 0xFFFFFFFF, RATE) + payload, (HOST, PORT))
        sequence += 1
        time.sleep(FRAME_MS / 1000)
except KeyboardInterrupt:
    print("\nTest tone stopped")
finally:
    sock.close()
