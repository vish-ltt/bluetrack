package dev.bluetrack.analysis
import dev.bluetrack.map.Dot
import kotlin.math.*
data class Motion(val speed:Double,val heading:Double)
object Analysis {
 fun motion(a:Dot,b:Dot):Motion? {
  val dt=(b.timestamp-a.timestamp)/1000.0
  if(dt<=0) return null
  return Motion(hypot(b.x-a.x,b.y-a.y)/dt,(Math.toDegrees(atan2(b.x-a.x,b.y-a.y))+360)%360)
 }
 fun density(p:Dot,all:List<Dot>,radius:Double=10.0):Int =
  all.count { it.id!=p.id && hypot(it.x-p.x,it.y-p.y)<=radius }
 fun alpha(age:Long):Float = (1-age.coerceAtLeast(0)/30000.0).coerceIn(0.0,1.0).toFloat()
}