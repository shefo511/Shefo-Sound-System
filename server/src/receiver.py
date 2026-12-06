from __future__ import annotations

import array
import json
import logging
import os
import socket
import struct
import subprocess
import tempfile
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from zeroconf import ServiceInfo, Zeroconf

LOG = logging.getLogger("shefo.receiver")
MAGIC = b"SHF2"
HEADER = struct.Struct("!4sII")
SAMPLE_RATE = int(os.getenv("SHEFO_SAMPLE_RATE", "48000"))
CHANNELS = 2
FRAME_MS = 5
FRAME_BYTES = SAMPLE_RATE * FRAME_MS // 1000 * CHANNELS * 2
AUDIO_PORT = int(os.getenv("SHEFO_AUDIO_PORT", "5010"))
CONTROL_PORT = int(os.getenv("SHEFO_CONTROL_PORT", "5011"))
JITTER_MS = max(10, min(100, int(os.getenv("SHEFO_JITTER_MS", "25"))))
ALSA_DEVICE = os.getenv("SHEFO_ALSA_DEVICE", "default")

class AudioOutput:
    def __init__(self, state_file: str | None = None) -> None:
        self.state_file = state_file if state_file is not None else os.getenv("SHEFO_STATE_FILE", "/data/volume.json")
        initial_volume = int(os.getenv("SHEFO_VOLUME", "80"))
        try:
            with open(self.state_file, "r", encoding="utf-8") as state:
                initial_volume = int(json.load(state).get("volume", initial_volume))
        except (OSError, ValueError, TypeError, json.JSONDecodeError):
            pass
        self.volume = max(0, min(100, initial_volume))
        self.lock = threading.Lock()
        self.proc: subprocess.Popen | None = None
        self.last_sequence: int | None = None
        self.buffer: dict[int, bytes] = {}
        self.started = False
        self.last_packet = 0.0

    def start(self) -> None:
        command = [
            "aplay", "-q", "-D", ALSA_DEVICE, "-t", "raw",
            "-f", "S16_LE", "-r", str(SAMPLE_RATE), "-c", str(CHANNELS),
            "--buffer-time=40000", "--period-time=5000",
        ]
        self.proc = subprocess.Popen(command, stdin=subprocess.PIPE, bufsize=0)
        LOG.info("ALSA playback started: %s", " ".join(command))

    def accept(self, packet: bytes) -> None:
        if len(packet) != HEADER.size + FRAME_BYTES:
            return
        magic, sequence, rate = HEADER.unpack_from(packet)
        if magic != MAGIC or rate != SAMPLE_RATE:
            return
        payload = packet[HEADER.size:]
        with self.lock:
            if self.last_sequence is None or time.monotonic() - self.last_packet > 1.0:
                self.buffer.clear()
                self.last_sequence = (sequence - 1) & 0xFFFFFFFF
                self.started = False
            delta = (sequence - self.last_sequence) & 0xFFFFFFFF
            if delta == 0 or delta > 0x7FFFFFFF:
                return
            if delta > 64:
                self.buffer.clear()
                self.last_sequence = sequence - 1
            self.buffer[sequence] = payload
            self.last_packet = time.monotonic()
            if len(self.buffer) >= max(2, JITTER_MS // FRAME_MS):
                self.started = True
            if self.started:
                self._drain_locked()

    def _drain_locked(self) -> None:
        assert self.proc and self.proc.stdin
        while self.last_sequence is not None:
            expected = (self.last_sequence + 1) & 0xFFFFFFFF
            payload = self.buffer.pop(expected, None)
            if payload is None:
                if self.buffer:
                    # Bound latency: after a missing frame, skip forward to the
                    # nearest queued frame rather than allowing the queue to grow.
                    nearest = min(self.buffer, key=lambda s: (s - expected) & 0xFFFFFFFF)
                    gap = (nearest - expected) & 0xFFFFFFFF
                    if gap <= 4:
                        payload = bytes(FRAME_BYTES * gap) + self.buffer.pop(nearest)
                        self.last_sequence = (nearest - 1) & 0xFFFFFFFF
                    else:
                        break
                else:
                    break
            if payload:
                self.proc.stdin.write(self._apply_gain(payload))
            self.last_sequence = (self.last_sequence + 1) & 0xFFFFFFFF

    def _apply_gain(self, pcm: bytes) -> bytes:
        gain = self.volume / 100.0
        if gain >= 0.999:
            return pcm
        samples = array.array("h")
        samples.frombytes(pcm)
        if samples.itemsize != 2:
            return pcm
        for i, sample in enumerate(samples):
            samples[i] = max(-32768, min(32767, int(sample * gain)))
        return samples.tobytes()

    def set_volume(self, value: int) -> int:
        with self.lock:
            self.volume = max(0, min(100, value))
            if self.state_file:
                try:
                    directory = os.path.dirname(self.state_file) or "."
                    os.makedirs(directory, exist_ok=True)
                    fd, temporary = tempfile.mkstemp(prefix="volume-", suffix=".json", dir=directory)
                    with os.fdopen(fd, "w", encoding="utf-8") as state:
                        json.dump({"volume": self.volume}, state)
                    os.replace(temporary, self.state_file)
                except OSError as error:
                    LOG.warning("Could not persist output volume: %s", error)
            return self.volume

    def status(self) -> dict:
        return {
            "status": "streaming" if time.monotonic() - self.last_packet < 3 else "idle",
            "volume": self.volume,
            "sample_rate": SAMPLE_RATE,
            "channels": CHANNELS,
            "frame_ms": FRAME_MS,
            "jitter_ms": JITTER_MS,
        }

output = AudioOutput()

class ControlHandler(BaseHTTPRequestHandler):
    def do_GET(self) -> None:
        if self.path not in ("/health", "/api/status"):
            self.send_error(404)
            return
        body = json.dumps({"ok": True, **output.status()}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def do_PUT(self) -> None:
        if self.path != "/api/volume":
            self.send_error(404)
            return
        try:
            length = min(1024, int(self.headers.get("Content-Length", "0")))
            data = json.loads(self.rfile.read(length))
            volume = output.set_volume(int(data["volume"]))
            body = json.dumps({"ok": True, "volume": volume}).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        except (ValueError, KeyError, json.JSONDecodeError):
            self.send_error(400, "Expected JSON body: {\"volume\": 0..100}")

    def log_message(self, fmt: str, *args: object) -> None:
        LOG.info("control %s - %s", self.address_string(), fmt % args)

def get_lan_ip() -> str:
    """Return the outbound LAN IPv4 address used for mDNS advertisement."""
    probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        probe.connect(("192.0.2.1", 9))
        return probe.getsockname()[0]
    except OSError:
        for address in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            candidate = address[4][0]
            if not candidate.startswith("127."):
                return candidate
        return "127.0.0.1"
    finally:
        probe.close()


def main() -> None:
    logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"), format="%(asctime)s %(levelname)s %(message)s")
    output.start()
    audio = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    audio.setsockopt(socket.SOL_SOCKET, socket.SO_RCVBUF, 1 << 20)
    audio.bind(("0.0.0.0", AUDIO_PORT))
    LOG.info("UDP audio listening on 0.0.0.0:%d", AUDIO_PORT)

    def receive() -> None:
        while True:
            packet, _ = audio.recvfrom(4096)
            output.accept(packet)

    threading.Thread(target=receive, name="udp-audio", daemon=True).start()
    http = ThreadingHTTPServer(("0.0.0.0", CONTROL_PORT), ControlHandler)
    info = ServiceInfo(
        "_shefo-sound._udp.local.",
        "Shefo Sound Receiver._shefo-sound._udp.local.",
        addresses=[socket.inet_aton(local_ip)],
        port=AUDIO_PORT,
        properties={"control_port": str(CONTROL_PORT), "protocol": "1"},
        server="shefo-sound.local.",
    )
    zeroconf = Zeroconf()
    zeroconf.register_service(info)
    LOG.info("mDNS service advertised at %s; control HTTP on :%d", local_ip, CONTROL_PORT)
    try:
        http.serve_forever()
    finally:
        zeroconf.unregister_service(info)
        zeroconf.close()
        audio.close()
        if output.proc:
            output.proc.terminate()

if __name__ == "__main__":
    main()
