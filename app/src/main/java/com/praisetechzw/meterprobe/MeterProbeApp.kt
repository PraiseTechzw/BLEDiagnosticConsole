package com.praisetechzw.meterprobe

import android.app.Application
import com.praisetechzw.meterprobe.ble.BleManager
import com.praisetechzw.meterprobe.data.db.AppDatabase
import com.praisetechzw.meterprobe.repository.BleRepository

class MeterProbeApp : Application() {
    private val appDatabase by lazy { AppDatabase.getDatabase(this) }
    private val bleManager by lazy { BleManager(this) }
    private val classicManager by lazy { com.praisetechzw.meterprobe.bluetooth.ClassicBluetoothManager(this) }

    val bleRepository by lazy {
        BleRepository(
            bleManager = bleManager,
            classicManager = classicManager,
            packetLogDao = appDatabase.packetLogDao(),
            sessionDao = appDatabase.sessionDao(),
            favoriteProtocolDao = appDatabase.favoriteProtocolDao(),
            deviceProfileDao = appDatabase.deviceProfileDao()
        )
    }

    override fun onCreate() {
        super.onCreate()
    }
}
