package dev.bluetrack.gps

import android.content.Context
import android.hardware.*
import android.hardware.geomagneticfield.GeomagneticField
import kotlin.math.*

/** Short-horizon prediction between GPS fixes. Rotation vector fuses gyro,
 * accelerometer and magnetic heading on devices that support it. */
class MotionAid(context: Context) : SensorEventListener {
 private val sensors=context.getSystemService(SensorManager::class.java)
 private var rotation:FloatArray?=null
 private var acceleration=0.0 to 0.0
 private var sensorTime=0L
 private var declination=0.0
 private var previous:Pair<Double,Double>?=null
 private var previousTime=0L
 private var previousAccuracy=0.0
 private var velocity=0.0 to 0.0
 fun start() {
  listOf(Sensor.TYPE_ROTATION_VECTOR,Sensor.TYPE_LINEAR_ACCELERATION).forEach { type ->
   sensors?.getDefaultSensor(type)?.let { sensors?.registerListener(this,it,SensorManager.SENSOR_DELAY_GAME) }
  }
 }
 fun stop() { sensors?.unregisterListener(this); reset() }
 @Synchronized fun reset() { previous=null; previousTime=0; velocity=0.0 to 0.0 }
 override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
 @Synchronized override fun onSensorChanged(event:SensorEvent) {
  when(event.sensor.type) {
   Sensor.TYPE_ROTATION_VECTOR -> {
    val r=FloatArray(9)
    SensorManager.getRotationMatrixFromVector(r,event.values)
    rotation=r
   }
   Sensor.TYPE_LINEAR_ACCELERATION -> {
    val r=rotation ?: return
    val v=event.values
    val east=(r[0]*v[0]+r[1]*v[1]+r[2]*v[2]).toDouble()
    val north=(r[3]*v[0]+r[4]*v[1]+r[5]*v[2]).toDouble()
    val angle=Math.toRadians(declination)
    acceleration=(east*cos(angle)+north*sin(angle)) to (north*cos(angle)-east*sin(angle))
    sensorTime=event.timestamp
   }
  }
 }
 @Synchronized fun estimate(raw:Pair<Double,Double>,time:Long,accuracy:Double,
  speed:Double?,bearing:Double?,lat:Double,lon:Double):Pair<Double,Double> {
  declination=GeomagneticField(lat.toFloat(),lon.toFloat(),0f,time).declination.toDouble()
  val old=previous
  val dt=(time-previousTime)/1000.0
  var result=raw
  if(old!=null && dt in 0.05..2.0 && speed!=null && bearing!=null && speed in 0.0..60.0) {
   val fresh=android.os.SystemClock.elapsedRealtimeNanos()-sensorTime in 0..500000000L
   val a=if(fresh) acceleration else 0.0 to 0.0
   val ax=a.first.coerceIn(-3.0,3.0); val ay=a.second.coerceIn(-3.0,3.0)
   val predicted=(old.first+velocity.first*dt+0.5*ax*dt*dt) to
    (old.second+velocity.second*dt+0.5*ay*dt*dt)
   val error=hypot(predicted.first-raw.first,predicted.second-raw.second)
   if(error<maxOf(10.0,accuracy*3)) {
    val variance=previousAccuracy*previousAccuracy+4.0*dt*dt
    val weight=(accuracy*accuracy/(variance+accuracy*accuracy)).coerceIn(0.0,0.65)
    result=(raw.first*(1-weight)+predicted.first*weight) to (raw.second*(1-weight)+predicted.second*weight)
   }
  }
  val angle=Math.toRadians(bearing ?: 0.0)
  val v=if(speed!=null && bearing!=null && speed in 0.0..60.0) speed else 0.0
  velocity=(v*sin(angle)) to (v*cos(angle))
  previous=result; previousTime=time; previousAccuracy=accuracy
  return result
 }
}
