package dev.bluetrack.service

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import android.util.Log
import dev.bluetrack.analysis.Analysis
import dev.bluetrack.analysis.TrafficStatus
import dev.bluetrack.map.MapStore

/** Allows incoming calls normally and sends one SMS during a fresh traffic alert. */
class TrafficCallService : CallScreeningService() {
 companion object {
  private val sentAt=mutableMapOf<String,Long>()
 }

 override fun onScreenCall(details:Call.Details) {
  if(Build.VERSION.SDK_INT<29 || details.callDirection!=Call.Details.DIRECTION_INCOMING) return
  // Never block or delay the incoming call.
  respondToCall(details,CallResponse.Builder().build())
  if(checkSelfPermission(Manifest.permission.SEND_SMS)!=PackageManager.PERMISSION_GRANTED) return
  val now=System.currentTimeMillis()
  val status=Analysis.traffic(MapStore.state.value,now)
  if(status!=TrafficStatus.SLOW && status!=TrafficStatus.AWAKE) return
  val handle=details.handle ?: return
  if(handle.scheme!="tel") return
  val number=handle.schemeSpecificPart ?: return
  if(!number.matches(Regex("\\+?[0-9]{7,15}"))) return
  try {
   if(getSystemService(TelephonyManager::class.java)?.isEmergencyNumber(number)!=false) return
   synchronized(sentAt) {
    if(now-(sentAt[number] ?: 0)<60000) return
    @Suppress("DEPRECATION")
    val sms=if(Build.VERSION.SDK_INT>=31) getSystemService(SmsManager::class.java)
     else SmsManager.getDefault()
    sms?.sendTextMessage(number,null,"I am in traffic",null,null) ?: return
    sentAt[number]=now
    sentAt.entries.removeAll { now-it.value>3600000 }
   }
  } catch(e:Exception) {
   Log.w("BlueTrack","Traffic SMS could not be sent",e)
  }
 }
}
