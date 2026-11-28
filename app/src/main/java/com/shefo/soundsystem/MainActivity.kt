package com.shefo.soundsystem

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

class MainActivity : Activity() {
    companion object {
        private const val REQUEST_RECORD_AUDIO = 1001
        private const val DEFAULT_SERVER = "192.168.100.5"
        private const val PORT = 5005
        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_BYTES = 640 // 20 ms of 16 kHz, mono, 16-bit PCM
    }

    private lateinit var serverInput: EditText
    private lateinit var statusText: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button

    @Volatile private var streaming = false
    private var streamThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var socket: DatagramSocket? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        buildInterface()
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(android.graphics.Color.rgb(7, 17, 14))
        }

        val title = TextView(this).apply {
            text = "SHEFO SOUND SYSTEM"
            textSize = 24f
            setTextColor(android.graphics.Color.rgb(0, 201, 141))
            gravity = Gravity.CENTER
        }
        root.addView(title, matchWrap())

        val subtitle = TextView(this).apply {
            text = "Wi-Fi Audio • Microphone Test"
            textSize = 14f
            setTextColor(android.graphics.Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 32)
        }
        root.addView(subtitle, matchWrap())

        serverInput = EditText(this).apply {
            setSingleLine(true)
            setText(DEFAULT_SERVER)
            hint = "Debian server IP"
            setTextColor(android.graphics.Color.WHITE)
            setHintTextColor(android.graphics.Color.GRAY)
            setPadding(16, 12, 16, 12)
            setBackgroundColor(android.graphics.Color.rgb(22, 39, 33))
        }
        root.addView(serverInput, matchWrap())

        startButton = Button(this).apply {
            text = "START STREAMING"
            setOnClickListener { requestAndStart() }
        }
        val startParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 24 }
        root.addView(startButton, startParams)

        stopButton = Button(this).apply {
            text = "STOP"
            isEnabled = false
            setOnClickListener { stopStreaming() }
        }
        root.addView(stopButton, matchWrap())

        statusText = TextView(this).apply {
            text = "Status: Idle"
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        }
        root.addView(statusText, matchWrap())

        setContentView(root)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun requestAndStart() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_RECORD_AUDIO)
            return
        }
        startStreaming()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_RECORD_AUDIO) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startStreaming()
            } else {
                showStatus("Microphone permission denied")
            }
        }
    }

    private fun startStreaming() {
        if (streaming) return
        val host = serverInput.text.toString().trim()
        if (host.isEmpty()) {
            Toast.makeText(this, "Enter the server IP address", Toast.LENGTH_SHORT).show()
            return
        }

        startButton.isEnabled = false
        showStatus("Connecting to $host:$PORT…")
        streamThread = thread(name = "ShefoAudioSender") {
            try {
                val address = InetAddress.getByName(host)
                val minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuffer <= 0) error("AudioRecord is not supported on this device")

                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuffer * 2, CHUNK_BYTES * 4)
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    error("Could not initialize microphone")
                }

                val udp = DatagramSocket()
                audioRecord = recorder
                socket = udp
                recorder.startRecording()
                streaming = true
                runOnUiThread {
                    stopButton.isEnabled = true
                    startButton.isEnabled = false
                    showStatus("Streaming microphone to $host:$PORT")
                }

                val buffer = ByteArray(CHUNK_BYTES)
                while (streaming) {
                    val count = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                    if (count > 0) {
                        udp.send(DatagramPacket(buffer, count, address, PORT))
                    } else if (count < 0) {
                        error("Microphone read failed: $count")
                    }
                }
            } catch (exception: Exception) {
                runOnUiThread { showStatus("Error: ${exception.message ?: "unknown"}") }
            } finally {
                streaming = false
                try { audioRecord?.stop() } catch (_: Exception) {}
                audioRecord?.release()
                audioRecord = null
                socket?.close()
                socket = null
                runOnUiThread {
                    startButton.isEnabled = true
                    stopButton.isEnabled = false
                    if (statusText.text.toString().startsWith("Streaming")) {
                        showStatus("Status: Stopped")
                    }
                }
            }
        }
    }

    private fun stopStreaming() {
        streaming = false
        try { socket?.close() } catch (_: Exception) {}
        showStatus("Stopping…")
    }

    private fun showStatus(message: String) {
        statusText.text = "Status: $message"
    }

    override fun onDestroy() {
        stopStreaming()
        super.onDestroy()
    }
}
