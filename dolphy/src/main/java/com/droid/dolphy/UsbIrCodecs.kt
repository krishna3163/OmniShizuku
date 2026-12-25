package com.droid.dolphy

import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import java.util.PriorityQueue
import kotlin.math.roundToInt

/**
 * Wire encoders for the supported USB IR dongles.
 *
 * They live in their own file so the pure byte-level logic can be tested on the
 * JVM without a USB device attached.
 */

/**
 * Picks which endpoint numbers to use on an interface.
 *
 * Bulk IN/OUT endpoints usually share a number (0x01 / 0x81) but some dongles
 * use different numbers (for example OUT 0x02, IN 0x81). Prefer a matching
 * pair, otherwise fall back to the first OUT and the first IN.
 */
internal fun chooseEndpointPairNumbers(outNumbers: List<Int>, inNumbers: List<Int>): Pair<Int, Int>? {
    if (outNumbers.isEmpty() || inNumbers.isEmpty()) return null
    val inSet = inNumbers.toSet()
    val shared = outNumbers.filter { it in inSet }.minOrNull()
    if (shared != null) return shared to shared
    return outNumbers.min() to inNumbers.min()
}

internal fun drainUsb(conn: UsbDeviceConnection?, inEp: UsbEndpoint?, timeoutMs: Int) {
    if (conn == null || inEp == null) return
    val size = maxOf(64, inEp.maxPacketSize)
    val buf = ByteArray(size)
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        val res = conn.bulkTransfer(inEp, buf, size, 15)
        if (res <= 0) break
    }
}

/**
 * Endpoints of one USB interface, split by transfer type and direction.
 * Numbers are endpoint numbers (the low nibble of the address).
 */
internal data class InterfaceEndpointInfo(
    val interfaceIndex: Int,
    val bulkOut: List<Int> = emptyList(),
    val bulkIn: List<Int> = emptyList(),
    val interruptOut: List<Int> = emptyList(),
    val interruptIn: List<Int> = emptyList()
)

internal data class EndpointCandidate(
    val interfaceIndex: Int,
    val outNumber: Int,
    val inNumber: Int,
    val bulk: Boolean
)

/**
 * All plausible IN/OUT endpoint pairs, matching numbers first (0x01/0x81),
 * then cross-numbered pairs (OUT 0x02 / IN 0x81).
 */
internal fun endpointPairs(outNumbers: List<Int>, inNumbers: List<Int>): List<Pair<Int, Int>> {
    if (outNumbers.isEmpty() || inNumbers.isEmpty()) return emptyList()
    val outs = outNumbers.distinct().sorted()
    val ins = inNumbers.distinct().sorted()
    val result = mutableListOf<Pair<Int, Int>>()
    for (n in outs) {
        if (n in ins) result.add(n to n)
    }
    for (o in outs) {
        for (i in ins) {
            if (o != i) result.add(o to i)
        }
    }
    return result
}

/**
 * Selection order when opening a dongle: bulk pairs on every interface first,
 * then interrupt pairs. Some dongles expose several interfaces (CDC control +
 * data) or use interrupt endpoints instead of bulk ones.
 */
internal fun rankEndpointCandidates(interfaces: List<InterfaceEndpointInfo>): List<EndpointCandidate> {
    val bulkCandidates = mutableListOf<EndpointCandidate>()
    val interruptCandidates = mutableListOf<EndpointCandidate>()
    for (intf in interfaces) {
        for ((o, i) in endpointPairs(intf.bulkOut, intf.bulkIn)) {
            bulkCandidates.add(EndpointCandidate(intf.interfaceIndex, o, i, true))
        }
        for ((o, i) in endpointPairs(intf.interruptOut, intf.interruptIn)) {
            interruptCandidates.add(EndpointCandidate(intf.interfaceIndex, o, i, false))
        }
    }
    return bulkCandidates + interruptCandidates
}

/** Known USB-serial bridge chips that cannot drive an IR dongle. */
internal fun usbSerialBridgeName(vendorId: Int, productId: Int): String? = when (vendorId to productId) {
    0x1A86 to 0x7523 -> "CH340"
    0x1A86 to 0x5523 -> "CH341"
    0x10C4 to 0xEA60 -> "CP2102"
    0x0403 to 0x6001 -> "FT232"
    0x067B to 0x2303 -> "PL2303"
    else -> null
}

/**
 * True when the device exposes a vendor-defined HID interface (USB class 3,
 * subclass other than the boot subclass 1 used by keyboards and mice).
 */
internal fun isVendorDefinedHid(interfaces: List<Triple<Int, Int, Int>>): Boolean {
    val hid = interfaces.filter { it.first == 0x03 }
    if (hid.isEmpty()) return false
    return hid.any { it.second != 0x01 }
}

