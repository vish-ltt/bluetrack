package dev.bluetrack.sync
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Looper
import android.util.Base64
import android.util.Log
import dev.bluetrack.gps.Origin
import dev.bluetrack.map.*
import kotlinx.coroutines.*
import java.io.*
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

class PeerSync(private val context:Context, private val origin:()->Origin?, private val emit:(Packet)->Unit, private val sender:String, private val originId:()->String, private val ownFix:()->Dot?) {
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)

 private val uuid=UUID.fromString("b9c67f21-f9ab-4acd-a302-22e66ec56b01")
 private val wifi=context.getSystemService(WifiP2pManager::class.java)
 private val channel=wifi?.initialize(context,Looper.getMainLooper(),null)
 private val bluetooth=context.getSystemService(BluetoothManager::class.java)?.adapter
 private val resources=CopyOnWriteArrayList<Closeable>()
 private val btActive=AtomicBoolean(false)
 @Volatile private var registered=false
 private var registering=false
 private var request:WifiP2pDnsSdServiceRequest?=null
 private var local:WifiP2pDnsSdServiceInfo?=null
 @Volatile private var lastWifi=0L
 private var sequence=0L
 @Suppress("MissingPermission")
 fun start() {
  scope.launch(Dispatchers.Main) {
   try {
    if(wifi!=null && channel!=null) {
     wifi.setDnsSdResponseListeners(channel,
      WifiP2pManager.DnsSdServiceResponseListener { _,_,_ -> },
      WifiP2pManager.DnsSdTxtRecordListener { _,txt,_ ->
       try {
        val count=txt["n"]?.toIntOrNull() ?: 0
        if(count in 1..8) {
         val b64=(0 until count).joinToString("") { txt["c$it"] ?: "" }
         val p=Codec.decode(Base64.decode(b64,Base64.NO_WRAP))
         if(p!=null && p.sender!=sender) { lastWifi=System.currentTimeMillis(); merge(p) }
        }
       } catch (_:Exception) {}
      })
     request=WifiP2pDnsSdServiceRequest.newInstance("_bluetrack._tcp")

    }
   } catch(e:Exception) { Log.w("BlueTrack","Wi-Fi discovery unavailable",e) }
   while(isActive) {
    try { publishWifi() } catch(e:Exception) { Log.w("BlueTrack","Wi-Fi publish",e) }
    delay(5000)
   }
  }
  scope.launch {
   while(isActive) {
    try { if(System.currentTimeMillis()-lastWifi>30000) bluetoothAttempt() }
    catch(e:CancellationException) { throw e }
    catch(e:Exception) { Log.w("BlueTrack","Bluetooth sync",e) }
    delay(15000)
   }
  }
 }
 @Suppress("MissingPermission")
 private fun publishWifi() {
  val w=wifi ?: return; val ch=channel ?: return
  if(!registered && !registering) {
   val req=request
   if(req!=null) {
    registering=true
    w.addServiceRequest(ch,req,object:WifiP2pManager.ActionListener {
     override fun onSuccess() { registered=true; registering=false; w.discoverServices(ch,null) }
     override fun onFailure(reason:Int) { registering=false; Log.w("BlueTrack","Service request failed $reason") }
    })
   }
  }
  val bytes=packet() ?: return
  val b64=Base64.encodeToString(bytes,Base64.NO_WRAP)
  val chunks=b64.chunked(180)
  if(chunks.size>8) return
  val txt=mutableMapOf("n" to chunks.size.toString())
  chunks.forEachIndexed { i,s -> txt["c$i"]=s }
  val next=WifiP2pDnsSdServiceInfo.newInstance("BlueTrack","_bluetrack._tcp",txt)
  fun add() {
   w.addLocalService(ch,next,object:WifiP2pManager.ActionListener {
    override fun onSuccess() { local=next; if(registered) w.discoverServices(ch,null) }
    override fun onFailure(reason:Int) { Log.w("BlueTrack","Service publish failed $reason") }
   })
  }
  val previous=local
  if(previous==null) add() else w.removeLocalService(ch,previous,object:WifiP2pManager.ActionListener {
   override fun onSuccess() { local=null; add() }
   override fun onFailure(reason:Int) { w.discoverServices(ch,null) }
  })
 }
 @Suppress("MissingPermission")
 private suspend fun bluetoothAttempt() {
  val a=bluetooth ?: return
  if(!a.isEnabled || !btActive.compareAndSet(false,true)) return
  try {
   coroutineScope {
    val server=try { a.listenUsingRfcommWithServiceRecord("BlueTrack",uuid) } catch (_:Exception) { null }
    if(server!=null) {
     resources.add(server)
     val listener=launch {
      try { server.accept(10000).use { exchange(it.inputStream,it.outputStream) } }
      catch (_:Exception) {} finally { resources.remove(server); try { server.close() } catch (_:Exception) {} }
     }
     for(device in a.bondedDevices) {
      try {
       val socket=device.createRfcommSocketToServiceRecord(uuid)
       resources.add(socket)
       try { socket.connect(); exchange(socket.inputStream,socket.outputStream) }
       finally { resources.remove(socket); socket.close() }
       break
      } catch (_:Exception) {}
     }
     listener.join()
    }
   }
  } finally { btActive.set(false) }
 }
 private fun exchange(input:InputStream, output:OutputStream) {
  val i=DataInputStream(input); val o=DataOutputStream(output)
  repeat(30) {
   val frame=packet() ?: return
   o.writeInt(frame.size); o.write(frame); o.flush()
   val size=i.readInt(); require(size in 1..65536)
   val bytes=ByteArray(size); i.readFully(bytes)
   val p=Codec.decode(bytes) ?: throw IOException("Invalid packet")
   if(p.sender!=sender) merge(p)
   Thread.sleep(1000)
  }
 }
 @Synchronized private fun packet():ByteArray? {
  val o=origin() ?: return null
  // Share a fresh reference fix as this peer's position for other phones.
  // It never enters this phone's map store or renderer.
  val own=ownFix()?.takeIf { System.currentTimeMillis()-it.timestamp in 0..10000 }
  val records=(listOfNotNull(own?.copy(id=sender)) + MapStore.state.value.filter { it.id!=sender && it.id!="phone" })
   .take(6).map { Record(it.id,it.x,it.y,it.accuracy,it.timestamp,it.source) }
  return Codec.encode(Packet(sender,++sequence,o.lat,o.lon,records,originId()))
 }
 private fun merge(p:Packet) { emit(p) }
 @Suppress("MissingPermission")
 fun stop() {
  scope.cancel()
  resources.forEach { try { it.close() } catch (_:Exception) {} }
  if(wifi!=null && channel!=null) try {
   request?.let { wifi.removeServiceRequest(channel,it,null) }
   local?.let { wifi.removeLocalService(channel,it,null) }
   if(android.os.Build.VERSION.SDK_INT>=27) channel.close()
  } catch (_:Exception) {}
 }
}

