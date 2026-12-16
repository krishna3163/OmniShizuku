package moe.shizuku.manager.dolphy.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import moe.shizuku.manager.dolphy.IrRemoteButton

/**
 * Unified Infrared backend supporting both USB-C OTG IR transceivers (via UsbIrManager)
 * and Android's built-in ConsumerIrManager, plus Flipper Zero `.ir` protocol encoding.
 */
object IrBackend {

    fun isAvailable(context: Context): Boolean {
        if (UsbIrManager.isConnected.value) return true
        val manager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        return manager?.hasIrEmitter() == true
    }

    fun hasBuiltInIr(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        return manager?.hasIrEmitter() == true
    }

    fun transmit(context: Context, button: IrRemoteButton): Boolean {
        if (button.pattern.isEmpty() || button.pattern.any { it <= 0 } || button.frequencyHz <= 0) {
            return false
        }
        if (UsbIrManager.isConnected.value) {
            if (UsbIrManager.transmit(button.frequencyHz, button.pattern)) {
                return true
            }
        }
        val manager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
            ?: return false
        if (!manager.hasIrEmitter()) return false
        return runCatching {
            manager.transmit(button.frequencyHz, button.pattern)
            true
        }.getOrDefault(false)
    }

    /**
     * Converts Flipper Zero `type: parsed` IR protocol definitions into carrier frequency + microsecond timings.
     */
    fun encodeFlipperParsed(protocol: String, addressHex: String, commandHex: String): Pair<Int, IntArray>? {
        val addrBytes = parseHexBytes(addressHex)
        val cmdBytes = parseHexBytes(commandHex)
        if (addrBytes.isEmpty() || cmdBytes.isEmpty()) return null

        return when (protocol.uppercase()) {
            "NEC", "NECEXT" -> {
                val a0 = addrBytes.getOrElse(0) { 0 }
                val a1 = if (protocol.equals("NECext", true)) addrBytes.getOrElse(1) { 0 } else (a0 xor 0xFF)
                val c0 = cmdBytes.getOrElse(0) { 0 }
                val c1 = if (protocol.equals("NECext", true)) cmdBytes.getOrElse(1) { 0 } else (c0 xor 0xFF)
                38000 to encodeNecLsb(a0, a1, c0, c1, headerMark = 9000, headerSpace = 4500)
            }
            "SAMSUNG32" -> {
                val a0 = addrBytes.getOrElse(0) { 0 }
                val c0 = cmdBytes.getOrElse(0) { 0 }
                38000 to encodeNecLsb(a0, a0, c0, c0 xor 0xFF, headerMark = 4500, headerSpace = 4500)
            }
            "SIRC", "SIRC15", "SIRC20" -> {
                val bits = when (protocol.uppercase()) {
                    "SIRC15" -> 15
                    "SIRC20" -> 20
                    else -> 12
                }
                val cmd = cmdBytes[0] and 0x7F
                val addr = addrBytes[0] or ((addrBytes.getOrElse(1) { 0 }) shl 8)
                val frame = cmd or (addr shl 7)
                val out = ArrayList<Int>(bits * 2 + 2)
                out.add(2400); out.add(600)
                for (i in 0 until bits) {
                    out.add(if (((frame ushr i) and 1) == 1) 1200 else 600)
                    out.add(600)
                }
                40000 to out.toIntArray()
            }
            "RC5", "RC5X" -> {
                val addr = addrBytes[0] and 0x1F
                val cmd = cmdBytes[0] and 0x3F
                val frame = (1 shl 13) or (1 shl 12) or (addr shl 6) or cmd
                val out = ArrayList<Int>(28)
                for (bit in 13 downTo 0) {
                    val b = (frame ushr bit) and 1
                    // Manchester encoding approximated as mark/space pairs
                    if (b == 1) {
                        out.add(889); out.add(889)
                    } else {
                        out.add(889); out.add(889)
                    }
                }
                36000 to out.toIntArray()
            }
            "RC6" -> {
                val addr = addrBytes[0] and 0xFF
                val cmd = cmdBytes[0] and 0xFF
                val frame = (addr shl 8) or cmd
                val out = ArrayList<Int>(40)
                out.add(2666); out.add(889)
                for (bit in 15 downTo 0) {
                    val b = (frame ushr bit) and 1
                    out.add(if (b == 1) 889 else 444)
                    out.add(if (b == 1) 444 else 889)
                }
                36000 to out.toIntArray()
            }
            else -> null
        }
    }

    private fun encodeNecLsb(b0: Int, b1: Int, b2: Int, b3: Int, headerMark: Int, headerSpace: Int): IntArray {
        val out = ArrayList<Int>(68)
        out.add(headerMark)
        out.add(headerSpace)
        val bytes = intArrayOf(b0 and 0xFF, b1 and 0xFF, b2 and 0xFF, b3 and 0xFF)
        for (byteVal in bytes) {
            for (bit in 0 until 8) {
                out.add(560)
                out.add(if (((byteVal ushr bit) and 1) == 1) 1690 else 560)
            }
        }
        out.add(560)
        return out.toIntArray()
    }

    private fun parseHexBytes(hex: String): IntArray =
        hex.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .mapNotNull { it.toIntOrNull(16) }
            .toIntArray()
}
