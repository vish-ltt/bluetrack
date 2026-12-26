package dev.bluetrack
import dev.bluetrack.fusion.*
import dev.bluetrack.gps.Origin
import dev.bluetrack.map.*
import dev.bluetrack.analysis.Analysis
import dev.bluetrack.sync.Record
import dev.bluetrack.sync.*
import org.junit.Assert.*
import org.junit.Test
class LogicTest {
 @Test fun trafficLevels() {
  val tracks=(0..4).map { Dot(it.toString(),it.toDouble(),0.0,1000,"GPS",1.0) }
  assertNull(Analysis.traffic(emptyList(),1000))
  assertEquals(dev.bluetrack.analysis.TrafficStatus.GO,Analysis.traffic(tracks.take(1),1000))
  assertEquals(dev.bluetrack.analysis.TrafficStatus.SLOW,Analysis.traffic(tracks.take(3),1000))
  assertEquals(dev.bluetrack.analysis.TrafficStatus.AWAKE,Analysis.traffic(tracks,1000))
 }
 @Test fun distance() { assertEquals(1.0,Estimation.distance(-59),1e-8); assertTrue(Estimation.distance(-79)>1) }
 @Test fun geoRoundTrip() {
  val o=Origin(51.5,-.12); val (lat,lon)=o.geo(120.0,-45.0); val (x,y)=o.local(lat,lon)
  assertEquals(120.0,x,1e-5); assertEquals(-45.0,y,1e-5)
 }
 @Test fun multilateration() {
  val p=Estimation.locate(listOf(Range(0.0,0.0,5.0),Range(6.0,0.0,5.0),Range(0.0,8.0,5.0)))!!
  assertEquals(3.0,p.first,1e-8); assertEquals(4.0,p.second,1e-8)
  assertNull(Estimation.locate(listOf(Range(0.0,0.0,1.0),Range(1.0,0.0,1.0),Range(2.0,0.0,1.0))))
 }
 @Test fun weightingAndDistortion() {
  val p=Estimation.fuse(0.0 to 0.0,1.0,10.0 to 10.0,2.0)
  assertEquals(2.0,p.first,1e-8)
  assertTrue(Estimation.obstacle(30.0,10.0,3.0))
  assertFalse(Estimation.obstacle(12.0,10.0,3.0))
 }
 @Test fun agingAndMerge() {
  MapStore.clear()
  val d=Dot("a",1.0,2.0,1000,"GPS",1.0)
  MapStore.put(d); MapStore.put(d.copy(timestamp=900,x=10.0))
  assertEquals(1.0,MapStore.state.value.single().x,0.0)
  assertEquals(0.5f,Analysis.alpha(15000),0.001f)
  MapStore.expire(31001); assertTrue(MapStore.state.value.isEmpty())
 }
 @Test fun codec() {
  val p=Packet("sender",1,1.0,2.0,listOf(Record("a",3.0,4.0,2.0,1000,"GPS")))
  val bytes=Codec.encode(p)
  assertEquals(p,Codec.decode(bytes))
  assertNull(Codec.decode(bytes.copyOf(10)))
  assertNull(Codec.decode(bytes.copyOf().also { it[7]=2 }))
 }
 @Test fun motion() {
  val a=Dot("a",0.0,0.0,1000,"GPS",1.0)
  val b=a.copy(x=3.0,y=4.0,timestamp=2000)
  assertEquals(5.0,Analysis.motion(a,b)!!.speed,1e-8)
  assertEquals(1,Analysis.density(a,listOf(a,b.copy(id="b"))))
 }
}
