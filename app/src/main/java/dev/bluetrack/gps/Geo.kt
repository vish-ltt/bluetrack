package dev.bluetrack.gps
import kotlin.math.*
data class Origin(val lat:Double,val lon:Double) {
 fun local(lat:Double,lon:Double):Pair<Double,Double> {
  val delta = ((lon-this.lon+540)%360)-180
  return 6371000.0*Math.toRadians(delta)*cos(Math.toRadians(this.lat)) to 6371000.0*Math.toRadians(lat-this.lat)
 }
 fun geo(x:Double,y:Double):Pair<Double,Double> =
  (lat+Math.toDegrees(y/6371000.0)) to (((lon+Math.toDegrees(x/(6371000.0*cos(Math.toRadians(lat)).coerceAtLeast(1e-6)))+540)%360)-180)
}