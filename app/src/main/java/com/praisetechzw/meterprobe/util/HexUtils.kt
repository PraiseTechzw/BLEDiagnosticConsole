package com.praisetechzw.meterprobe.util

import java.nio.ByteBuffer
import java.nio.ByteOrder

object HexUtils {
    fun ByteArray.toHexString(): String {
        return joinToString(" ") { "%02X".format(it) }
    }

    fun ByteArray.toBinaryString(): String {
        return joinToString(" ") { b ->
            Integer.toBinaryString(b.toInt() and 0xFF).padStart(8, '0')
        }
    }

    fun ByteArray.toDecodedNumbers(): String {
        if (isEmpty()) return "--"
        val parts = mutableListOf<String>()
        if (size == 1) {
            val u8 = this[0].toInt() and 0xFF
            parts.add("U8:$u8")
            parts.add("I8:${this[0].toInt()}")
        } else if (size == 2) {
            val le = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).short
            val be = ByteBuffer.wrap(this).order(ByteOrder.BIG_ENDIAN).short
            parts.add("U16LE:${le.toInt() and 0xFFFF}")
            parts.add("U16BE:${be.toInt() and 0xFFFF}")
        } else if (size >= 4) {
            val bufLe = ByteBuffer.wrap(this, 0, 4).order(ByteOrder.LITTLE_ENDIAN)
            val u32Le = bufLe.int.toLong() and 0xFFFFFFFFL
            bufLe.rewind()
            val f32Le = bufLe.float
            parts.add("U32LE:$u32Le")
            if (f32Le.isFinite() && kotlin.math.abs(f32Le) < 1e9f) {
                parts.add("F32:${"%.3f".format(f32Le)}")
            }
        }
        return if (parts.isEmpty()) "--" else parts.joinToString("  |  ")
    }

    fun String.hexToByteArray(): ByteArray {
        val clean = this.replace(" ", "").replace(":", "").replace("-", "").replace("0x", "", ignoreCase = true)
        if (clean.isEmpty() || clean.length % 2 != 0) return byteArrayOf()
        return try {
            ByteArray(clean.length / 2) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: Exception) {
            byteArrayOf()
        }
    }

    fun ByteArray.toPrintableAscii(): String {
        return String(this, Charsets.ISO_8859_1).map { if (it in ' '..'~') it else '.' }.joinToString("")
    }

    fun String.isValidHex(): Boolean {
        val clean = this.replace(" ", "").replace(":", "").replace("-", "").replace("0x", "", ignoreCase = true)
        if (clean.isEmpty()) return true
        return clean.matches(Regex("^[0-9a-fA-F]*$")) && clean.length % 2 == 0
    }
}
