package dev.bluetrack.sync
import java.io.*
data class Record(val id:String,val x:Double,val y:Double,val accuracy:Double,val time:Long,val source:String)
data class Packet(val sender:String,val sequence:Long,val lat:Double,val lon:Double,val records:List<Record>,val originId:String=sender)
object Codec {
 const val MAX=256
 fun encode(p:Packet):ByteArray {
  require(p.records.size<=MAX)
  val bytes=ByteArrayOutputStream()
  DataOutputStream(bytes).use { o ->
   o.writeInt(0x4254524b); o.writeInt(1); o.writeUTF(p.sender); o.writeUTF(p.originId); o.writeLong(p.sequence)
   o.writeDouble(p.lat); o.writeDouble(p.lon); o.writeInt(p.records.size)
   p.records.forEach { o.writeUTF(it.id); o.writeDouble(it.x); o.writeDouble(it.y); o.writeDouble(it.accuracy); o.writeLong(it.time); o.writeUTF(it.source) }
  }
  return bytes.toByteArray()
 }
 fun decode(bytes:ByteArray):Packet? = try {
  require(bytes.size<=65536)
  DataInputStream(ByteArrayInputStream(bytes)).use { i ->
   require(i.readInt()==0x4254524b && i.readInt()==1)
   val sender=i.readUTF(); val originId=i.readUTF(); val seq=i.readLong(); val lat=i.readDouble(); val lon=i.readDouble()
   require(sender.length in 1..128 && originId.length in 1..128 && lat in -90.0..90.0 && lon in -180.0..180.0)
   val count=i.readInt(); require(count in 0..MAX)
   val records=List(count) {
    val r=Record(i.readUTF(),i.readDouble(),i.readDouble(),i.readDouble(),i.readLong(),i.readUTF())
    require(r.id.length in 1..128 && r.source.length in 1..32 && r.x.isFinite() && r.y.isFinite() && r.accuracy.isFinite() && r.accuracy>0 && r.time>0)
    r
   }
   require(i.available()==0); Packet(sender,seq,lat,lon,records,originId)
  }
 } catch (_:Exception) { null }
}