package moe.shizuku.manager.dolphy.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

private val packetCounter = AtomicLong(0L)
private val _packetsSent = MutableStateFlow(0L)
val dolphyBlePacketsSent: StateFlow<Long> = _packetsSent.asStateFlow()

fun trackBlePackets(count: Int) {
    val next = packetCounter.addAndGet(count.toLong())
    _packetsSent.value = next
}

fun resetBlePacketCounter() {
    packetCounter.set(0L)
    _packetsSent.value = 0L
}
