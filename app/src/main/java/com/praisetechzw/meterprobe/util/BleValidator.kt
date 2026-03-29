package com.praisetechzw.meterprobe.util

import kotlin.text.Regex

object BleValidator {
    private val MAC_PATTERN = Regex("^([0-9A-Fa-f]{2}[:-]){5}([0-9A-Fa-f]{2})$")

    fun isValidMac(address: String?): Boolean {
        if (address == null) return false
        if (address.length < 17) return false
        return MAC_PATTERN.matches(address)
    }
}
