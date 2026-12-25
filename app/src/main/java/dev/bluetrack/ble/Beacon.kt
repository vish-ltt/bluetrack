package dev.bluetrack.ble
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.Context
import android.os.ParcelUuid
import android.util.Log
import java.nio.ByteBuffer
import java.util.UUID
object Beacon {
 val service=ParcelUuid(UUID.fromString("b9c67f21-f9ab-4acd-a302-22e66ec56b01"))
 fun id(bytes:ByteArray?):String? =
  if(bytes?.size==8) ByteBuffer.wrap(bytes).long.toULong().toString(16).padStart(16,'0') else null
 fun bytes(id:String):ByteArray = ByteBuffer.allocate(8).putLong(id.toULong(16).toLong()).array()
}
class BeaconAdvertiser(context:Context,private val id:String) {
 private val advertiser=try { context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeAdvertiser } catch (_:SecurityException) { null }
 private val callback=object:AdvertiseCallback() {
  override fun onStartFailure(errorCode:Int) { Log.w("BlueTrack","BLE advertising unavailable: $errorCode") }
 }
 fun start() {
  try {
   val settings=AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
    .setConnectable(false).setTimeout(0).build()
   val data=AdvertiseData.Builder().addServiceData(Beacon.service,Beacon.bytes(id)).build()
   advertiser?.startAdvertising(settings,data,callback)
  } catch(e:Exception) { Log.w("BlueTrack","BLE advertising unavailable",e) }
 }
 fun stop() { try { advertiser?.stopAdvertising(callback) } catch (_:Exception) {} }
}