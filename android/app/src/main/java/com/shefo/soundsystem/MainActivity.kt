package com.shefo.soundsystem

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    private var discoveredHost by mutableStateOf<String?>(null)
    private var discovery: NsdManager? = null
    private var listener: NsdManager.DiscoveryListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        discoverReceiver()
        setContent { ShefoApp(
            initialHost = discoveredHost,
            onStart = { host, code, data ->
                val i = Intent(this, AudioStreamService::class.java).apply {
                    putExtra(AudioStreamService.EXTRA_HOST, host)
                    putExtra(AudioStreamService.EXTRA_RESULT_CODE, code)
                    putExtra(AudioStreamService.EXTRA_DATA, data)
                }
                ContextCompat.startForegroundService(this, i)
            },
            onStop = {
                startService(Intent(this, AudioStreamService::class.java).setAction(AudioStreamService.ACTION_STOP))
            },
            onVolume = { host, volume -> sendVolume(host, volume) },
            onPing = { host -> pingReceiver(host) }
        ) }
    }

    private fun discoverReceiver() {
        val nsd = getSystemService(Context.NSD_SERVICE) as NsdManager
        discovery = nsd
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("_shefo-sound")) {
                    nsd.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            discoveredHost = info.host?.hostAddress
                        }
                    })
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) { discoveredHost = null }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { nsd.stopServiceDiscovery(this) }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { nsd.stopServiceDiscovery(this) }
        }
        listener = l
        try { nsd.discoverServices(AudioProtocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l) } catch (_: Exception) {}
    }

    private suspend fun pingReceiver(host: String): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val started = System.nanoTime()
            val connection = (URL("http://$host:${AudioProtocol.CONTROL_PORT}/api/status").openConnection() as HttpURLConnection)
            connection.requestMethod = "GET"
            connection.connectTimeout = 1200
            connection.readTimeout = 1200
            val code = connection.responseCode
            connection.disconnect()
            if (code == 200) (System.nanoTime() - started) / 1_000_000 else null
        }.getOrNull()
    }

    private suspend fun sendVolume(host: String, volume: Int) = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL("http://$host:${AudioProtocol.CONTROL_PORT}/api/volume").openConnection() as HttpURLConnection)
            connection.requestMethod = "PUT"
            connection.connectTimeout = 1000
            connection.readTimeout = 1000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write("{\"volume\":$volume}".toByteArray()) }
            connection.inputStream.close()
            connection.disconnect()
        }
    }

    override fun onDestroy() {
        listener?.let { runCatching { discovery?.stopServiceDiscovery(it) } }
        super.onDestroy()
    }
}

@Composable
private fun ShefoApp(
    initialHost: String?,
    onStart: (String, Int, Intent) -> Unit,
    onStop: () -> Unit,
    onVolume: suspend (String, Int) -> Unit,
    onPing: suspend (String) -> Long?
) {
    var host by remember(initialHost) { mutableStateOf(initialHost ?: "") }
    var volume by remember { mutableFloatStateOf(80f) }
    var streaming by remember { mutableStateOf(false) }
    var permissionError by remember { mutableStateOf<String?>(null) }
    var pingMs by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(host) {
        while (true) {
            pingMs = if (host.isBlank()) null else onPing(host)
            delay(2500)
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val projectionManager = remember { context.getSystemService(MediaProjectionManager::class.java) }
    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            onStart(host.trim(), result.resultCode, result.data!!)
            streaming = true
            permissionError = null
        } else permissionError = "لازم تسمح بالتقاط صوت التطبيقات لبدء البث"
    }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
        else permissionError = "إذن Android مطلوب لواجهة التقاط صوت التطبيقات؛ الميكروفون لا يتم فتحه"
    }
    val bg = Brush.verticalGradient(listOf(Color(0xFF101916), Color(0xFF050706), Color(0xFF020303)))
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFB6FF4A), background = Color(0xFF050706), surface = Color(0xFF111A16))) {
        Column(
            Modifier.fillMaxSize().background(bg).padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(Modifier.height(14.dp))
            Text("SHEFO", color = Color(0xFFB6FF4A), fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 5.sp)
            Text("SOUND SYSTEM", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(if (streaming) "LIVE AUDIO STREAM" else "WIRELESS ROOM AUDIO", color = Color(0xFF9BAAA0), fontSize = 11.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.size(220.dp).border(1.dp, Color(0xFF46613A), RoundedCornerShape(110.dp)).background(Color(0xFF101A13), RoundedCornerShape(110.dp)).padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val buttonColor by animateColorAsState(if (streaming) Color(0xFF426B25) else Color(0xFFB6FF4A), label = "button")
                Button(
                    onClick = {
                        if (streaming) { onStop(); streaming = false }
                        else if (host.isBlank()) permissionError = "اكتب IP السيرفر أو انتظر اكتشافه على الشبكة"
                        else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.size(166.dp),
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = buttonColor, contentColor = Color(0xFF071006))
                ) {
                    Text(if (streaming) "STOP" else "START", fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                }
            }
            Text(if (streaming) "جاري إرسال صوت التطبيقات والألعاب" else "جاهز للاتصال", color = Color.White, fontSize = 15.sp)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xCC121C17)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF28392E), RoundedCornerShape(22.dp))
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("RECEIVER", color = Color(0xFFB6FF4A), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    OutlinedTextField(
                        value = host, onValueChange = { host = it },
                        label = { Text("Server IP / Hostname") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFB6FF4A), unfocusedBorderColor = Color(0xFF405044),
                            focusedLabelColor = Color(0xFFB6FF4A), unfocusedLabelColor = Color(0xFF8D9B91)
                        )
                    )
                    Text(
                        text = when {
                            host.isBlank() -> "SEARCHING FOR RECEIVER"
                            pingMs != null -> "RECEIVER ONLINE  •  SERVER RTT ${pingMs} ms"
                            else -> "RECEIVER NOT REACHABLE"
                        },
                        color = if (pingMs != null) Color(0xFFB6FF4A) else Color(0xFF9BAAA0),
                        fontSize = 10.sp
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("OUTPUT VOLUME", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("${volume.toInt()}%", color = Color(0xFFB6FF4A), fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = volume, onValueChange = { volume = it },
                        onValueChangeFinished = { scope.launch { onVolume(host.trim(), volume.toInt()) } },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFFB6FF4A), activeTrackColor = Color(0xFFB6FF4A))
                    )
                }
            }
            permissionError?.let { Text(it, color = Color(0xFFFFB4AB), fontSize = 12.sp) }
            Spacer(Modifier.weight(1f))
            Text("PLAYBACK CAPTURE ONLY  •  NO MICROPHONE  •  STEREO 48 kHz", color = Color(0xFF64736A), fontSize = 9.sp, letterSpacing = 0.5.sp)
            Text("Some apps block playback capture or protected audio", color = Color(0xFF59665E), fontSize = 9.sp)
        }
    }
}
