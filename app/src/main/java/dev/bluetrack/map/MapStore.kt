package dev.bluetrack.map
import dev.bluetrack.analysis.Analysis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot
data class Dot(val id:String,val x:Double,val y:Double,val timestamp:Long,val source:String,val accuracy:Double)
data class Trail(val dot:Dot,val congestion:Float)
data class Proximity(val id:String,val distance:Double,val time:Long)
data class Scene(val dots:List<Dot> = emptyList(),val trails:List<Trail> = emptyList(),val distortion:List<Dot> = emptyList(),val anchors:Set<String> = emptySet(),val proximity:List<Proximity> = emptyList())
object MapStore {
 private val mutable=MutableStateFlow<List<Dot>>(emptyList())
 val state=mutable.asStateFlow()
 private val scene=MutableStateFlow(Scene())
 val frames=scene.asStateFlow()
 private val history=linkedMapOf<String,MutableList<Trail>>()
 private val distortion=mutableListOf<Dot>()
 private val nearby=linkedMapOf<String,Proximity>()
 @Synchronized fun observeRange(id:String,distance:Double,time:Long) {
  if(!distance.isFinite() || distance !in 0.1..100.0) return
  if(time-(nearby[id]?.time ?: 0)<500) return
  nearby[id]=Proximity(id,distance,time)
  while(nearby.size>64) nearby.remove(nearby.keys.first())
  publish()
 }
 private data class Stationary(val first:Dot,var count:Int)
 private val stationary=mutableMapOf<String,Stationary>()
 @Synchronized fun put(dot:Dot) {
  if(!dot.x.isFinite() || !dot.y.isFinite() || !dot.accuracy.isFinite() || dot.timestamp<=0 || dot.accuracy<=0) return
  val old=mutable.value.find { it.id==dot.id }
  if(old!=null && old.timestamp>=dot.timestamp) return
  mutable.value=(mutable.value.filterNot { it.id==dot.id }+dot).takeLast(256)
  if(dot.id!="phone" && dot.accuracy<=5 && dot.source in setOf("PEER","FUSED")) {
   val s=stationary[dot.id]
   if(s==null || hypot(s.first.x-dot.x,s.first.y-dot.y)>2) stationary[dot.id]=Stationary(dot,1)
   else s.count++
  } else stationary.remove(dot.id)
  val h=history.getOrPut(dot.id) { mutableListOf() }
  if(old==null || hypot(dot.x-old.x,dot.y-old.y)>=1) {
   val speed=old?.let { Analysis.motion(it,dot)?.speed } ?: 0.0
   val density=Analysis.density(dot,mutable.value)
   val tint=(density/5.0 * (1.0-(speed/8.0).coerceIn(0.0,1.0))).coerceIn(0.0,1.0).toFloat()
   h.add(Trail(dot,tint))
   while(h.size>32) h.removeAt(0)
  }
  publish()
 }
 @Synchronized fun markDistortion(dot:Dot) {
  if(distortion.none { hypot(it.x-dot.x,it.y-dot.y)<2 && dot.timestamp-it.timestamp<10000 }) {
   distortion.add(dot)
   if(distortion.size>128) distortion.removeAt(0)
   publish()
  }
 }
 private fun publish() {
  val anchors=stationary.filterValues { it.count>=4 && (mutable.value.find { d -> d.id==it.first.id }?.timestamp ?: 0)-it.first.timestamp>=20000 }.keys.toSet()
  scene.value=Scene(mutable.value,history.values.flatten(),distortion.toList(),anchors,nearby.values.filter { r -> mutable.value.none { it.id==r.id } })
 }
 @Synchronized fun expire(now:Long) {
  mutable.value=mutable.value.filter { now-it.timestamp<30000 }
  val ids=mutable.value.map { it.id }.toSet()
  history.keys.retainAll(ids); stationary.keys.retainAll(ids)
  history.values.forEach { it.removeAll { t -> now-t.dot.timestamp>=30000 } }
  distortion.removeAll { now-it.timestamp>=30000 }
  nearby.entries.removeAll { now-it.value.time>=10000 }
  publish()
 }
 @Synchronized fun rebase(transform:(Dot)->Dot) {
  mutable.value=mutable.value.map(transform)
  history.values.forEach { h -> for(i in h.indices) h[i]=h[i].copy(dot=transform(h[i].dot)) }
  for(i in distortion.indices) distortion[i]=transform(distortion[i])
  stationary.keys.toList().forEach { id -> stationary[id]?.let { stationary[id]=it.copy(first=transform(it.first)) } }
  publish()
 }
 @Synchronized fun clear() { mutable.value=emptyList(); history.clear(); distortion.clear(); nearby.clear(); stationary.clear(); publish() }
}