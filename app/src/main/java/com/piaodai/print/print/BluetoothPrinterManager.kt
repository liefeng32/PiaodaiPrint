package com.piaodai.print.print

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Owns exactly one SPP RFCOMM socket.  Every job is wrapped by a fresh connect/disconnect
 * cycle: any stale local connection is closed, the socket is rebuilt, and it is closed in
 * a finally block when data has been sent.  Android cannot forcibly cut another phone's
 * ACL link, so foreign-device contention is handled with bounded retries plus release of
 * our own link; the UI explains this explicitly.
 */
class BluetoothPrinterManager(context: Context) {

    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(BluetoothManager::class.java))?.adapter

    private val lock = Any()

    @Volatile
    private var activeSocket: BluetoothSocket? = null

    fun hasAdapter(): Boolean = adapter != null

    @SuppressLint("MissingPermission")
    fun isEnabled(): Boolean = try {
        adapter?.isEnabled == true
    } catch (_: Throwable) {
        false
    }

    /**
     * Closes the active socket.  Called by the UI's cancel action to unblock a connect()
     * or write() running on the queue thread.
     */
    fun abortActive() {
        val toClose: BluetoothSocket?
        synchronized(lock) {
            toClose = activeSocket
            activeSocket = null
        }
        closeQuietly(toClose)
    }

    private fun setActive(socket: BluetoothSocket?) {
        synchronized(lock) { activeSocket = socket }
    }

    private fun closeActiveSocket() {
        val toClose: BluetoothSocket?
        synchronized(lock) {
            toClose = activeSocket
            activeSocket = null
        }
        closeQuietly(toClose)
    }

    private fun closeQuietly(socket: BluetoothSocket?) {
        if (socket == null) return
        try {
            socket.close()
        } catch (_: Throwable) {
        }
    }

    /**
     * Removes any old local connection before a new job.  We also cancel discovery, which
     * slows RFCOMM connects on many phones.  A small configurable delay lets the printer
     * firmware drop the old link before our new connection request arrives.
     */
    private fun prepareFreshLink(settings: PrintSettings, shouldCancel: () -> Boolean) {
        closeActiveSocket()
        try {
            adapter?.cancelDiscovery()
        } catch (_: SecurityException) {
        } catch (_: Throwable) {
        }
        if (settings.releaseDelayMs > 0) sleepInterruptible(settings.releaseDelayMs.toLong(), shouldCancel)
    }

    @SuppressLint("MissingPermission")
    fun sendJob(
        mac: String,
        payloads: List<ByteArray>,
        settings: PrintSettings,
        shouldCancel: () -> Boolean,
        onState: (PrintStatus, String) -> Unit,
        onProgress: (sentBytes: Long, totalBytes: Long, stripIndex: Int, stripCount: Int) -> Unit,
        handshake: ByteArray = ByteArray(0),
        handshakeDelayMs: Long = 0L
    ) {
        prepareFreshLink(settings, shouldCancel)
        try {
            var socket = connectWithRetries(mac, settings, shouldCancel, onState)
            if (shouldCancel()) throw PrintCancelledException()
            onState(PrintStatus.CONNECTING, "连接成功，正在准备发送")
            val output = try {
                socket.outputStream
            } catch (e: Throwable) {
                if (shouldCancel()) throw PrintCancelledException() else throw e
            }
            if (handshake.isNotEmpty()) {
                onState(PrintStatus.PRINTING, "正在选择打印机蓝牙接口…")
                writeAll(socket, handshake, settings.writeTimeoutMs, shouldCancel) {}
                try {
                    output.flush()
                } catch (e: Throwable) {
                    if (shouldCancel()) throw PrintCancelledException() else throw e
                }
                if (handshakeDelayMs > 0) Thread.sleep(handshakeDelayMs)
            }
            val total = payloads.sumOf { it.size.toLong() }.coerceAtLeast(1L)
            var sent = 0L
            payloads.forEachIndexed { index, bytes ->
                if (shouldCancel()) throw PrintCancelledException()
                val side = if (index % 2 == 0) "左联" else "右联"
                val copy = index / 2 + 1
                onState(PrintStatus.PRINTING, "正在发送第 ${index + 1}/${payloads.size} 联（第 $copy 份 · $side）")
                writeAll(socket, bytes, settings.writeTimeoutMs, shouldCancel) { chunk ->
                    sent += chunk
                    onProgress(sent, total, index, payloads.size)
                }
                try {
                    output.flush()
                } catch (e: Throwable) {
                    if (shouldCancel()) throw PrintCancelledException() else throw e
                }
            }
            onState(PrintStatus.PRINTING, "数据已写入，等待蓝牙缓存清空")
            Thread.sleep(settings.drainPauseMs.toLong().coerceAtLeast(0L))
            onState(PrintStatus.DRAINING, "正在断开连接并释放打印机")
        } finally {
            closeActiveSocket()
        }
    }

    /** Opens and closes a fresh SPP link without sending any print data. */
    fun testConnection(
        mac: String,
        settings: PrintSettings,
        shouldCancel: () -> Boolean,
        onState: (PrintStatus, String) -> Unit
    ) {
        prepareFreshLink(settings, shouldCancel)
        try {
            connectWithRetries(mac, settings, shouldCancel, onState)
            onState(PrintStatus.DRAINING, "连接成功，正在断开并释放打印机")
            Thread.sleep(min(settings.drainPauseMs, 250).toLong().coerceAtLeast(0L))
        } finally {
            closeActiveSocket()
        }
    }

    private fun connectWithRetries(
        mac: String,
        settings: PrintSettings,
        shouldCancel: () -> Boolean,
        onState: (PrintStatus, String) -> Unit
    ): BluetoothSocket {
        val bt = adapter ?: throw PrinterException("本机没有可用的蓝牙适配器")
        if (!isEnabled()) throw PrinterException("蓝牙未开启，请先打开蓝牙")
        val device: BluetoothDevice = try {
            bt.getRemoteDevice(mac)
        } catch (e: IllegalArgumentException) {
            throw PrinterException("打印机地址无效", e)
        }
        try {
            if (device.bondState != BluetoothDevice.BOND_BONDED) {
                throw PrinterException("打印机尚未与本机配对，请先在“蓝牙打印机”中完成配对")
            }
        } catch (e: SecurityException) {
            throw e
        }

        val attempts = settings.retries.coerceIn(1, 6)
        var lastError: Throwable? = null
        for (attempt in 1..attempts) {
            if (shouldCancel()) throw PrintCancelledException()
            onState(
                PrintStatus.CONNECTING,
                if (attempt == 1) "正在建立新的 SPP 连接…"
                else "正在重试连接（第 $attempt/$attempts 次），请确认其他手机没有占用打印机…"
            )
            closeActiveSocket()
            try {
                return connectOneStrategy(bt, device, settings.connectTimeoutMs, shouldCancel)
            } catch (e: PrintCancelledException) {
                throw e
            } catch (e: SecurityException) {
                closeActiveSocket()
                throw e
            } catch (e: Throwable) {
                lastError = e
                closeActiveSocket()
                if (attempt < attempts) {
                    // Back off, giving a previous phone (or the printer firmware) time to release.
                    val backoffMs = 500L * attempt
                    onState(
                        PrintStatus.CONNECTING,
                        "连接未成功，${backoffMs} 毫秒后重试（第 $attempt/$attempts 次）…"
                    )
                    sleepInterruptible(backoffMs, shouldCancel)
                }
            }
        }
        val hint = when (lastError) {
            is SocketTimeoutException -> "连接超时。请确认打印机已开机、在蓝牙范围内，且没有被其他手机占用。"
            else -> "请确认打印机已开机、距离合适、已在系统蓝牙中配对，并让其他手机先退出打印界面。"
        }
        val detail = lastError?.message?.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
        throw PrinterException("新建打印机连接失败（已尝试 $attempts 次）。$hint$detail", lastError)
    }

    /**
     * Some SPP devices accept the standard secure UUID, some only the insecure variant, and
     * a few only channel 1.  Try secure first, then insecure, then the legacy channel-1
     * factory via reflection (may be blocked by modern hidden-API policy).
     */
    @SuppressLint("MissingPermission")
    private fun connectOneStrategy(
        adapter: BluetoothAdapter,
        device: BluetoothDevice,
        timeoutMs: Int,
        shouldCancel: () -> Boolean
    ): BluetoothSocket {
        var lastError: Throwable? = null
        val strategies: List<Pair<String, () -> BluetoothSocket>> = listOf(
            "secure" to { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            "insecure" to { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            "channel1" to { createChannelOneSocket(device) }
        )
        for ((name, factory) in strategies) {
            if (shouldCancel()) throw PrintCancelledException()
            val socket: BluetoothSocket = try {
                factory()
            } catch (e: SecurityException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
                continue
            }
            setActive(socket)
            try {
                adapter.cancelDiscovery()
            } catch (_: Throwable) {
            }
            var connectError: Throwable? = null
            val latch = CountDownLatch(1)
            val connector = Thread({
                try {
                    socket.connect()
                } catch (e: Throwable) {
                    connectError = e
                } finally {
                    latch.countDown()
                }
            }, "piaodai-spp-connect-$name").apply {
                isDaemon = true
                start()
            }
            val finished = try {
                latch.await(timeoutMs.toLong().coerceAtLeast(1000L), TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
            if (!finished) {
                closeActiveOr(socket)
                if (shouldCancel()) throw PrintCancelledException()
                lastError = SocketTimeoutException("连接超时（${timeoutMs / 1000} 秒）")
                if (connector.isAlive) connector.interrupt()
                // A timeout is almost always a busy/absent printer or a link held by another
                // phone.  Do not burn two more timeout windows on fallback RFCOMM modes;
                // let the outer retry loop wait and try a fresh secure connection.
                break
            }
            if (shouldCancel()) {
                closeActiveOr(socket)
                throw PrintCancelledException()
            }
            val err = connectError
            if (err == null && socket.isConnected) {
                return socket
            }
            closeActiveOr(socket)
            lastError = err ?: IOException("连接未建立")
        }
        throw lastError ?: IOException("无法建立 SPP 连接")
    }

    @Suppress("DEPRECATION")
    private fun createChannelOneSocket(device: BluetoothDevice): BluetoothSocket {
        val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        return method.invoke(device, 1) as BluetoothSocket
    }

    private fun closeActiveOr(socket: BluetoothSocket) {
        synchronized(lock) {
            if (activeSocket === socket) activeSocket = null
        }
        closeQuietly(socket)
    }

    private fun writeAll(
        socket: BluetoothSocket,
        data: ByteArray,
        timeoutMs: Int,
        shouldCancel: () -> Boolean,
        onChunk: (Int) -> Unit
    ) {
        if (data.isEmpty()) return
        val timedOut = AtomicBoolean(false)
        val finished = CountDownLatch(1)
        // Watchdog: closing the socket unblocks OutputStream.write on Android's RFCOMM stack.
        val watchdog = Thread({
            try {
                if (!finished.await(timeoutMs.toLong().coerceAtLeast(1000L), TimeUnit.MILLISECONDS)) {
                    timedOut.set(true)
                    synchronized(lock) {
                        if (activeSocket === socket) activeSocket = null
                    }
                    closeQuietly(socket)
                }
            } catch (_: InterruptedException) {
            }
        }, "piaodai-print-watchdog").apply {
            isDaemon = true
            start()
        }
        try {
            val output = socket.outputStream
            var written = 0
            while (written < data.size) {
                if (shouldCancel()) throw PrintCancelledException()
                if (timedOut.get()) throw SocketTimeoutException("打印数据发送超时")
                val n = min(4096, data.size - written)
                output.write(data, written, n)
                written += n
                onChunk(n)
            }
        } catch (e: Throwable) {
            if (shouldCancel()) throw PrintCancelledException()
            if (timedOut.get() || e is SocketTimeoutException) {
                throw PrinterException("打印数据发送超时，连接已断开。请检查打印机是否被占用或纸张是否卡住后重试。", e)
            }
            throw e
        } finally {
            finished.countDown()
            watchdog.interrupt()
        }
    }

    private fun sleepInterruptible(millis: Long, shouldCancel: () -> Boolean) {
        var remaining = millis
        while (remaining > 0) {
            if (shouldCancel()) throw PrintCancelledException()
            val slice = min(remaining, 50L)
            try {
                Thread.sleep(slice)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw PrinterException("打印线程被中断", e)
            }
            remaining -= slice
        }
        if (shouldCancel()) throw PrintCancelledException()
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
