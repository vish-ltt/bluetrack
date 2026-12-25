package dev.bluetrack.map
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicLong
sealed interface Measurement {
 val time:Long
 data class Fix(val lat:Double,val lon:Double,val accuracy:Double,override val time:Long,val speed:Double?=null,val bearing:Double?=null):Measurement
 data class Ble(val id:String,val rssi:Int,val tx:Int,override val time:Long,val peerId:String?=null):Measurement
 data class Peer(val packet:dev.bluetrack.sync.Packet,override val time:Long):Measurement
}
data class Envelope(val sequence:Long,val measurement:Measurement)
class MeasurementBus {
 private val sequence=AtomicLong()
 private val lost=AtomicLong()
 private val mutable=MutableSharedFlow<Envelope>(extraBufferCapacity=128,onBufferOverflow=BufferOverflow.DROP_OLDEST)
 val events=mutable.asSharedFlow()
 val dropped get()=lost.get()
 @Synchronized fun emit(m:Measurement) { mutable.tryEmit(Envelope(sequence.incrementAndGet(),m)) }
 fun recordGap(count:Long) { if(count>0) lost.addAndGet(count) }
}