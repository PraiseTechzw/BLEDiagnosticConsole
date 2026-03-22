package com.praisetechzw.meterprobe.util

import java.util.Locale

object HexUtils {
    fun ByteArray.toHexString(): String {
        return joinToString(" ") { "%02X".format(it) }
    }

    fun String.hexToByteArray(): ByteArray {
        val clean = this.replace(" ", "").replace("0x", "")
        if (clean.length % 2 != 0) return byteArrayOf()
        return try {
            ByteArray(clean.length / 2) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (e: Exception) {
            byteArrayOf()
        }
    }

    fun ByteArray.toPrintableAscii(): String {
        return String(this).map { if (it in ' '..'~') it else '.' }.joinToString("")
    }

    fun String.isValidHex(): Boolean {
        val clean = this.replace(" ", "").replace("0x", "")
        if (clean.isEmpty()) return true
        return clean.matches(Regex("^[0-9a-fA-F]*$")) && clean.length % 2 == 0
    }
}
