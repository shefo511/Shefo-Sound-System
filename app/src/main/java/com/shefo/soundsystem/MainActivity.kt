package com.shefo.soundsystem
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
class MainActivity:Activity(){
 companion object{private const val PERMISSION=410;private const val CAPTURE=411;private const val DEFAULT_SERVER="192.168.100.5"}
 private lateinit var server:EditText;private lateinit var status:TextView;private lateinit var start:Button;private lateinit var stop:Button
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
 private fun params()=LinearLayout.LayoutParams(-1,-2)
 private fun glass(c:Int)=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(c,Color.rgb(17,35,43))).apply{cornerRadius=dp(23).toFloat();setStroke(dp(1),Color.argb(65,255,255,255))}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);window.statusBarColor=Color.rgb(7,15,22);window.navigationBarColor=Color.rgb(7,15,22);buildUi()}
 private fun buildUi(){
  val root=LinearLayout(this).apply{orientation=1;gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(24),dp(34),dp(24),dp(24));background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(7,15,22),Color.rgb(12,35,43),Color.rgb(8,19,28)))}
  fun label(t:String,s:Float,c:Int)=TextView(this).apply{text=t;textSize=s;setTextColor(c);gravity=Gravity.CENTER}
  root.addView(label("S H E F O",13f,Color.rgb(91,239,202)),params())
  root.addView(label("Sound System",31f,Color.WHITE).apply{setPadding(0,dp(8),0,dp(4));typeface=android.graphics.Typeface.DEFAULT_BOLD},params())
  root.addView(label("WIRELESS  •  INTERNAL AUDIO",11f,Color.rgb(151,178,185)).apply{setPadding(0,0,0,dp(28))},params())
  val card=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(17),dp(18),dp(17));background=glass(Color.argb(100,40,104,111))}
  card.addView(label("AUDIO SOURCE",10f,Color.rgb(107,224,199)).apply{gravity=Gravity.LEFT},params())
  card.addView(label("Apps & Games",19f,Color.WHITE).apply{gravity=Gravity.LEFT;setPadding(0,dp(5),0,dp(3))},params())
  card.addView(label("48 kHz  •  Stereo  •  PCM 16-bit",12f,Color.rgb(170,194,199)).apply{gravity=Gravity.LEFT},params())
  root.addView(card,params().apply{bottomMargin=dp(18)})
  val sc=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(15),dp(18),dp(15));background=glass(Color.argb(75,255,255,255))}
  sc.addView(label("DEBIAN SERVER",10f,Color.rgb(107,224,199)).apply{gravity=Gravity.LEFT},params())
  server=EditText(this).apply{setSingleLine(true);setText(DEFAULT_SERVER);hint="Server IP address";textSize=16f;setTextColor(Color.WHITE);setHintTextColor(Color.GRAY);setPadding(0,dp(8),0,dp(5));background=null;inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI}
  sc.addView(server,params());root.addView(sc,params().apply{bottomMargin=dp(22)})
  start=Button(this).apply{text="START STREAMING";isAllCaps=false;textSize=15f;setTextColor(Color.rgb(4,25,25));background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,intArrayOf(Color.rgb(105,245,207),Color.rgb(53,201,183))).apply{cornerRadius=dp(18).toFloat()};setOnClickListener{requestStart()}}
  root.addView(start,params().apply{height=dp(56);bottomMargin=dp(10)})
  stop=Button(this).apply{text="STOP";isAllCaps=false;isEnabled=false;setTextColor(Color.WHITE);background=glass(Color.argb(55,255,255,255));setOnClickListener{stopStream()}}
  root.addView(stop,params().apply{height=dp(50)})
  status=label("●  Ready to connect",13f,Color.rgb(159,190,194)).apply{setPadding(0,dp(24),0,dp(10))};root.addView(status,params())
  root.addView(label("Android playback permission is required. No microphone input is used.",11f,Color.rgb(115,143,151)).apply{setPadding(dp(12),dp(8),dp(12),0)},params())
  setContentView(root)
 }
 private fun requestStart(){if(android.os.Build.VERSION.SDK_INT<29){status.text="Android 10 or newer required";return};if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),PERMISSION);return};askCapture()}
 private fun askCapture(){if(server.text.toString().trim().isEmpty()){Toast.makeText(this,"Enter server IP",Toast.LENGTH_SHORT).show();return};val m=getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager;startActivityForResult(m.createScreenCaptureIntent(),CAPTURE)}
 @Deprecated("Legacy result API") override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==CAPTURE){if(resultCode==RESULT_OK&&data!=null){val i=Intent(this,AudioCaptureService::class.java).apply{action=AudioCaptureService.START;putExtra(AudioCaptureService.RESULT_CODE,resultCode);putExtra(AudioCaptureService.PROJECTION_DATA,data);putExtra(AudioCaptureService.HOST,server.text.toString().trim())};try{startForegroundService(i);start.isEnabled=false;stop.isEnabled=true;status.text="●  Starting playback capture…"}catch(e:Exception){status.text="●  Could not start service";start.isEnabled=true}}else status.text="●  Capture permission cancelled"}}
 override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==PERMISSION){if(grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED)askCapture()else status.text="●  Playback capture permission denied"}}
 private fun stopStream(){startService(Intent(this,AudioCaptureService::class.java).setAction(AudioCaptureService.STOP));start.isEnabled=true;stop.isEnabled=false;status.text="●  Stream stopped"}
}