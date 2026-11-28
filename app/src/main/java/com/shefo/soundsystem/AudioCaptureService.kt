package com.shefo.soundsystem
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.*
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.util.Log
import java.net.*
import kotlin.concurrent.thread
class AudioCaptureService:Service(){
 companion object{const val START="com.shefo.soundsystem.START";const val STOP="com.shefo.soundsystem.STOP";const val RESULT_CODE="result_code";const val PROJECTION_DATA="projection_data";const val HOST="host";private const val TAG="ShefoAudio";private const val CHANNEL="shefo_audio";private const val PORT=5005;private const val RATE=48000;private const val PACKET=960}
 @Volatile private var running=false
 private var audio:AudioRecord?=null;private var udp:DatagramSocket?=null;private var projection:MediaProjection?=null
 override fun onBind(intent:Intent?):IBinder?=null
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{if(intent?.action==STOP)stopCapture()else if(intent?.action==START)begin(intent);return START_NOT_STICKY}
 private fun begin(i:Intent){
  if(running)return
  val code=i.getIntExtra(RESULT_CODE,0)
  val data:Intent?=if(Build.VERSION.SDK_INT>=33)i.getParcelableExtra(PROJECTION_DATA,Intent::class.java)else @Suppress("DEPRECATION") i.getParcelableExtra(PROJECTION_DATA)
  val host=i.getStringExtra(HOST).orEmpty();if(data==null||host.isBlank()){stopSelf();return}
  try{
   if(Build.VERSION.SDK_INT>=26)getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL,"Audio streaming",NotificationManager.IMPORTANCE_LOW))
   val nb=if(Build.VERSION.SDK_INT>=26)Notification.Builder(this,CHANNEL)else @Suppress("DEPRECATION") Notification.Builder(this)
   val n=nb.setContentTitle("Shefo Sound System").setContentText("Capturing app and game audio • Stereo 48 kHz").setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build()
   if(Build.VERSION.SDK_INT>=29)startForeground(51,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)else startForeground(51,n)
   val mp=(getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).getMediaProjection(code,data);projection=mp
   mp.registerCallback(object:MediaProjection.Callback(){override fun onStop(){stopCapture()}},Handler(mainLooper))
   val cfg=AudioPlaybackCaptureConfiguration.Builder(mp).addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).build()
   val fmt=AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
   val min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_STEREO,AudioFormat.ENCODING_PCM_16BIT);if(min<=0)error("48 kHz stereo capture unsupported")
   val rec=AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(maxOf(min*2,PACKET*8)).setAudioPlaybackCaptureConfig(cfg).build()
   if(rec.state!=AudioRecord.STATE_INITIALIZED){rec.release();error("AudioRecord initialization failed")}
   val sock=DatagramSocket().apply{sendBufferSize=262144};audio=rec;udp=sock;running=true;rec.startRecording()
   thread(name="ShefoPlaybackSender"){try{val addr=InetAddress.getByName(host);val buf=ByteArray(PACKET);while(running){val count=rec.read(buf,0,buf.size,AudioRecord.READ_BLOCKING);if(count>0){val aligned=count-count%4;if(aligned>0)sock.send(DatagramPacket(buf,aligned,addr,PORT))}else if(count<0)error("Playback read error $count")}}catch(e:Exception){Log.e(TAG,"Playback stream failed",e)}finally{stopCapture()}}
   Log.i(TAG,"Playback capture active: $host:$PORT")
  }catch(e:Exception){Log.e(TAG,"Capture startup failed",e);stopCapture()}
 }
 @Synchronized private fun stopCapture(){running=false;try{audio?.stop()}catch(_:Exception){};audio?.release();audio=null;udp?.close();udp=null;val mp=projection;projection=null;try{mp?.stop()}catch(_:Exception){};stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()}
 override fun onDestroy(){stopCapture();super.onDestroy()}
}