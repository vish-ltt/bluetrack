package dev.bluetrack
import android.Manifest
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import dev.bluetrack.service.TrackingService

class MainActivity : ComponentActivity() {
 private val permissions=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { startTracking() }
 private fun startTracking() {
  if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)
   startForegroundService(Intent(this,TrackingService::class.java))
 }
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  setContent { dev.bluetrack.render.BlueTrackScreen() }
  val p=mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION)
  if(android.os.Build.VERSION.SDK_INT>=31) p.addAll(listOf(Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE))
  if(android.os.Build.VERSION.SDK_INT>=33) p.addAll(listOf(Manifest.permission.NEARBY_WIFI_DEVICES,Manifest.permission.POST_NOTIFICATIONS))
  if(p.any { checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED }) permissions.launch(p.toTypedArray()) else startTracking()
 }
}