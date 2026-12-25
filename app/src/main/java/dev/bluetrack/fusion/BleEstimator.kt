package dev.bluetrack.fusion
import dev.bluetrack.map.*
import kotlin.math.*
class BleEstimator {
 private data class Sample(val range:Range,val time:Long)
 private val ranges=linkedMapOf<String,MutableList<Sample>>()
 private val smoothed=mutableMapOf<String,Double>()
 fun observe(m:Measurement.Ble,phone:Dot?):Dot? {
  if(phone==null || abs(m.time-phone.timestamp)>5000) return null
  if(ranges.size>=256 && m.id !in ranges) {
   val first=ranges.keys.first(); ranges.remove(first); smoothed.remove(first)
  }
  val rssi=smoothed[m.id]?.let { .7*it+.3*m.rssi } ?: m.rssi.toDouble()
  smoothed[m.id]=rssi
  val d=Estimation.distance(rssi.toInt(),m.tx)
  val list=ranges.getOrPut(m.id) { mutableListOf() }
  list.removeAll { m.time-it.time>30000 }
  if(list.none { hypot(it.range.x-phone.x,it.range.y-phone.y)<2 }) list.add(Sample(Range(phone.x,phone.y,d),m.time))
  if(list.size>16) list.removeAt(0)
  val pos=Estimation.locate(list.map { it.range }) ?: return null
  if(list.any { abs(hypot(pos.first-it.range.x,pos.second-it.range.y)-it.range.distance)>maxOf(5.0,it.range.distance*.8) }) return null
  return Dot("ble:${m.id}",pos.first,pos.second,m.time,"BLE",maxOf(5.0,d))
 }
 fun clear() { ranges.clear(); smoothed.clear() }
}