package dev.bluetrack.gps

import android.content.Context
import android.net.wifi.WifiManager
import android.net.wifi.rtt.*
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import dev.bluetrack.fusion.Estimation
import dev.bluetrack.fusion.Range
import kotlin.math.hypot

/** Optional RTT correction using location-bearing, fixed Wi-Fi responders.
 * Responder locations are unverified and are gated against GPS before use. */
class WifiAid(private val context:Context) {
 private val handler=Handler(Looper.getMainLooper())
 private val wifi=context.applicationContext.getSystemService(WifiManager::class.java)
 private val rtt=if(Build.VERSION.SDK_INT>=28) context.getSystemService(WifiRttManager::class.java) else null
 @Volatile private var active=false
 @Volatile private var fix:Triple<Double,Double,Long>?=null
 private val tick=object:Runnable {
  override fun run() {
   if(!active) return
   if(Build.VERSION.SDK_INT>=29) range()
   handler.postDelayed(this,30000)
  }
 }
 fun start() { active=true; handler.post(tick) }
 fun stop() { active=false; handler.removeCallbacks(tick); fix=null }
 @android.annotation.SuppressLint("MissingPermission")
 @android.annotation.RequiresApi(29)
 private fun range() {
  try {
   val manager=rtt ?: return
   if(!manager.isAvailable || wifi==null || !wifi.isWifiEnabled) return
   // Android may throttle scans. Cached results are also checked by the platform during ranging.
   wifi.startScan()
   val aps=wifi.scanResults.filter { it.is80211mcResponder }.take(8)
   if(aps.size<3) return
   manager.startRanging(RangingRequest.Builder().addAccessPoints(aps).build(),
    context.mainExecutor,object:RangingResultCallback() {
     override fun onRangingFailure(code:Int) {}
     override fun onRangingResults(results:MutableList<RangingResult>) {
      if(!active) return
      val anchors=results.mapNotNull { r ->
       if(r.status!=RangingResult.STATUS_SUCCESS || r.distanceMm<=0) return@mapNotNull null
       val loc=r.unverifiedResponderLocation ?: return@mapNotNull null
       if(!loc.isLciSubelementValid || !loc.isZaxisSubelementValid ||
        loc.expectedToMove!=ResponderLocation.LOCATION_FIXED) return@mapNotNull null
       val lat=loc.latitude; val lon=loc.longitude
       if(lat !in -89.0..89.0 || lon !in -180.0..180.0 ||
        loc.latitudeUncertainty<=0 || loc.longitudeUncertainty<=0 ||
        loc.latitudeUncertainty>0.0001 || loc.longitudeUncertainty>0.0001) return@mapNotNull null
       Triple(lat,lon,r.distanceMm/1000.0)
      }
      if(anchors.size<3) return
      val origin=Origin(anchors[0].first,anchors[0].second)
      val ranges=anchors.map { val (x,y)=origin.local(it.first,it.second); Range(x,y,it.third) }
      val pos=Estimation.locate(ranges) ?: return
      if(ranges.any { kotlin.math.abs(hypot(pos.first-it.x,pos.second-it.y)-it.distance)>5.0 }) return
      val (lat,lon)=origin.geo(pos.first,pos.second)
      if(lat in -89.0..89.0 && lon in -180.0..180.0) fix=Triple(lat,lon,System.currentTimeMillis())
     }
    })
  } catch(e:Exception) { Log.d("BlueTrack","Wi-Fi RTT unavailable: ${e.javaClass.simpleName}") }
 }
 fun correct(lat:Double,lon:Double,accuracy:Double,now:Long):Pair<Double,Double> {
  val f=fix ?: return lat to lon
  if(now-f.third !in 0..15000 || accuracy<=0) return lat to lon
  val origin=Origin(lat,lon)
  val (x,y)=origin.local(f.first,f.second)
  if(hypot(x,y)>maxOf(10.0,accuracy*2) || hypot(x,y)>30) return lat to lon
  // Conservative weight: LCI is unverified and RTT has multipath errors.
  val weight=(accuracy*accuracy/(accuracy*accuracy+100.0)).coerceAtMost(0.35)
  return origin.geo(x*weight,y*weight)
 }
}
