package com.praisetechzw.meterprobe.ui.screen.diagnostic

import android.bluetooth.BluetoothGattCharacteristic
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.praisetechzw.meterprobe.data.model.*
import com.praisetechzw.meterprobe.repository.BleRepository
import com.praisetechzw.meterprobe.util.BleValidator
import com.praisetechzw.meterprobe.util.HexUtils.toHexString
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.*

class DiagnosticViewModel(private val repository: BleRepository) : ViewModel() {

    private val _step = MutableStateFlow<DiagnosticStep>(DiagnosticStep.Idle)
    val step = _step.asStateFlow()

    private val _sessions = MutableStateFlow<List<ProbeSession>>(java.util.ArrayList<ProbeSession>())
    val sessions = _sessions.asStateFlow()

    private var currentRun: DiagnosticRun? = null

    companion object {
        val WRITABLE_CHAR_UUIDS = java.util.Arrays.asList(
            UUID.fromString("e973f2e2-b19e-11e2-9e96-0800200c9a66"),
            UUID.fromString("457871e8-d516-4ca1-9116-57d0b17b9cb2"),
            UUID.fromString("9d84b9a3-000c-49d8-9183-855b673fda31"),
            UUID.fromString("8082caa8-41a6-4021-91c6-56f9b954cc34"),
            UUID.fromString("724249f0-5ec3-4b5f-8804-42345af08651")
        )

        val NOTIFY_CHAR_UUIDS = java.util.Arrays.asList(
            UUID.fromString("5f78df94-798c-46f5-990a-b3eb6a065c88"),
            UUID.fromString("d973f2e1-b19e-11e2-9e96-0800200c9a66"),
            UUID.fromString("d973f2e2-b19e-11e2-9e96-0800200c9a66")
        )

        val SNAPSHOT_CHAR_UUIDS = java.util.Arrays.asList(
            UUID.fromString("5f78df94-798c-46f5-990a-b3eb6a065c88"),
            UUID.fromString("64b4e8b5-0de5-401b-a21d-acc8db3b913a"),
            UUID.fromString("42c3dfdd-77be-4d9c-8454-8f875267fb3b"),
            UUID.fromString("b7de1eea-823d-43bb-a3af-c4903dfce23c")
        )

        val PAYLOADS = java.util.Arrays.asList("01", "0100")
    }

    fun startDiagnostic(address: String) {
        if (!BleValidator.isValidMac(address)) {
            _step.value = DiagnosticStep.Failed("No valid meter selected. Please open Scanner.")
            return
        }

        // Initialize sessions
        val probeList = java.util.ArrayList<ProbeAttempt>()
        val wSize = WRITABLE_CHAR_UUIDS.size
        val pSize = PAYLOADS.size
        var i = 0
        while (i < wSize) {
            val uuid = WRITABLE_CHAR_UUIDS.get(i)
            var j = 0
            while (j < pSize) {
                val payload = PAYLOADS.get(j)
                probeList.add(ProbeAttempt(uuid, payload))
                j++
            }
            i++
        }

        val sessionList = java.util.ArrayList<ProbeSession>()
        val totalProbes = probeList.size
        var k = 0
        while (k < totalProbes) {
            sessionList.add(ProbeSession(id = k + 1, target = probeList.get(k)))
            k++
        }

        _sessions.value = sessionList
        currentRun = DiagnosticRun(
            deviceAddress = address,
            sessions = sessionList,
            currentSessionIndex = 0,
            isStarted = true
        )

        runNextProbe()
    }

    fun resumeDiagnostic() {
        val run = currentRun ?: return
        if (run.isFinished) return
        runNextProbe()
    }

    fun restartDiagnostic() {
        val run = currentRun ?: return
        val address = run.deviceAddress
        startDiagnostic(address)
    }

    fun runNextProbe() {
        val run = currentRun ?: return
        if (run.currentSessionIndex >= run.sessions.size) {
            finishDiagnostic()
            return
        }

        val session = run.sessions.get(run.currentSessionIndex)
        viewModelScope.launch {
            try {
                executeProbeSession(run.deviceAddress, session)
            } finally {
                // Determine next action
                run.currentSessionIndex++
                _sessions.value = java.util.ArrayList<ProbeSession>(run.sessions) // Trigger UI update
                
                if (run.currentSessionIndex < run.sessions.size) {
                    _step.value = DiagnosticStep.SessionPaused(session, run.currentSessionIndex)
                } else {
                    finishDiagnostic()
                }
            }
        }
    }