/** Reply to the ElkSmart / Ocrustar identify command (FC FC FC FC). */
internal sealed class ElkSmartHandshakeReply {
    data class DeviceId(val hi: Int, val lo: Int) : ElkSmartHandshakeReply()
    data class Version(val payload: List<Int>) : ElkSmartHandshakeReply()
}

/**
 * Finds the first FC/FA marker in a USB reply.
 *
 * Some dongles emit a leading detect sequence (for example the iAP2
 * `FF 55 02 00 EE 10`) before the FC/FA reply, and some answer the hello with
 * `FA FA FA FA <type hi> <type lo>` instead of `FC FC FC FC <type hi> <type lo>`.
 * Both cases used to fail the handshake.
 */
internal fun parseElkSmartHandshakeReply(buffer: ByteArray, length: Int): ElkSmartHandshakeReply? {
    val n = minOf(length, buffer.size)
    var i = 0
    while (i + 4 <= n) {
        if (isMarkerAt(buffer, i, 0xFC)) {
            if (i + 6 <= n) {
                return ElkSmartHandshakeReply.DeviceId(
                    buffer[i + 4].toInt() and 0xFF,
                    buffer[i + 5].toInt() and 0xFF
                )
            }
            return null
        }
        if (isMarkerAt(buffer, i, 0xFA)) {
            val payload = (i + 4 until minOf(n, i + 16)).map { buffer[it].toInt() and 0xFF }
            return ElkSmartHandshakeReply.Version(payload)
        }
        i++
    }
    return null
}

private fun isMarkerAt(buffer: ByteArray, offset: Int, marker: Int): Boolean {
    val b = marker.toByte()
    return buffer[offset] == b && buffer[offset + 1] == b && buffer[offset + 2] == b && buffer[offset + 3] == b
}

/** Chooses D552 (raw pulse compression) or D226 (Huffman) for the session. */
internal fun resolveElkSmartSubtype(reply: ElkSmartHandshakeReply?, productId: Int): String {
    if (reply is ElkSmartHandshakeReply.DeviceId) {
        when (reply.hi to reply.lo) {
            0x02 to 0xAA -> return "D226"
            0x70 to 0x01 -> return "D552"
        }
    }
    return if (productId == 0x02AA) "D226" else "D552"
}

/**
 * ZaZa / Tiqiaa / Tview dongles (VID 0x10C4 or 0x045E, PID 0x8468).
 * "ST" framed protocol: a hello frame opens the session, then RLE mark/space
 * payloads are sent in chunks.
 */
internal class LegacyBulkStEncoder {
    private var e = 1
    private var f = 0

    private fun nextE(): Int {
        e = if (e < 0x0F) e + 1 else 0x01
        return e
    }

    private fun nextF(): Int {
        f = if (f < 0x7F) f + 1 else 0x01
        return f
    }

    fun openHandshake(conn: UsbDeviceConnection, inEp: UsbEndpoint, outEp: UsbEndpoint): Boolean {
        drainUsb(conn, inEp, 80)
        val frame = byteArrayOf(
            0x02, 0x09, nextE().toByte(), 0x01, 0x01, 0x53, 0x54, nextF().toByte(), 0x53, 0x45, 0x4E
        )
        val sent = conn.bulkTransfer(outEp, frame, frame.size, 250)
        drainUsb(conn, inEp, 250)
        return sent > 0
    }

    fun postTransmitDelayMs(pattern: IntArray): Int {
        var totalUs = 0
        for (v in pattern) totalUs += maxOf(0, v)
        return maxOf(25, (totalUs / 1000) + 2)
    }

    fun encode(freqHz: Int, pattern: IntArray): List<ByteArray>? {
        if (pattern.isEmpty()) return null
        val normalized = pattern.map { maxOf(1, it) }.toMutableList()
        if (normalized.size % 2 == 0) {
            val tail = normalized.last()
            normalized[normalized.size - 1] = if (tail > 3000) tail - 3000 else 10
        }

        val payload = mutableListOf<Byte>(0x53, 0x54, nextF().toByte(), 0x44, 0x00)
        for (i in normalized.indices) {
            var units = normalized[i] / 16
            if (units <= 0) units = 1
            val isMark = (i % 2 == 0)
            while (units > 0) {
                val chunk = minOf(units, 0x7F)
                units -= chunk
                val byteVal = chunk or (if (isMark) 0x80 else 0x00)
                payload.add(byteVal.toByte())
            }
        }
        payload.add(0x45.toByte())
        payload.add(0x4E.toByte())

        val maxPayloadPerFrame = 0x38
        val total = maxOf(1, (payload.size + maxPayloadPerFrame - 1) / maxPayloadPerFrame)
        val eVal = nextE().toByte()
        val frames = mutableListOf<ByteArray>()
        var offset = 0
        var index = 1
        while (offset < payload.size) {
            val take = minOf(maxPayloadPerFrame, payload.size - offset)
            val frame = ByteArray(take + 5)
            frame[0] = 0x02
            frame[1] = (take + 3).toByte()
            frame[2] = eVal
            frame[3] = total.toByte()
            frame[4] = index.toByte()
            for (j in 0 until take) {
                frame[5 + j] = payload[offset + j]
            }
            frames.add(frame)
            offset += take
            index++
        }
        return frames
    }
}

