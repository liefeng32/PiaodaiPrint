package com.piaodai.print.print

import com.piaodai.print.model.BannerDocument

enum class PrintStatus {
    PENDING, PREPARING, CONNECTING, PRINTING, DRAINING, DONE, FAILED, CANCELLED;

    val isTerminal: Boolean
        get() = this == DONE || this == FAILED || this == CANCELLED

    val isActive: Boolean
        get() = this == PREPARING || this == CONNECTING || this == PRINTING || this == DRAINING
}

/**
 * Immutable job request.  The document snapshot lives in history/retry data, so removing
 * a template later cannot corrupt a queued or failed job.
 */
data class PrintJobSpec(
    val title: String,
    val document: BannerDocument,
    val protocolId: String,
    val deviceName: String,
    val deviceMac: String,
    val copies: Int = document.copies.coerceIn(1, 50),
    val testOnly: Boolean = false
)

data class PrintRecord(
    val id: String,
    val spec: PrintJobSpec,
    val status: PrintStatus,
    val message: String,
    val progress: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val totalStrips: Int = if (spec.testOnly) 0 else spec.copies.coerceIn(1, 50) * 2,
    val completedStrips: Int = 0,
    val cancelled: Boolean = false
) {
    val protocolLabel: String get() = ProtocolRegistry.byId(spec.protocolId).label
}

/** Printing settings loaded once per job. */
data class PrintSettings(
    val retries: Int,
    val connectTimeoutMs: Int,
    val writeTimeoutMs: Int,
    val releaseDelayMs: Int,
    val drainPauseMs: Int
)

class PrinterException(message: String, cause: Throwable? = null) : Exception(message, cause)
class PrintCancelledException : Exception("已取消")
class PrintPreparationException(message: String) : Exception(message)

object VirtualPrinter {
    const val MAC = "DEMO"
    const val NAME = "演示打印机（不连接蓝牙）"
}