    private suspend fun executeProbeSession(address: String, session: ProbeSession) {
        val targetUuidStr = session.target.characteristicUuid.toString()
        // Use manual substring via charArray if substring fails
        val shortUuid = if (targetUuidStr.length > 8) {
            val chars = targetUuidStr.toCharArray()
            val shortChars = CharArray(8)
            java.lang.System.arraycopy(chars, 0, shortChars, 0, 8)
            java.lang.String(shortChars)
        } else {
            targetUuidStr
        }
        
        android.util.Log.i("DiagnosticViewModel", "=== SESSION ${session.id} START (Target: $shortUuid) ===")
        
        session.startTime = System.currentTimeMillis()
        session.status = SessionStatus.RUNNING
        _step.value = DiagnosticStep.SessionRunning(session, "Connecting...")

        try {
            // 1. Connect
            repository.disconnect() // Explicitly close GATT
            delay(1000) 
            repository.connect(address)
            
            // Wait for connection
            var connected = false
            var attempt = 0
            while (attempt < 20) {
                if (repository.isConnected.value) {
                    connected = true
                    break
                }
                delay(250)
                attempt++
            }
            if (!connected) {
                session.status = SessionStatus.FAILED_TO_CONNECT
                return
            }

            // 2. Discover Services
            _step.value = DiagnosticStep.SessionRunning(session, "Discovering...")
            repository.discoverServices()
            delay(1500)
            session.servicesDiscovered = true

            // 3. Enable Notifications
            _step.value = DiagnosticStep.SessionRunning(session, "Enabling Notifications...")
            var subCount = 0
            val nSize = NOTIFY_CHAR_UUIDS.size
            var ni = 0
            while (ni < nSize) {
                val uuid = NOTIFY_CHAR_UUIDS.get(ni)
                try {
                    repository.enableNotifications(uuid)
                    subCount++
                    delay(350)
                } catch (e: Exception) {
                    android.util.Log.e("DiagnosticViewModel", "Failed to sub to $uuid")
                }
                ni++
            }
            session.subscribeSuccess = subCount > 0

            // 4. Baseline Read
            _step.value = DiagnosticStep.SessionRunning(session, "Baseline Readings...")
            val baseline = java.util.ArrayList<SessionSnapshot>()
            val sSize = SNAPSHOT_CHAR_UUIDS.size
            var si = 0
            while (si < sSize) {
                val uuid = SNAPSHOT_CHAR_UUIDS.get(si)
                try {
                    val value = repository.readCharacteristic(uuid)
                    baseline.add(SessionSnapshot(uuid, value))
                    delay(350)
                } catch (e: Exception) {}
                si++
            }
            session.baselineSnapshot = baseline

            if (!repository.isConnected.value) {
                session.status = SessionStatus.DISCONNECTED_BEFORE_WRITE
                return
            }

            // 5. Write Payload
            _step.value = DiagnosticStep.SessionRunning(session, "Writing Probe...")
            val notifyUuidSet = NOTIFY_CHAR_UUIDS.toHashSet()
            val notifications = mutableListOf<String>()
            val observationWindowMs = 5000L
            var captureJob: kotlinx.coroutines.Job? = null
            var writeTime = 0L

            try {
                // Start capture immediately before sending the probe so captured evidence is time-bounded.
                writeTime = System.currentTimeMillis()
                captureJob = viewModelScope.launch {
                    repository.bleEvents.collect { event ->
                        if (event is BleEvent.CharacteristicChanged &&
                            event.characteristicUuid in notifyUuidSet &&
                            event.occurredAt >= writeTime &&
                            event.occurredAt < writeTime + observationWindowMs
                        ) {
                            val prefix = if (event.indication) "IND" else "NOTIF"
                            notifications.add("$prefix:${event.value.toHexString()}")
                        }
                    }
                }

                repository.writeCharacteristic(
                    session.target.characteristicUuid,
                    session.target.payloadHex,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                )
                session.writeSuccess = true
            } catch (e: Exception) {
                session.writeSuccess = false
            }

            // 6. Wait for response (5-8 seconds)
            _step.value = DiagnosticStep.SessionRunning(session, "Observing (5s)...")
            delay(5000)

            // Close the evidence capture window and persist what we observed.
            captureJob?.cancelAndJoin()
            session.notificationsReceived = notifications

            if (!repository.isConnected.value) {
                session.status = SessionStatus.DISCONNECTED_AFTER_WRITE
                return
            }

            // 7. Post-write Read
            _step.value = DiagnosticStep.SessionRunning(session, "Follow-up Readings...")
            val postRead = java.util.ArrayList<SessionSnapshot>()
            var fi = 0
            while (fi < sSize) {
                val uuid = SNAPSHOT_CHAR_UUIDS.get(fi)
                try {
                    val value = repository.readCharacteristic(uuid)
                    postRead.add(SessionSnapshot(uuid, value))
                    delay(350)
                } catch (e: Exception) {}
                fi++
            }
            session.postWriteSnapshot = postRead

            session.status = SessionStatus.COMPLETED

        } catch (e: Exception) {
            android.util.Log.e("DiagnosticViewModel", "Session error: ${e.message}")
            session.disconnectReason = e.message
        } finally {
            session.duration = System.currentTimeMillis() - session.startTime
            repository.disconnect()
            android.util.Log.i("DiagnosticViewModel", "=== SESSION ${session.id} END (Status: ${session.status}) ===")
            delay(3000) // Cooldown 3s
        }
    }