/**
 * ElkSmart / Ocrustar D552 and D226 dongles (VID 0x045C).
 * The byte layout follows the reverse-engineered protocol: hello + device ID
 * handshake, pulse-pair compression, optional Huffman coding for D226, then
 * 62-byte frames with a mangled checksum.
 */
internal class ElkSmartBulkEncoder {
    var subtype: String? = null
        private set

    /** The vendor app sends one USB frame every 2 ms. */
    val interFrameDelayMs: Int = 2

    fun openHandshake(conn: UsbDeviceConnection, inEp: UsbEndpoint, outEp: UsbEndpoint, productId: Int = 0): Boolean {
        drainUsb(conn, inEp, 80)
        val identify = byteArrayOf(0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte(), 0xFC.toByte())
        val packet = maxOf(64, inEp.maxPacketSize)

        for (attempt in 0 until 3) {
            if (conn.bulkTransfer(outEp, identify, identify.size, 250) <= 0) continue
            val buf = ByteArray(packet * 2)
            var total = 0
            var reply: ElkSmartHandshakeReply? = null
            val deadline = System.currentTimeMillis() + 500
            while (System.currentTimeMillis() < deadline && total < buf.size) {
                val resp = ByteArray(packet)
                val n = conn.bulkTransfer(inEp, resp, packet, 100)
                if (n > 0) {
                    val copy = minOf(n, buf.size - total)
                    System.arraycopy(resp, 0, buf, total, copy)
                    total += copy
                    reply = parseElkSmartHandshakeReply(buf, total)
                    if (reply != null) break
                }
            }
            when (reply) {
                is ElkSmartHandshakeReply.DeviceId -> {
                    subtype = resolveElkSmartSubtype(reply, productId)
                    // Protocol requires an AUTH_ACK after the device identifies itself.
                    val ack = byteArrayOf(0xFA.toByte(), 0xFA.toByte(), 0xFA.toByte(), 0xFA.toByte())
                    return conn.bulkTransfer(outEp, ack, ack.size, 250) > 0
                }
                is ElkSmartHandshakeReply.Version -> {
                    // The dongle answered the hello with its version instead of an
                    // ID. Echoing FA FA FA FA here starts an ACK loop, so just accept it.
                    subtype = resolveElkSmartSubtype(reply, productId)
                    return true
                }
                null -> {
                    // No usable reply yet; retry the hello.
                }
            }
        }
        return false
    }

    fun postTransmitDelayMs(pattern: IntArray): Int {
        var totalUs = 0
        for (v in pattern) totalUs += maxOf(0, v)
        return maxOf(80, ((totalUs + 500) / 1000) + 25)
    }

