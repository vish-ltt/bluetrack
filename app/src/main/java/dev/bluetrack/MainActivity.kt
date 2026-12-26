package dev.bluetrack
import android.Manifest
import android.os.Bundle
import android.os.Build
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import dev.bluetrack.service.TrackingService

class MainActivity : ComponentActivity() {
 private val roleRequest=registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
 private fun requestTrafficRole() {
  if(Build.VERSION.SDK_INT<29 ||
   checkSelfPermission(Manifest.permission.SEND_SMS)!=PackageManager.PERMISSION_GRANTED) return
  val roles=getSystemService(RoleManager::class.java) ?: return
  val prefs=getSharedPreferences("traffic_setup",MODE_PRIVATE)
  if(roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
   !roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) && !prefs.getBoolean("asked",false)) {
   prefs.edit().putBoolean("asked",true).apply()
   roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
  }
 }
 private val permissions=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
  startTracking()
  requestTrafficRole()
 }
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
  if(Build.VERSION.SDK_INT>=29) p.addAll(listOf(Manifest.permission.SEND_SMS,Manifest.permission.READ_CONTACTS))
  if(p.any { checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED }) permissions.launch(p.toTypedArray())
  else { startTracking(); requestTrafficRole() }
 }
}