    private fun finishDiagnostic() {
        val run = currentRun ?: return
        run.isFinished = true
        _step.value = DiagnosticStep.GeneratingReport
        
        viewModelScope.launch {
            delay(1000)
            val report = buildConclusion(run)
            _step.value = DiagnosticStep.Completed(report)
        }
    }

    private fun buildConclusion(run: DiagnosticRun): ConclusionReport {
        val completed = java.util.ArrayList<ProbeSession>()
        val totalSessions = run.sessions.size
        var ci = 0
        while (ci < totalSessions) {
            val s = run.sessions.get(ci)
            if (s.status == SessionStatus.COMPLETED || s.status == SessionStatus.DISCONNECTED_AFTER_WRITE) {
                completed.add(s)
            }
            ci++
        }
        
        val builder = java.lang.StringBuilder()
        builder.append("MeterProbe Diagnostic Conclusion:\n")
        builder.append("- " + completed.size + " of " + run.sessions.size + " probe sessions provided usable data.\n")
        
        var anyNotif = false
        var ni = 0
        while (ni < completed.size) {
            val s = completed.get(ni)
            if (s.notificationsReceived.size > 0) {
                anyNotif = true
                break
            }
            ni++
        }
        
        if (anyNotif) {
            builder.append("- Payload delivery triggered asynchronous notifications, indicating an active command path.\n")
        } else {
            builder.append("- No tested probe caused immediate notifications.\n")
        }

        var stateChanges = false
        var sci = 0
        while (sci < completed.size) {
            val s = completed.get(sci)
            if (s.baselineSnapshot.size > 0 && s.postWriteSnapshot.size > 0 && s.baselineSnapshot.size == s.postWriteSnapshot.size) {
                var sj = 0
                while (sj < s.baselineSnapshot.size) {
                    if (s.baselineSnapshot.get(sj).valueHex != s.postWriteSnapshot.get(sj).valueHex) {
                        stateChanges = true
                        break
                    }
                    sj++
                }
            }
            if (stateChanges) break
            sci++
        }
        
        if (stateChanges) {
            builder.append("- Observable state changes detected in proprietary status registers after writes.\n")
        } else {
            builder.append("- Readable proprietary values are stable low-level fields and do not yet represent confirmed remaining energy.\n")
        }

        builder.append("- Short probe sessions succeeded, but no tested payload produced a confirmed energy/balance response.\n")
        builder.append("- The meter likely uses a proprietary framed protocol and/or handshake.\n")
        builder.append("- Recommendation: Further analysis of framed notification structures is required.")

        return ConclusionReport(
            startTime = if (run.sessions.size > 0) run.sessions.get(0).startTime else 0,
            endTime = System.currentTimeMillis(),
            deviceAddress = run.deviceAddress,
            sessions = run.sessions,
            finalConclusion = builder.toString()
        )
    }

    class Factory(private val repository: BleRepository) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DiagnosticViewModel(repository) as T
        }
    }
}
