package com.shefo.soundsystem

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class AudioStreamService : Service() {
    private var projection: MediaProjection? = null
    private var recorder: AudioRecord? = null
    private var socket: DatagramSocket? = null
    private val running = AtomicBoolean(false)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopStreaming()
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        }
        val host = intent?.getStringExtra(EXTRA_HOST) ?: return START_NOT_STICKY
        if (data == null || running.get()) return START_NOT_STICKY

        startForeground(NOTIFICATION_ID, notification("Preparing audio capture"))
        val power = getSystemService(PowerManager::class.java)
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ShefoSound:AudioStream").apply { acquire() }
        try {
            val manager = getSystemService(MediaProjectionManager::class.java)
            projection = manager.getMediaProjection(resultCode, data)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopStreaming()
                    stopSelf()
                }
            }, null)
            startCapture(host)
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to start playback capture", t)
            stopStreaming()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startCapture(host: String) {
        val p = projection ?: return
        val config = AudioPlaybackCaptureConfiguration.Builder(p)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(AudioProtocol.SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()
        val minBytes = AudioRecord.getMinBufferSize(
            AudioProtocol.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferBytes = maxOf(minBytes, AudioProtocol.PAYLOAD_BYTES * 4)
        val audioRecord = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setAudioPlaybackCaptureConfig(config)
            .build()
        check(audioRecord.state == AudioRecord.STATE_INITIALIZED) { "Playback capture AudioRecord failed to initialize" }
        var activeSocket = DatagramSocket()
        val address = InetAddress.getByName(host)
        recorder = audioRecord
        socket = activeSocket
        running.set(true)
        audioRecord.startRecording()
        updateNotification("Streaming to $host")
        thread(name = "ShefoAudioCapture", priority = Thread.MAX_PRIORITY) {
            val pcm = ByteArray(AudioProtocol.PAYLOAD_BYTES)
            var sequence = 0
            try {
                while (running.get()) {
                    var offset = 0
                    while (offset < pcm.size && running.get()) {
                        val count = audioRecord.read(pcm, offset, pcm.size - offset, AudioRecord.READ_BLOCKING)
                        if (count < 0) throw IllegalStateException("Audio capture read failed: $count")
                        offset += count
                    }
                    if (offset == pcm.size && running.get()) {
                        val bytes = AudioProtocol.packet(sequence++, pcm)
                        try {
                            activeSocket.send(DatagramPacket(bytes, bytes.size, address, AudioProtocol.AUDIO_PORT))
                        } catch (networkError: java.io.IOException) {
                            Log.w(TAG, "UDP send failed; attempting socket recovery", networkError)
                            try { activeSocket.close() } catch (_: Throwable) {}
                            Thread.sleep(250)
                            if (running.get()) {
                                activeSocket = DatagramSocket()
                                socket = activeSocket
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Audio stream stopped", t)
                stopSelf()
            } finally {
                stopStreaming()
                stopSelf()
            }
        }
    }

    private fun stopStreaming() {
        if (!running.getAndSet(false) && recorder == null && projection == null && wakeLock == null) return
        try { recorder?.stop() } catch (_: Throwable) {}
        try { recorder?.release() } catch (_: Throwable) {}
        recorder = null
        try { socket?.close() } catch (_: Throwable) {}
        socket = null
        val oldProjection = projection
        projection = null
        try { oldProjection?.stop() } catch (_: Throwable) {}
        try { wakeLock?.release() } catch (_: Throwable) {}
        wakeLock = null
    }

    private fun notification(message: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Shefo Sound", NotificationManager.IMPORTANCE_LOW))
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Shefo Sound")
            .setContentText(message)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(message))
    }

    override fun onDestroy() { stopStreaming(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.shefo.soundsystem.STOP"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "projectionData"
        const val EXTRA_HOST = "host"
        private const val CHANNEL = "shefo_stream"
        private const val NOTIFICATION_ID = 2001
        private const val TAG = "ShefoAudio"
    }
}