    fun encode(freqHz: Int, pattern: IntArray): List<ByteArray>? {
        if (pattern.isEmpty()) return null
        val pulses = mutableListOf<Pair<Int, Int>>()
        var idx = 0
        while (idx < pattern.size) {
            val onUs = maxOf(0, pattern[idx])
            val offUs = if (idx + 1 < pattern.size) maxOf(0, pattern[idx + 1]) else 10000
            pulses.add(Pair(onUs, offUs))
            idx += 2
        }

        val raw = compressPulses(pulses)
        val payload = if (subtype == "D226") encodeD226Payload(raw) else raw

        val f = freqHz + 0x7FFFF
        val msg = mutableListOf<Byte>()
        msg.add(0xFF.toByte()); msg.add(0xFF.toByte()); msg.add(0xFF.toByte()); msg.add(0xFF.toByte())
        msg.add(mangleByte(f shr 8))
        msg.add(mangleByte(f shr 16))
        msg.add(mangleByte(f))
        msg.add(mangleByte(payload.size shr 8))
        msg.add(mangleByte(payload.size))
        for (b in payload) msg.add(b)

        val frames = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < msg.size) {
            val chunk = minOf(62, msg.size - offset)
            val frame = ByteArray(if (chunk == 62) 63 else chunk)
            for (j in 0 until chunk) {
                frame[j] = msg[offset + j]
            }
            if (chunk == 62) {
                frame[62] = checksum62(frame)
            }
            frames.add(frame)
            offset += chunk
        }
        return frames
    }

    /**
     * Encodes the top-2 pulse-pair dictionary.
     *
     * The device expects the shorter pair as pair0 (shorthand 0x00) and the
     * longer pair as pair1 (shorthand 0x01), with pair1 written first in the
     * header. Picking the top 2 by frequency and then ordering them by total
     * duration keeps that layout.
     */
    internal fun compressPulses(pulses: List<Pair<Int, Int>>): ByteArray {
        if (pulses.isEmpty()) return ByteArray(0)
        val freq = mutableMapOf<Pair<Int, Int>, Int>()
        for (p in pulses) freq[p] = (freq[p] ?: 0) + 1
        val top = freq.entries.sortedByDescending { it.value }.take(2).map { it.key }
        val byDuration = top.sortedBy { it.first + it.second }
        val pair0 = byDuration[0]
        val pair1 = byDuration.getOrElse(1) { byDuration[0] }

        val out = mutableListOf<Byte>()
        compressValueUs(pair1.first, out)
        compressValueUs(pair1.second, out)
        compressValueUs(pair0.first, out)
        compressValueUs(pair0.second, out)
        out.add(0xFF.toByte()); out.add(0xFF.toByte()); out.add(0xFF.toByte())

        for (p in pulses) {
            if (p == pair0) {
                out.add(0x00.toByte())
            } else if (p == pair1) {
                out.add(0x01.toByte())
            } else {
                compressValueUs(p.first, out)
                compressValueUs(p.second, out)
            }
        }
        return out.toByteArray()
    }

    /**
     * LEB128 with the protocol's divide-by-16 prescaling. For example
     * 9000 us -> 563 -> B3 04 and 40000 us -> 2500 -> C4 13.
     * Values <= 1 are emitted as-is.
     */
    internal fun compressValueUs(valueUs: Int, out: MutableList<Byte>) {
        var v = if (valueUs <= 1) valueUs else (valueUs / 16.0f).roundToInt()
        while (true) {
            var b = v and 0x7F
            v = v ushr 7
            if (v != 0) b = b or 0x80
            if ((b and 0xFF) == 0xFF) b = 0xFE
            out.add((b and 0xFF).toByte())
            if (v == 0) break
        }
    }

    internal fun encodeD226Payload(raw: ByteArray): ByteArray {
        if (raw.isEmpty()) return raw
        val freq = IntArray(256)
        for (b in raw) freq[b.toInt() and 0xFF]++

        class Node(val symbol: Int?, val weight: Int, val left: Node? = null, val right: Node? = null) : Comparable<Node> {
            override fun compareTo(other: Node): Int = this.weight.compareTo(other.weight)
        }

        val pq = PriorityQueue<Node>()
        for (i in 0 until 256) {
            if (freq[i] > 0) pq.add(Node(i, freq[i]))
        }
        if (pq.isEmpty()) return raw
        while (pq.size > 1) {
            val left = pq.poll()!!
            val right = pq.poll()!!
            pq.add(Node(null, left.weight + right.weight, left, right))
        }

        val codeMap = mutableMapOf<Int, String>()
        fun buildCodes(n: Node, prefix: String) {
            if (n.symbol != null) {
                codeMap[n.symbol] = if (prefix.isEmpty()) "0" else prefix
                return
            }
            n.left?.let { buildCodes(it, prefix + "0") }
            n.right?.let { buildCodes(it, prefix + "1") }
        }
        buildCodes(pq.peek()!!, "")

        val out = mutableListOf<Byte>()
        val numCodes = codeMap.size
        out.add(((numCodes shr 8) and 0xFF).toByte())
        out.add((numCodes and 0xFF).toByte())
        for ((sym, _) in codeMap.entries.sortedBy { it.key }) {
            val w = freq[sym]
            out.add((sym and 0xFF).toByte())
            out.add(((w shr 8) and 0xFF).toByte())
            out.add((w and 0xFF).toByte())
        }

        val bitStr = StringBuilder()
        for (b in raw) {
            bitStr.append(codeMap[b.toInt() and 0xFF] ?: "0")
        }
        val tailBits = bitStr.length % 8
        if (tailBits > 0) {
            for (k in 0 until (8 - tailBits)) bitStr.append("0")
        }
        out.add((tailBits and 0xFF).toByte())
        var idx = 0
        while (idx < bitStr.length) {
            val b = bitStr.substring(idx, idx + 8).toInt(2)
            out.add((b and 0xFF).toByte())
            idx += 8
        }
        return out.toByteArray()
    }

    internal fun mangleByte(v: Int): Byte {
        var value = v and 0xFF
        var reversed = 0
        for (i in 0 until 8) {
            reversed = (reversed shl 1) or (value and 1)
            value = value shr 1
        }
        return (reversed.inv() and 0xFF).toByte()
    }

    internal fun checksum62(buf: ByteArray): Byte {
        var total = 0
        for (i in 0 until 62) {
            total += buf[i].toInt() and 0xFF
        }
        val x = (total and 0xF0) or ((total shr 8) and 0x0F)
        return mangleByte(x)
    }
}
