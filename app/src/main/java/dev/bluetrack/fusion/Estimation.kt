package dev.bluetrack.fusion
import kotlin.math.*
data class Range(val x:Double,val y:Double,val distance:Double)
object Estimation {
 fun distance(rssi:Int, tx:Int=-59, exponent:Double=2.2):Double = 10.0.pow((tx-rssi)/(10*exponent))
 // Least squares intersection. Requires three non-collinear receiver positions and a stationary transmitter.
 fun locate(r:List<Range>):Pair<Double,Double>? {
  if(r.size<3) return null
  val a=r.first()
  var xx=0.0; var xy=0.0; var yy=0.0; var xb=0.0; var yb=0.0
  for (p in r.drop(1)) {
   val x=2*(p.x-a.x); val y=2*(p.y-a.y)
   val b=a.distance*a.distance-p.distance*p.distance+p.x*p.x+p.y*p.y-a.x*a.x-a.y*a.y
   xx+=x*x; xy+=x*y; yy+=y*y; xb+=x*b; yb+=y*b
  }
  val det=xx*yy-xy*xy
  if(abs(det)<1e-6) return null
  return (xb*yy-yb*xy)/det to (yb*xx-xb*xy)/det
 }
 fun fuse(a:Pair<Double,Double>, aa:Double,b:Pair<Double,Double>,ba:Double):Pair<Double,Double> {
  require(aa>0 && ba>0)
  val w=1/(aa*aa); val v=1/(ba*ba)
  return (a.first*w+b.first*v)/(w+v) to (a.second*w+b.second*v)/(w+v)
 }
 fun obstacle(observed:Double, geometric:Double, uncertainty:Double):Boolean =
  observed.isFinite() && geometric.isFinite() && uncertainty>0 && observed-geometric>3*uncertainty
}