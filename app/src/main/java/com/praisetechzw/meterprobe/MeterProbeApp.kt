package com.praisetechzw.meterprobe

import android.app.Application
import com.praisetechzw.meterprobe.ble.BleManager
import com.praisetechzw.meterprobe.bluetooth.ClassicBluetoothManager
import com.praisetechzw.meterprobe.data.AppPreferences
import com.praisetechzw.meterprobe.data.db.AppDatabase
import com.praisetechzw.meterprobe.repository.BleRepository

class MeterProbeApp : Application() {
    private val appDatabase by lazy { AppDatabase.getDatabase(this) }
    private val bleManager by lazy { BleManager(this) }
    private val classicManager by lazy { ClassicBluetoothManager(this) }
    val appPreferences by lazy { AppPreferences(this) }

    val bleRepository by lazy {
        BleRepository(
            bleManager = bleManager,
            classicManager = classicManager,
            preferences = appPreferences,
            packetLogDao = appDatabase.packetLogDao(),
            sessionDao = appDatabase.sessionDao(),
            favoriteProtocolDao = appDatabase.favoriteProtocolDao(),
            deviceProfileDao = appDatabase.deviceProfileDao()
        )
    }
}
