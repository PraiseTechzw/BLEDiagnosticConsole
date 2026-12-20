package com.praisetechzw.meterprobe.data

import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight SharedPreferences-backed configuration store that persists
 * hardware scanning, MTU, logging, and UI formatting preferences.
 */
class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("meterprobe_prefs", Context.MODE_PRIVATE)

    private val _loggingLevel = MutableStateFlow(prefs.getString(KEY_LOG_LEVEL, "STANDARD") ?: "STANDARD")
    val loggingLevel = _loggingLevel.asStateFlow()

    private val _queueDelayMs = MutableStateFlow(prefs.getLong(KEY_QUEUE_DELAY, 60L))
    val queueDelayMs = _queueDelayMs.asStateFlow()

    private val _dataViewerFormat = MutableStateFlow(prefs.getString(KEY_DATA_FORMAT, "HEX / ASCII") ?: "HEX / ASCII")
    val dataViewerFormat = _dataViewerFormat.asStateFlow()

    private val _scanMode = MutableStateFlow(prefs.getInt(KEY_SCAN_MODE, ScanSettings.SCAN_MODE_LOW_LATENCY))
    val scanMode = _scanMode.asStateFlow()

    private val _preferredMtu = MutableStateFlow(prefs.getInt(KEY_PREFERRED_MTU, 512))
    val preferredMtu = _preferredMtu.asStateFlow()

    private val _autoReconnect = MutableStateFlow(prefs.getBoolean(KEY_AUTO_RECONNECT, false))
    val autoReconnect = _autoReconnect.asStateFlow()

    private val _autoSnapshot = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SNAPSHOT, false))
    val autoSnapshot = _autoSnapshot.asStateFlow()

    private val _retentionPolicy = MutableStateFlow(prefs.getString(KEY_RETENTION, "30 SESSIONS") ?: "30 SESSIONS")
    val retentionPolicy = _retentionPolicy.asStateFlow()

    fun setLoggingLevel(value: String) {
        prefs.edit().putString(KEY_LOG_LEVEL, value).apply()
        _loggingLevel.value = value
    }

    fun setQueueDelayMs(value: Long) {
        prefs.edit().putLong(KEY_QUEUE_DELAY, value).apply()
        _queueDelayMs.value = value
    }

    fun setDataViewerFormat(value: String) {
        prefs.edit().putString(KEY_DATA_FORMAT, value).apply()
        _dataViewerFormat.value = value
    }

    fun setScanMode(value: Int) {
        prefs.edit().putInt(KEY_SCAN_MODE, value).apply()
        _scanMode.value = value
    }

    fun setPreferredMtu(value: Int) {
        prefs.edit().putInt(KEY_PREFERRED_MTU, value).apply()
        _preferredMtu.value = value
    }

    fun setAutoReconnect(value: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RECONNECT, value).apply()
        _autoReconnect.value = value
    }

    fun setAutoSnapshot(value: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SNAPSHOT, value).apply()
        _autoSnapshot.value = value
    }

    fun setRetentionPolicy(value: String) {
        prefs.edit().putString(KEY_RETENTION, value).apply()
        _retentionPolicy.value = value
    }

    companion object {
        private const val KEY_LOG_LEVEL = "log_level"
        private const val KEY_QUEUE_DELAY = "queue_delay_ms"
        private const val KEY_DATA_FORMAT = "data_format"
        private const val KEY_SCAN_MODE = "scan_mode"
        private const val KEY_PREFERRED_MTU = "preferred_mtu"
        private const val KEY_AUTO_RECONNECT = "auto_reconnect"
        private const val KEY_AUTO_SNAPSHOT = "auto_snapshot"
        private const val KEY_RETENTION = "retention_policy"
    }
}
