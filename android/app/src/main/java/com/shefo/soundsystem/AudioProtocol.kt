package com.shefo.soundsystem

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * UDP v1 packet: magic "SHF2", unsigned sequence (32-bit), sample rate (32-bit),
 * followed by interleaved signed PCM16 little-endian stereo samples.
 */
object AudioProtocol {
    const val AUDIO_PORT = 5010
    const val CONTROL_PORT = 5011
    const val SAMPLE_RATE = 48_000
    const val CHANNELS = 2
    const val FRAME_MS = 5
    const val SAMPLES_PER_FRAME = SAMPLE_RATE * FRAME_MS / 1000
    const val HEADER_BYTES = 12
    const val PAYLOAD_BYTES = SAMPLES_PER_FRAME * CHANNELS * 2
    const val SERVICE_TYPE = "_shefo-sound._udp."

    fun packet(sequence: Int, pcm: ByteArray): ByteArray {
        require(pcm.size == PAYLOAD_BYTES) { "Expected $PAYLOAD_BYTES PCM bytes, got ${pcm.size}" }
        val buffer = ByteBuffer.allocate(HEADER_BYTES + pcm.size).order(ByteOrder.BIG_ENDIAN)
        buffer.put(byteArrayOf('S'.code.toByte(), 'H'.code.toByte(), 'F'.code.toByte(), '2'.code.toByte()))
        buffer.putInt(sequence)
        buffer.putInt(SAMPLE_RATE)
        buffer.put(pcm)
        return buffer.array()
    }
}
