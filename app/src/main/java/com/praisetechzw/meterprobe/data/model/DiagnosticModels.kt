package com.praisetechzw.meterprobe.data.model

import java.util.UUID

data class ProbeAttempt(
    val characteristicUuid: UUID,
    val payloadHex: String
)

enum class SessionStatus {
    IDLE,
    RUNNING,
    COMPLETED,
    DISCONNECTED_AFTER_WRITE,
    DISCONNECTED_BEFORE_WRITE,
    FAILED_TO_CONNECT,
    FAILED_TO_DISCOVER,
    FAILED_TO_SUBSCRIBE
}

data class SessionSnapshot(
    val charUuid: UUID,
    val valueHex: String
)

data class ProbeSession(
    val id: Int,
    val target: ProbeAttempt,
    var status: SessionStatus = SessionStatus.IDLE,
    var startTime: Long = 0,
    var duration: Long = 0,
    var servicesDiscovered: Boolean = false,
    var subscribeSuccess: Boolean = false,
    var writeSuccess: Boolean = false,
    var baselineSnapshot: List<SessionSnapshot> = java.util.ArrayList<SessionSnapshot>(),
    var postWriteSnapshot: List<SessionSnapshot> = java.util.ArrayList<SessionSnapshot>(),
    var notificationsReceived: List<String> = java.util.ArrayList<String>(),
    var disconnectReason: String? = null
)

data class DiagnosticRun(
    val deviceAddress: String,
    val sessions: List<ProbeSession>,
    var currentSessionIndex: Int = 0,
    var isStarted: Boolean = false,
    var isFinished: Boolean = false
)

data class ConclusionReport(
    val startTime: Long,
    val endTime: Long,
    val deviceAddress: String,
    val sessions: List<ProbeSession>,
    val finalConclusion: String,
    val mostPromisingUuid: UUID? = null
)

data class SelectedBleDevice(
    val name: String?,
    val address: String
)

sealed class DiagnosticStep {
    object Idle : DiagnosticStep()
    data class SessionRunning(val session: ProbeSession, val stage: String) : DiagnosticStep()
    data class SessionPaused(val lastSession: ProbeSession, val nextSessionIndex: Int) : DiagnosticStep()
    object GeneratingReport : DiagnosticStep()
    data class Completed(val report: ConclusionReport) : DiagnosticStep()
    data class Failed(val message: String) : DiagnosticStep()
}
