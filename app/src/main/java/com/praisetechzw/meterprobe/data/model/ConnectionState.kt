package com.praisetechzw.meterprobe.data.model

sealed class ConnectionState {
    object Disconnected : ConnectionState()
    object Connecting : ConnectionState()
    object Connected : ConnectionState()
    object Discovering : ConnectionState()
    object Ready : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}
