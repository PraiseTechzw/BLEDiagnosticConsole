package com.praisetechzw.meterprobe

import android.app.Application
import com.praisetechzw.meterprobe.ble.BleManager
import com.praisetechzw.meterprobe.data.db.AppDatabase
import com.praisetechzw.meterprobe.repository.BleRepository

class MeterProbeApp : Application() {
    private val appDatabase by lazy { AppDatabase.getDatabase(this) }
    private val bleManager by lazy { BleManager(this) }

    val bleRepository by lazy {
        BleRepository(
            bleManager = bleManager,
            packetLogDao = appDatabase.packetLogDao(),
            sessionDao = appDatabase.sessionDao(),
            favoriteProtocolDao = appDatabase.favoriteProtocolDao()
        )
    }

    override fun onCreate() {
        super.onCreate()
    }
}
