package dev.bluetrack.analysis
import dev.bluetrack.map.Dot
import kotlin.math.*
data class Motion(val speed:Double,val heading:Double)
enum class TrafficStatus { GO, SLOW, AWAKE }
object Analysis {
 // Local density heuristic: count other fresh tracks within 15 meters.
 fun traffic(all:List<Dot>,now:Long):TrafficStatus? {
  val fresh=all.filter { now-it.timestamp in 0..10000 }
  if(fresh.isEmpty()) return null
  val neighbors=fresh.maxOf { density(it,fresh,15.0) }
  return when {
   neighbors>=4 -> TrafficStatus.AWAKE
   neighbors>=2 -> TrafficStatus.SLOW
   else -> TrafficStatus.GO
  }
 }
 fun motion(a:Dot,b:Dot):Motion? {
  val dt=(b.timestamp-a.timestamp)/1000.0
  if(dt<=0) return null
  return Motion(hypot(b.x-a.x,b.y-a.y)/dt,(Math.toDegrees(atan2(b.x-a.x,b.y-a.y))+360)%360)
 }
 fun density(p:Dot,all:List<Dot>,radius:Double=10.0):Int =
  all.count { it.id!=p.id && hypot(it.x-p.x,it.y-p.y)<=radius }
 fun alpha(age:Long):Float = (1-age.coerceAtLeast(0)/30000.0).coerceIn(0.0,1.0).toFloat()
}
