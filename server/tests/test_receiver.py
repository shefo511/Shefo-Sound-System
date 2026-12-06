import unittest
from unittest.mock import Mock

from src.receiver import AudioOutput, FRAME_BYTES, HEADER, MAGIC, SAMPLE_RATE

class ReceiverProtocolTests(unittest.TestCase):
    def setUp(self):
        self.output = AudioOutput()
        self.output.proc = Mock()
        self.output.proc.stdin = Mock()

    def packet(self, sequence=1, payload=None):
        payload = payload if payload is not None else bytes(FRAME_BYTES)
        return HEADER.pack(MAGIC, sequence, SAMPLE_RATE) + payload

    def test_rejects_wrong_magic_and_wrong_size(self):
        self.output.accept(b"NOPE" + self.packet()[4:])
        self.output.accept(self.packet()[:-1])
        self.assertEqual(self.output.buffer, {})

    def test_accepts_stereo_frame_and_drains_after_jitter_target(self):
        for sequence in range(10, 16):
            self.output.accept(self.packet(sequence))
        self.assertTrue(self.output.started)
        self.assertEqual(self.output.buffer, {})
        self.assertEqual(self.output.proc.stdin.write.call_count, 6)

    def test_volume_is_clamped(self):
        self.assertEqual(self.output.set_volume(150), 100)
        self.assertEqual(self.output.set_volume(-10), 0)

    def test_gain_mutes_pcm_at_zero(self):
        pcm = (1000).to_bytes(2, "little", signed=True) * (FRAME_BYTES // 2)
        self.output.set_volume(0)
        self.assertEqual(self.output._apply_gain(pcm), bytes(FRAME_BYTES))

if __name__ == "__main__":
    unittest.main()
