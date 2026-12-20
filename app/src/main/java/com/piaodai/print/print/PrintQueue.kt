package com.piaodai.print.print

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.piaodai.print.data.AppPrefs
import com.piaodai.print.data.HistoryRepository
import com.piaodai.print.layout.LayoutEngine
import com.piaodai.print.model.BannerDocument
import com.piaodai.print.ui.AndroidGlyphMeasurer
import com.piaodai.print.ui.BannerRenderer
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Process-wide serial print queue.
 *
 * One daemon worker executes jobs in FIFO order, so two jobs can never write to the SPP
 * socket concurrently.  Every state transition is broadcast through listeners; the UI and
 * the foreground keep-alive service both consume the same immutable snapshots.
 */
class PrintQueue private constructor(context: Context) {

    fun interface QueueListener {
        fun onQueueChanged(records: List<PrintRecord>)
    }

    private val appContext = context.applicationContext
    private val prefs = AppPrefs(appContext)
    private val history = HistoryRepository(appContext)
    private val manager = BluetoothPrinterManager(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "piaodai-print-queue").apply { isDaemon = true }
    }

    private val lock = Any()
    private val records = ArrayList<PrintRecord>()
    private val listeners = CopyOnWriteArrayList<QueueListener>()
    private val cancelRequested = ConcurrentHashMap.newKeySet<String>()
    private val idCounter = AtomicLong(0)
    private val rendererEngine = LayoutEngine(AndroidGlyphMeasurer())

    @Volatile
    private var activeId: String? = null

    private fun settings(): PrintSettings = PrintSettings(
        retries = prefs.printRetries(),
        connectTimeoutMs = prefs.connectTimeoutMs(),
        writeTimeoutMs = prefs.writeTimeoutMs(),
        releaseDelayMs = prefs.releaseDelayMs(),
        drainPauseMs = prefs.drainPauseMs()
    )

    fun addListener(listener: QueueListener) {
        listeners.addIfAbsent(listener)
        val snap = snapshot()
        if (Looper.myLooper() == Looper.getMainLooper()) listener.onQueueChanged(snap)
        else mainHandler.post { listener.onQueueChanged(snap) }
    }

    fun removeListener(listener: QueueListener) {
        listeners.remove(listener)
    }

    fun snapshot(): List<PrintRecord> = synchronized(lock) { records.toList() }

    private fun getRecord(id: String): PrintRecord? = synchronized(lock) {
        records.firstOrNull { it.id == id }
    }

    fun hasWork(): Boolean = synchronized(lock) {
        records.any { !it.status.isTerminal }
    }

    fun enqueue(spec: PrintJobSpec): PrintRecord {
        val now = System.currentTimeMillis()
        val id = "PD$now-${idCounter.incrementAndGet()}"
        val record = PrintRecord(
            id = id,
            spec = spec,
            status = PrintStatus.PENDING,
            message = "等待打印",
            createdAt = now
        )
        synchronized(lock) {
            records.add(0, record)
            trimFinishedLocked()
        }
        if (!spec.testOnly && spec.deviceMac != VirtualPrinter.MAC) {
            PrintKeepAliveService.start(appContext)
        }
        notifyListeners()
        executor.submit { process(id) }
        return record
    }

    fun enqueueCurrentDocument(document: BannerDocument, copies: Int = document.copies): PrintRecord? {
        val mac = prefs.printerMac() ?: return null
        val name = prefs.printerName() ?: mac
        val cleanCopies = copies.coerceIn(1, 50)
        val spec = PrintJobSpec(
            title = document.name,
            document = document.copy(copies = cleanCopies),
            protocolId = prefs.protocolId(),
            deviceName = name,
            deviceMac = mac,
            copies = cleanCopies,
            testOnly = false
        )
        return enqueue(spec)
    }

    /** Queues a connect-only test on the same serial worker so it cannot collide with a job. */
    fun enqueueConnectionTest(): PrintRecord? {
        val mac = prefs.printerMac() ?: return null
        val name = prefs.printerName() ?: mac
        val doc = prefs.loadWorkingDocument() ?: BannerDocument.blank()
        val spec = PrintJobSpec(
            title = "连接测试",
            document = doc,
            protocolId = prefs.protocolId(),
            deviceName = name,
            deviceMac = mac,
            copies = 1,
            testOnly = true
        )
        return enqueue(spec)
    }

    /**
     * Re-runs a finished job with the same immutable spec.  Failed/cancelled jobs and
     * completed jobs can all be reprinted; partial data from a failed run is not reused.
     */
    fun retry(id: String): PrintRecord? {
        val old = getRecord(id) ?: return null
        if (!old.status.isTerminal) return null
        if (old.spec.testOnly) return null
        return enqueue(old.spec)
    }

    fun cancel(id: String): Boolean {
        var becameActiveCancel = false
        var changed = false
        synchronized(lock) {
            val idx = records.indexOfFirst { it.id == id }
            if (idx < 0) return false
            val rec = records[idx]
            if (rec.status.isTerminal) return false
            changed = true
            if (rec.status == PrintStatus.PENDING) {
                cancelRequested.add(id)
                records[idx] = rec.copy(
                    status = PrintStatus.CANCELLED,
                    message = "已取消",
                    cancelled = true,
                    finishedAt = System.currentTimeMillis()
                )
            } else {
                cancelRequested.add(id)
                records[idx] = rec.copy(message = "正在取消，请稍候…", cancelled = true)
                becameActiveCancel = true
            }
        }
        if (becameActiveCancel) manager.abortActive()
        if (changed) notifyListeners()
        return true
    }

    fun clearFinished(): Int {
        val removed: Int
        synchronized(lock) {
            val before = records.size
            records.removeAll { it.status.isTerminal }
            removed = before - records.size
        }
        if (removed > 0) notifyListeners()
        return removed
    }

    private fun trimFinishedLocked() {
        while (records.size > MAX_RECORDS) {
            val lastFinished = records.indexOfLast { it.status.isTerminal }
            if (lastFinished < 0) break
            records.removeAt(lastFinished)
        }
    }

    private fun notifyListeners() {
        val snap = snapshot()
        mainHandler.post {
            for (listener in listeners) {
                try {
                    listener.onQueueChanged(snap)
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun updateRecord(id: String, transform: (PrintRecord) -> PrintRecord): PrintRecord? {
        var updated: PrintRecord? = null
        synchronized(lock) {
            val idx = records.indexOfFirst { it.id == id }
            if (idx < 0) return null
            val current = records[idx]
            if (current.status.isTerminal) return current
            val next = transform(current)
            records[idx] = next
            updated = next
        }
        notifyListeners()
        return updated
    }

    private fun isCancelled(id: String): Boolean = cancelRequested.contains(id)

    private fun process(id: String) {
        val initial = getRecord(id) ?: return
        if (initial.status != PrintStatus.PENDING) return
        activeId = id
        // Drop any stale local link before a job even starts preparing.
        manager.abortActive()
        try {
            if (isCancelled(id)) throw PrintCancelledException()
            val settings = settings()
            if (initial.spec.testOnly) {
                runConnectionTest(id, settings)
                return
            }

            updateRecord(id) {
                it.copy(status = PrintStatus.PREPARING, message = "正在按结构化排版生成打印数据", progress = 1, startedAt = System.currentTimeMillis())
            }
            val payloads = preparePayloads(id, initial.spec)
            if (isCancelled(id)) throw PrintCancelledException()
            updateRecord(id) {
                it.copy(
                    status = PrintStatus.CONNECTING,
                    message = if (initial.spec.deviceMac == VirtualPrinter.MAC) "演示打印机：准备发送" else "正在释放旧连接并新建连接",
                    progress = 22
                )
            }

            if (initial.spec.deviceMac == VirtualPrinter.MAC) {
                runVirtual(id, payloads)
                finishDone(
                    id,
                    "演示打印完成，数据已写入应用专属目录；未使用蓝牙。",
                    "演示打印完成"
                )
            } else {
                runRealJob(id, initial.spec, payloads, settings)
                finishDone(
                    id,
                    "已发送并立即释放打印机连接；打印机可能仍在出纸，请稍候。",
                    "打印完成"
                )
            }
        } catch (e: PrintCancelledException) {
            finishCancelled(id)
        } catch (e: Throwable) {
            finishFailed(id, friendlyError(e))
        } finally {
            cancelRequested.remove(id)
            if (activeId == id) activeId = null
            notifyListeners()
        }
    }

    private fun runConnectionTest(id: String, settings: PrintSettings) {
        val rec = getRecord(id) ?: return
        updateRecord(id) {
            it.copy(status = PrintStatus.PREPARING, message = "准备测试打印机连接", progress = 3, startedAt = System.currentTimeMillis())
        }
        if (isCancelled(id)) throw PrintCancelledException()
        if (rec.spec.deviceMac == VirtualPrinter.MAC) {
            updateRecord(id) {
                it.copy(status = PrintStatus.PRINTING, message = "演示打印机连接成功（不涉及蓝牙）", progress = 60)
            }
            Thread.sleep(350)
            finishDone(id, "演示打印机连接成功，已断开。", "连接测试", addHistory = false)
            return
        }
        updateRecord(id) {
            it.copy(status = PrintStatus.CONNECTING, message = "正在测试打印机连接（仅连接，不打印）", progress = 10)
        }
        manager.testConnection(
            mac = rec.spec.deviceMac,
            settings = settings,
            shouldCancel = { isCancelled(id) },
            onState = { status, message -> updateIfActive(id, status, message, progress = null) }
        )
        updateRecord(id) {
            it.copy(status = PrintStatus.DRAINING, message = "连接成功，已断开并释放打印机", progress = 98)
        }
        finishDone(id, "连接成功，已立即断开并释放打印机。", "连接测试", addHistory = false)
    }

    private fun preparePayloads(id: String, spec: PrintJobSpec): List<ByteArray> {
        val doc = spec.document.normalized().copy(copies = 1)
        val layout = rendererEngine.layout(doc)
        if (layout.left.hasError) throw PrintPreparationException("左联排版失败：${layout.left.diagnostics.error}")
        if (layout.right.hasError) throw PrintPreparationException("右联排版失败：${layout.right.diagnostics.error}")
        val protocol = ProtocolRegistry.byId(spec.protocolId)
        val context = PrintContext(
            widthMm = doc.widthMm,
            heightMm = doc.heightMm,
            widthPx = layout.left.widthPx.toInt(),
            heightPx = layout.left.heightPx.toInt(),
            dpi = doc.dpi,
            copies = 1
        )

        fun renderSide(plan: com.piaodai.print.layout.StripPlan): ByteArray {
            if (isCancelled(id)) throw PrintCancelledException()
            val bitmap = try {
                BannerRenderer.renderStripBitmap(plan, doc)
            } catch (e: OutOfMemoryError) {
                throw PrintPreparationException("内存不足，无法生成 ${doc.widthMm.toInt()}×${doc.heightMm.toInt()} mm 打印位图")
            }
            try {
                val raster = BitmapRasterizer.pack(bitmap)
                return protocol.encode(raster, context)
            } finally {
                bitmap.recycle()
            }
        }

        val left = renderSide(layout.left)
        if (isCancelled(id)) throw PrintCancelledException()
        val right = renderSide(layout.right)

        val copies = spec.copies.coerceIn(1, 50)
        val payloads = ArrayList<ByteArray>(copies * 2)
        repeat(copies) {
            payloads.add(left)
            payloads.add(right)
        }
        return payloads
    }

    private fun runRealJob(
        id: String,
        spec: PrintJobSpec,
        payloads: List<ByteArray>,
        settings: PrintSettings
    ) {
        // Total wire bytes per strip can be large; progress is spread over the range 25..95.
        updateRecord(id) {
            it.copy(status = PrintStatus.CONNECTING, message = "正在连接打印机…", progress = 24)
        }
        val protocol = ProtocolRegistry.byId(spec.protocolId)
        manager.sendJob(
            mac = spec.deviceMac,
            payloads = payloads,
            settings = settings,
            handshake = protocol.handshake,
            handshakeDelayMs = protocol.handshakeDelayMs,
            shouldCancel = { isCancelled(id) },
            onState = { status, message ->
                val progress = when (status) {
                    PrintStatus.CONNECTING -> 24
                    PrintStatus.PRINTING -> 25
                    PrintStatus.DRAINING -> 97
                    else -> null
                }
                updateIfActive(id, status, message, progress)
            },
            onProgress = { sent, total, stripIndex, stripCount ->
                if (!isCancelled(id)) {
                    val percent = 25 + ((sent.toDouble() / total.coerceAtLeast(1L)) * 70.0).toInt().coerceIn(0, 70)
                    updateProgress(id, percent, "正在发送第 ${stripIndex + 1}/$stripCount 联…")
                }
            }
        )
        updateRecord(id) {
            it.copy(status = PrintStatus.DRAINING, message = "已断开连接，正在完成收尾", progress = 99)
        }
    }

    private fun runVirtual(id: String, payloads: List<ByteArray>) {
        val baseDir = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "demo_print")
        try {
            baseDir.mkdirs()
        } catch (_: Throwable) {
        }
        val totalSteps = 12
        for ((index, bytes) in payloads.withIndex()) {
            val side = if (index % 2 == 0) "left" else "right"
            for (step in 1..3) {
                if (isCancelled(id)) throw PrintCancelledException()
                Thread.sleep(70)
                val percent = 25 + (((index * 3 + step).toDouble() / totalSteps) * 70.0).toInt().coerceIn(0, 70)
                updateProgress(id, percent, "演示打印机：正在发送第 ${index + 1}/${payloads.size} 联（$side）")
            }
            try {
                File(baseDir, "${id}_${index + 1}_$side.bin").writeBytes(bytes)
            } catch (_: Throwable) {
                // Demo output is a convenience only; the simulated print still succeeds.
            }
        }
        updateRecord(id) {
            it.copy(status = PrintStatus.DRAINING, message = "演示打印机：正在释放连接", progress = 97)
        }
        Thread.sleep(200)
    }

    private fun updateIfActive(id: String, status: PrintStatus, message: String, progress: Int?) {
        if (isCancelled(id)) return
        updateRecord(id) { current ->
            if (current.status.isTerminal) current
            else current.copy(
                status = status,
                message = message,
                progress = progress ?: current.progress,
                startedAt = current.startedAt ?: System.currentTimeMillis()
            )
        }
    }

    private fun updateProgress(id: String, percent: Int, message: String) {
        val clamped = percent.coerceIn(0, 99)
        updateRecord(id) { current ->
            if (current.status.isTerminal) current
            else if (clamped == current.progress && message == current.message) current
            else current.copy(
                status = PrintStatus.PRINTING,
                progress = clamped,
                message = message
            )
        }
    }

    private fun finishDone(id: String, message: String, historyAction: String, addHistory: Boolean = true) {
        var stored: PrintRecord? = null
        synchronized(lock) {
            val idx = records.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val rec = records[idx]
                val done = rec.copy(
                    status = PrintStatus.DONE,
                    message = message,
                    progress = 100,
                    completedStrips = rec.totalStrips,
                    finishedAt = System.currentTimeMillis(),
                    cancelled = false
                )
                records[idx] = done
                stored = done
            }
        }
        notifyListeners()
        val rec = stored
        if (addHistory && rec != null) {
            try {
                history.add(
                    historyAction,
                    "${rec.spec.deviceName} · ${rec.protocolLabel} · ${rec.spec.copies} 份",
                    rec.spec.document
                )
            } catch (_: Throwable) {
            }
        }
        if (!addHistory) return
        // A finished record may reveal that the queue is now idle; the keep-alive service
        // listens to the same notification and stops itself.
    }

    private fun finishFailed(id: String, message: String) {
        var stored: PrintRecord? = null
        synchronized(lock) {
            val idx = records.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val rec = records[idx]
                val failed = rec.copy(
                    status = PrintStatus.FAILED,
                    message = message,
                    finishedAt = System.currentTimeMillis()
                )
                records[idx] = failed
                stored = failed
            }
        }
        notifyListeners()
        val rec = stored
        if (rec != null && !rec.spec.testOnly) {
            try {
                history.add("打印失败", message.take(160), rec.spec.document)
            } catch (_: Throwable) {
            }
        }
    }

    private fun finishCancelled(id: String) {
        updateRecord(id) {
            it.copy(
                status = PrintStatus.CANCELLED,
                message = "已取消",
                finishedAt = System.currentTimeMillis(),
                cancelled = true
            )
        }
        notifyListeners()
    }

    private fun friendlyError(e: Throwable): String = when (e) {
        is PrintPreparationException -> e.message ?: "排版失败，无法生成打印数据"
        is PrinterException -> e.message ?: "打印失败"
        is SecurityException -> "缺少蓝牙权限。请在系统设置中授予本应用“附近的设备”权限后重试。"
        is OutOfMemoryError -> "内存不足，无法生成打印位图"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "打印失败，请重试"
    }

    companion object {
        const val MAX_RECORDS = 100

        @Volatile
        private var instance: PrintQueue? = null

        /**
         * Process-wide singleton.  Construct with the application context only; the
         * foreground service and UI share the same queue and serial worker.
         */
        fun get(context: Context): PrintQueue {
            return instance ?: synchronized(this) {
                instance ?: PrintQueue(context.applicationContext).also { instance = it }
            }
        }
    }
}
