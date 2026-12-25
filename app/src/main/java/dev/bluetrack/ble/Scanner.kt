package dev.bluetrack.ble
import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.Context
import android.util.Log
import dev.bluetrack.map.Measurement
class Scanner(context:Context, private val emit:(Measurement)->Unit) {
 private val adapter=context.getSystemService(BluetoothManager::class.java)?.adapter
 private val callback=object:ScanCallback() {
  override fun onScanResult(type:Int,result:ScanResult) {
   try {
    val id=result.device.address
    val tx=result.scanRecord?.txPowerLevel?.takeIf { it in -100..-20 } ?: -59
    val peer=Beacon.id(result.scanRecord?.getServiceData(Beacon.service))
    emit(Measurement.Ble(id,result.rssi,tx,System.currentTimeMillis(),peer))
   } catch (_:SecurityException) {}
  }
 }
 fun start() { try { adapter?.bluetoothLeScanner?.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).setReportDelay(0).build(), callback) } catch(e:Exception) { Log.w("BlueTrack","BLE unavailable",e) } }
 fun stop() { try { adapter?.bluetoothLeScanner?.stopScan(callback) } catch (_:Exception) {} }
}
