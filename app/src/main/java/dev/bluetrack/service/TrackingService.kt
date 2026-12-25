package dev.bluetrack.service
import android.app.*
import android.content.Intent
import android.os.IBinder
import android.location.*
import android.util.Log
import dev.bluetrack.map.*
import dev.bluetrack.gps.Origin
import dev.bluetrack.gps.MotionAid
import dev.bluetrack.gps.WifiAid
import dev.bluetrack.ble.Scanner
import dev.bluetrack.ble.BeaconAdvertiser
import dev.bluetrack.fusion.Estimation
import java.util.UUID
import kotlin.math.hypot
import dev.bluetrack.fusion.BleEstimator
import dev.bluetrack.sync.PeerSync
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import android.os.Looper
class TrackingService : Service(), LocationListener {
 @Volatile private var origin:Origin?=null
 @Volatile private var phone:Dot?=null
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default.limitedParallelism(1))
 private lateinit var motion:MotionAid
 private lateinit var wifiAid:WifiAid
 private val bus=MeasurementBus()
 private val estimator=BleEstimator()
 private var scanner:Scanner?=null
 private val sender=UUID.randomUUID().toString().replace("-","").take(16)
 @Volatile private var originOwner=sender
 private var beacon:BeaconAdvertiser?=null
 private val anomalies=mutableMapOf<String,Int>()
 private var peers:PeerSync?=null
 private val manager get()=getSystemService(LocationManager::class.java)
 override fun onBind(intent:Intent?):IBinder? = null
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
  val nm=getSystemService(NotificationManager::class.java)
  nm.createNotificationChannel(NotificationChannel("tracking","BlueTrack tracking",NotificationManager.IMPORTANCE_LOW))
  startForeground(1,Notification.Builder(this,"tracking").setSmallIcon(android.R.drawable.ic_menu_mylocation)
   .setContentTitle("BlueTrack").setContentText("Live tracking active").build())
  if(scanner!=null) return START_NOT_STICKY
  motion=MotionAid(this).also { it.start() }
  wifiAid=WifiAid(this).also { it.start() }
  scope.launch(start=CoroutineStart.UNDISPATCHED) {
   var last=0L
   bus.events.collect { e ->
    if(last>0) bus.recordGap(e.sequence-last-1)
    last=e.sequence
    val m=e.measurement
    val dot=when(m) {
     is Measurement.Fix -> {
      if(m.accuracy<=0 || m.lat !in -90.0..90.0 || m.lon !in -180.0..180.0 ||
       System.currentTimeMillis()-m.time>10000) null else {
       val o=origin ?: Origin(m.lat,m.lon).also { origin=it }
       val corrected=wifiAid.correct(m.lat,m.lon,m.accuracy,m.time)
       val raw=o.local(corrected.first,corrected.second)
       val (x,y)=motion.estimate(raw,m.time,m.accuracy,m.speed,m.bearing,m.lat,m.lon)
       Dot("phone",x,y,m.time,"GPS",m.accuracy).also { phone=it }
      }
     }
     is Measurement.Ble -> {
      if(m.peerId==sender) return@collect
      val rangeId=m.peerId ?: "ble:${m.id}"
      MapStore.observeRange(rangeId,Estimation.distance(m.rssi,m.tx),m.time)
      val own=phone
      val peer=MapStore.state.value.find { it.id==m.peerId && it.source=="PEER" && kotlin.math.abs(m.time-it.timestamp)<10000 }
      if(own!=null && peer!=null && kotlin.math.abs(m.time-own.timestamp)<5000) {
       val geometric=hypot(own.x-peer.x,own.y-peer.y)
       val range=Estimation.distance(m.rssi,m.tx)
       if(Estimation.obstacle(range,geometric,maxOf(3.0,own.accuracy+peer.accuracy))) {
        val n=(anomalies[peer.id] ?: 0)+1
        anomalies[peer.id]=n
        if(n>=3) {
         // Mark the measured receiver location where distortion was observed.
         MapStore.markDistortion(Dot("distortion:${peer.id}",own.x,own.y,m.time,"BLE_GPS_DISTORTION",own.accuracy))
         Log.d("BlueTrack","range disagreement for peer ${peer.id} at ${m.time}")
        }
       } else anomalies.remove(peer.id)
      }
      val ble=estimator.observe(m,own)
      if(ble!=null && peer!=null) {
       val (x,y)=Estimation.fuse(ble.x to ble.y,ble.accuracy,peer.x to peer.y,peer.accuracy)
       ble.copy(id=peer.id,x=x,y=y,source="FUSED")
      } else ble
     }
     is Measurement.Peer -> { acceptPeer(m.packet); null }
    }
    if(dot!=null) { Log.d("BlueTrack","measurement $dot"); MapStore.put(dot) }
   }
  }
  try { manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,100L,0f,this,Looper.getMainLooper()) }
  catch(e:Exception) { Log.w("BlueTrack","GPS unavailable",e) }
  scanner=Scanner(this,bus::emit).also { it.start() }
  beacon=BeaconAdvertiser(this,sender).also { it.start() }
  peers=PeerSync(this,{ origin },{ bus.emit(Measurement.Peer(it,System.currentTimeMillis())) },sender,{ originOwner },{ phone }).also { it.start() }
  scope.launch(Dispatchers.Main) {
   while(isActive) { scanner?.start(); delay(5000) }
  }
  scope.launch { while(isActive) { MapStore.expire(System.currentTimeMillis()); delay(1000) } }
  return START_NOT_STICKY
 }
 private fun acceptPeer(p:dev.bluetrack.sync.Packet) {
  if(p.sender==sender || !p.originId.matches(Regex("[0-9a-f]{16}"))) return
  val remote=Origin(p.lat,p.lon)
  val previous=origin
  if(previous==null) { origin=remote; originOwner=p.originId }
  else if(p.originId<originOwner) {
   fun convert(d:Dot):Dot {
    val (lat,lon)=previous.geo(d.x,d.y)
    val (x,y)=remote.local(lat,lon)
    return d.copy(x=x,y=y)
   }
   MapStore.rebase(::convert)
   phone=phone?.let(::convert)
   estimator.clear()
   motion.reset()
   origin=remote
   originOwner=p.originId
  }
  val target=origin ?: return
  val now=System.currentTimeMillis()
  for(r in p.records) {
   if(r.id==sender || r.time !in (now-30000)..(now+5000)) continue
   val (lat,lon)=remote.geo(r.x,r.y)
   val (x,y)=target.local(lat,lon)
   val dot=Dot(r.id,x,y,r.time,"PEER",r.accuracy)
   Log.d("BlueTrack","measurement $dot")
   MapStore.put(dot)
  }
 }
 override fun onLocationChanged(l:Location) {
  if(l.hasAccuracy()) bus.emit(Measurement.Fix(l.latitude,l.longitude,l.accuracy.toDouble(),l.time,
   if(l.hasSpeed()) l.speed.toDouble() else null,if(l.hasBearing()) l.bearing.toDouble() else null))
 }
 @Deprecated("Legacy location callback") override fun onStatusChanged(provider:String?,status:Int,extras:android.os.Bundle?) {}
 override fun onProviderEnabled(provider:String) {}
 override fun onProviderDisabled(provider:String) {}
 override fun onDestroy() {
  if(::motion.isInitialized) motion.stop()
  if(::wifiAid.isInitialized) wifiAid.stop()
  scanner?.stop(); beacon?.stop(); peers?.stop()
  try { manager.removeUpdates(this) } catch (_:Exception) {}
  scope.cancel(); estimator.clear(); phone=null; origin=null; MapStore.clear()
  super.onDestroy()
 }
}


