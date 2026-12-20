package com.piaodai.print.ui

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.piaodai.print.print.PrintSettings
import com.piaodai.print.print.ProtocolRegistry
import com.piaodai.print.print.VirtualPrinter
import com.piaodai.print.util.BluetoothPermissions

private fun Intent.bluetoothDeviceExtra(): BluetoothDevice? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
    }
}

@Composable
private fun DeviceRow(
    name: String,
    mac: String,
    selected: Boolean,
    trailing: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(4.dp),
        color = if (selected) Color(0xFFF2ECE0) else Panel,
        border = BorderStroke(1.dp, if (selected) Ink else OutlineSoft.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UiIconView(icon = UiIcon.BLUETOOTH, color = if (selected) Ink else AccentCyanDeep, modifier = Modifier.size(22.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = mac,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkFaint
                )
            }
            if (selected) {
                StatusPill("当前", foreground = AccentCyanDeep, background = Color(0xFFD6F1EF))
            } else if (trailing.isNotBlank()) {
                Text(
                    text = trailing,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun PrintSettingsDialog(
    viewModel: PiaodaiViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val current = remember { viewModel.currentPrintSettings() }
    var retriesText by remember { mutableStateOf(current.retries.toString()) }
    var connectText by remember { mutableStateOf((current.connectTimeoutMs / 1000).toString()) }
    var writeText by remember { mutableStateOf((current.writeTimeoutMs / 1000).toString()) }
    var releaseText by remember { mutableStateOf(current.releaseDelayMs.toString()) }
    val retries = retriesText.toIntOrNull()
    val connect = connectText.toIntOrNull()
    val write = writeText.toIntOrNull()
    val release = releaseText.toIntOrNull()
    val valid = retries != null && retries in 1..6 &&
        connect != null && connect in 3..60 &&
        write != null && write in 10..600 &&
        release != null && release in 0..5000

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("打印稳定性设置", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "修改后对之后新加入队列的任务生效，正在发送的任务不受影响。连接与发送均由看门狗关闭 socket 解除阻塞，避免异常时一直占用打印机。",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                DialogField(
                    retriesText,
                    { retriesText = it.filter { ch -> ch.isDigit() }.take(1) },
                    "连接重试次数（1–6）",
                    maxLength = 1,
                    keyboardType = KeyboardType.Number,
                    supportingText = "每次重试前都会重新建立新连接"
                )
                DialogField(
                    connectText,
                    { connectText = it.filter { ch -> ch.isDigit() }.take(2) },
                    "连接超时（秒，3–60）",
                    maxLength = 2,
                    keyboardType = KeyboardType.Number
                )
                DialogField(
                    writeText,
                    { writeText = it.filter { ch -> ch.isDigit() }.take(3) },
                    "发送超时（秒，10–600）",
                    maxLength = 3,
                    keyboardType = KeyboardType.Number
                )
                DialogField(
                    releaseText,
                    { releaseText = it.filter { ch -> ch.isDigit() }.take(4) },
                    "释放等待（毫秒，0–5000）",
                    maxLength = 4,
                    keyboardType = KeyboardType.Number,
                    supportingText = "每次重连前等待旧链路与打印机固件释放的时间"
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "提示：多部手机共用同一台打印机时，真正决定能否连上的关键是“其他手机是否还占着链路”。本应用会在每个任务结束后立即断开，但无法替别的手机断开；遇到连接失败请让对方退出打印界面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    if (valid && retries != null && connect != null && write != null && release != null) {
                        viewModel.savePrintSettings(retries, connect * 1000, write * 1000, release)
                        Toast.makeText(context, "打印稳定性设置已保存", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
            ) {
                Text("保存", color = if (valid) Ink else InkFaint)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = InkSoft) }
        }
    )
}

@Composable
fun PrinterScreen(
    viewModel: PiaodaiViewModel,
    onTestConnection: () -> Unit
) {
    val context = LocalContext.current
    val adapter = remember {
        context.getSystemService(BluetoothManager::class.java)?.adapter
    }
    var hasConnect by remember { mutableStateOf(BluetoothPermissions.hasConnect(context)) }
    var hasScan by remember { mutableStateOf(BluetoothPermissions.hasScan(context)) }
    var btEnabled by remember { mutableStateOf(BluetoothPermissions.isBluetoothEnabled(context)) }
    var refreshTick by remember { mutableStateOf(0) }
    var bondedDevices by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var foundDevices by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var scanning by remember { mutableStateOf(false) }
    var bondingMac by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    val selectedMac = viewModel.printerMac
    val selectedName = viewModel.printerName

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun updateBonded() {
        bondedDevices = if (hasConnect && hasScan && btEnabled) {
            try {
                adapter?.bondedDevices
                    ?.map { device ->
                        val name = try {
                            device.name ?: "未命名设备"
                        } catch (_: SecurityException) {
                            "未命名设备"
                        }
                        name to device.address
                    }
                    ?.sortedBy { it.first }
                    ?: emptyList()
            } catch (_: Throwable) {
                emptyList()
            }
        } else {
            emptyList()
        }
    }

    fun refreshPermissions() {
        hasConnect = BluetoothPermissions.hasConnect(context)
        hasScan = BluetoothPermissions.hasScan(context)
        btEnabled = BluetoothPermissions.isBluetoothEnabled(context)
        refreshTick++
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissions()
    }
    val enableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshPermissions()
    }

    fun startScanNow() {
        val bt = adapter
        if (bt == null) {
            toast("本机没有可用的蓝牙适配器")
            return
        }
        try {
            bt.cancelDiscovery()
            foundDevices = emptyMap()
            scanning = bt.startDiscovery()
            if (!scanning) toast("无法开始搜索附近设备，请稍后重试")
        } catch (e: SecurityException) {
            scanning = false
            toast("缺少蓝牙搜索权限")
            refreshPermissions()
        } catch (e: Throwable) {
            scanning = false
            toast("搜索失败：${e.message ?: "未知错误"}")
        }
    }

    fun startScan() {
        if (!hasConnect || !hasScan) {
            val missing = BluetoothPermissions.missingForScan(context)
            if (missing.isNotEmpty()) {
                permissionLauncher.launch(missing.toTypedArray())
            } else {
                refreshPermissions()
            }
            return
        }
        if (!btEnabled) {
            try {
                enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            } catch (_: Throwable) {
                toast("无法打开系统蓝牙开关，请手动开启蓝牙")
            }
            return
        }
        startScanNow()
    }

    fun selectOrPair(name: String, mac: String) {
        if (mac.equals(selectedMac, ignoreCase = true)) return
        if (mac == VirtualPrinter.MAC) {
            viewModel.selectPrinter(VirtualPrinter.NAME, VirtualPrinter.MAC)
            toast("已选择演示打印机（不连接蓝牙）")
            return
        }
        if (!hasConnect) {
            val missing = BluetoothPermissions.missingForScan(context)
            if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
            return
        }
        val bt = adapter
        if (bt == null) {
            toast("本机没有可用的蓝牙适配器")
            return
        }
        val device = try {
            bt.getRemoteDevice(mac)
        } catch (e: Throwable) {
            toast("设备地址无效")
            return
        }
        val bondState = try {
            device.bondState
        } catch (e: SecurityException) {
            toast("缺少蓝牙权限")
            return
        }
        if (bondState == BluetoothDevice.BOND_BONDED) {
            viewModel.selectPrinter(name, mac)
            toast("已选择打印机：$name")
            return
        }
        if (bondingMac != null) {
            toast("请先在系统配对弹窗中完成当前配对")
            return
        }
        bondingMac = mac
        try {
            if (device.createBond()) {
                toast("正在配对 $name，请在系统弹窗中确认")
            } else {
                bondingMac = null
                toast("无法发起配对，请先在系统蓝牙设置里配对")
            }
        } catch (e: SecurityException) {
            bondingMac = null
            toast("缺少蓝牙配对权限")
        } catch (e: Throwable) {
            bondingMac = null
            toast("配对失败：${e.message ?: "未知错误"}")
        }
    }

    // Refresh bonded devices whenever permission/Bluetooth state changes.
    LaunchedEffect(hasConnect, hasScan, btEnabled, refreshTick) {
        updateBonded()
    }

    // Re-check permission and Bluetooth state after returning from system settings.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Discovery and pairing broadcasts are only registered while allowed to use them.
    DisposableEffect(hasConnect, hasScan, btEnabled) {
        if (!(hasConnect && hasScan && btEnabled)) {
            return@DisposableEffect onDispose { }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = intent.bluetoothDeviceExtra() ?: return
                        val name = try {
                            device.name ?: "未命名设备"
                        } catch (_: SecurityException) {
                            "未命名设备"
                        }
                        foundDevices = foundDevices + (device.address to name)
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        scanning = false
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val device = intent.bluetoothDeviceExtra() ?: return
                        val state = try {
                            device.bondState
                        } catch (_: SecurityException) {
                            return
                        }
                        if (state == BluetoothDevice.BOND_BONDED) {
                            updateBonded()
                            if (bondingMac == device.address) {
                                bondingMac = null
                                val name = try {
                                    device.name ?: "未命名设备"
                                } catch (_: SecurityException) {
                                    "未命名设备"
                                }
                                viewModel.selectPrinter(name, device.address)
                                toast("配对成功并已选择打印机：$name")
                            }
                        } else if (state == BluetoothDevice.BOND_NONE && bondingMac == device.address) {
                            bondingMac = null
                            toast("配对已取消或失败，可再点一次设备重试")
                        }
                    }
                }
            }
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (_: Throwable) {
        }
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Throwable) {
            }
            try {
                adapter?.cancelDiscovery()
            } catch (_: Throwable) {
            }
            scanning = false
        }
    }

    val adapterAvailable = adapter != null
    val permissionReady = hasConnect && hasScan
    val pairedMacs = bondedDevices.map { it.second }.toSet()
    val nearbyUnpaired = foundDevices.filterKeys { it !in pairedMacs }.toList().sortedBy { it.second }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(
            title = "蓝牙打印机",
            subtitle = "FD4022 兼容 · 80 × 1000 mm · SPP 经典蓝牙",
            onBack = { viewModel.goBack() }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PaperCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("当前打印机", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = when {
                                    selectedMac == null -> "未选择打印机"
                                    selectedMac == VirtualPrinter.MAC -> "演示打印机（不连接蓝牙）"
                                    else -> selectedName ?: selectedMac
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selectedMac == null) ErrorRed else Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selectedMac != null) {
                                Text(
                                    text = selectedMac,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkFaint
                                )
                            }
                        }
                        when {
                            selectedMac == null -> StatusPill("未选择", WarnAmber, WarnAmberSoft)
                            selectedMac == VirtualPrinter.MAC -> StatusPill("调试模式", AccentCyanDeep, Color(0xFFD6F1EF))
                            else -> StatusPill("已选择", OkGreen, OkGreenSoft)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (selectedMac != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InkButton(
                                text = "测试连接",
                                onClick = onTestConnection,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                            )
                            InkButton(
                                text = "清除选择",
                                onClick = {
                                    viewModel.clearPrinter()
                                    toast("已清除打印机选择")
                                },
                                filled = false,
                                danger = true,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (selectedMac == VirtualPrinter.MAC) {
                                "演示模式只走本机队列、生成进度并写出 .bin 数据，不访问蓝牙、不消耗纸张，适合验证界面与排版。"
                            } else {
                                "测试连接只建立并立即断开 SPP，不发送任何打印数据。"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            "请从下方已配对设备中选择，或使用“演示打印机”先走通队列和导出流程。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (!adapterAvailable) {
                PaperCard(Modifier.fillMaxWidth()) {
                    Text(
                        "本机没有可用的蓝牙适配器，无法连接实体打印机；仍可使用演示打印机预览排版与队列流程。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (!permissionReady && adapterAvailable) {
                PaperCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("需要蓝牙权限", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Android 12 及以上需要“附近的设备”权限（BLUETOOTH_CONNECT / BLUETOOTH_SCAN）才能列出、配对和连接打印机。Android 11 及以下会在搜索附近设备时请求定位权限。",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        InkButton(
                            text = "授予蓝牙权限",
                            onClick = {
                                val missing = BluetoothPermissions.missingForScan(context)
                                if (missing.isNotEmpty()) {
                                    permissionLauncher.launch(missing.toTypedArray())
                                } else {
                                    refreshPermissions()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "授权完成后，点击下方“搜索附近设备”即可开始扫描。",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                    }
                }
            }

            if (permissionReady && !btEnabled && adapterAvailable) {
                PaperCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("蓝牙未开启", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "请打开系统蓝牙后再搜索、配对或连接打印机。",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        InkButton(
                            text = "开启蓝牙",
                            onClick = {
                                try {
                                    enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                } catch (_: Throwable) {
                                    toast("无法打开系统蓝牙开关，请手动开启蓝牙")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            SectionHeading("已配对设备")
            when {
                !adapterAvailable -> PaperCard(Modifier.fillMaxWidth()) {
                    Text("无蓝牙适配器", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
                !permissionReady || !btEnabled -> PaperCard(Modifier.fillMaxWidth()) {
                    Text(
                        "授予蓝牙权限并打开蓝牙后，这里会列出手机中已配对的设备。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                bondedDevices.isEmpty() -> PaperCard(Modifier.fillMaxWidth()) {
                    Text(
                        "还没有已配对设备。请先在系统蓝牙设置中配对 FD4022，或点击下方“搜索附近设备”发现并配对。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                else -> bondedDevices.forEach { (name, mac) ->
                    DeviceRow(
                        name = name,
                        mac = mac,
                        selected = mac == selectedMac,
                        trailing = "点击选择",
                        onClick = { selectOrPair(name, mac) }
                    )
                }
            }

            InkButton(
                text = if (scanning) "正在搜索附近设备…" else "搜索附近设备",
                onClick = { startScan() },
                enabled = !scanning && adapterAvailable,
                filled = false,
                modifier = Modifier.fillMaxWidth()
            )
            if (scanning) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = AccentCyanDeep,
                    trackColor = Color(0xFFDCD6CA)
                )
                Text(
                    "搜索通常需要几秒。Android 11 及以下系统请同时确认系统定位服务已打开。",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
            }
            if (adapterAvailable && hasScan && !btEnabled) {
                Text(
                    "提示：蓝牙未开启时，点“搜索附近设备”会先请求打开蓝牙；开启后请再点一次搜索。",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
            }

            if (nearbyUnpaired.isNotEmpty()) {
                SectionHeading("附近设备")
                nearbyUnpaired.forEach { (mac, name) ->
                    DeviceRow(
                        name = name,
                        mac = mac,
                        selected = false,
                        trailing = if (bondingMac == mac) "正在配对…" else "点击配对",
                        onClick = { selectOrPair(name, mac) }
                    )
                }
            }

            SectionHeading("调试打印机")
            PaperCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("演示打印机（不连接蓝牙）", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "完整走通排版、队列、进度、重试与历史流程；数据只写入应用专属目录。",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (selectedMac == VirtualPrinter.MAC) {
                            StatusPill("当前", foreground = AccentCyanDeep, background = Color(0xFFD6F1EF))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    InkButton(
                        text = if (selectedMac == VirtualPrinter.MAC) "演示打印机已是当前打印机" else "使用演示打印机",
                        onClick = {
                            viewModel.selectPrinter(VirtualPrinter.NAME, VirtualPrinter.MAC)
                            toast("已选择演示打印机（不连接蓝牙）")
                        },
                        enabled = selectedMac != VirtualPrinter.MAC,
                        filled = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text(
                "提示：在执行真实打印前，建议先用演示打印机或“测试连接”确认当前固件与协议。",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted
            )

            SectionHeading("打印协议（可插拔）")
            ProtocolRegistry.all.forEach { protocol ->
                val selected = viewModel.protocolId == protocol.id
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { viewModel.setProtocol(protocol.id) },
                    shape = RoundedCornerShape(4.dp),
                    color = if (selected) Color(0xFFF2ECE0) else Panel,
                    border = BorderStroke(1.dp, if (selected) Ink else OutlineSoft.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RadioButton(selected = selected, onClick = { viewModel.setProtocol(protocol.id) })
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 5.dp, end = 6.dp)
                        ) {
                            Text(protocol.label, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(protocol.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Text(
                "协议只影响之后新加入队列的任务；已在队列中的任务保留加入时的协议。默认使用 FD4022 兼容图形路径（接口握手 + TSPL 风格页面命令 + GRAPHEX/TOPIX 压缩位图）；其余协议保留作实验备用。",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted
            )

            InkButton(
                text = "打印稳定性设置",
                onClick = { showSettings = true },
                filled = false,
                modifier = Modifier.fillMaxWidth()
            )

            PaperCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("多手机共用同一台打印机", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "本应用在每次任务前强制关闭自己持有的旧连接并重新建立 SPP，任务结束后立即断开；因此不会长期占用打印机。\n\n" +
                            "Android 不允许普通应用切断另一部手机的蓝牙链路。如果打印机仍被其他手机连接，新连接会在重试次数内等待；若最终失败，请让对方退出打印界面或关闭蓝牙后再重试。\n\n" +
                            "多份打印期间连接会保持到整个任务结束，避免每张都重新配对；结束后统一释放。",
                        style = MaterialTheme.typography.bodySmall,
                        lineHeight = 18.sp
                    )
                }
            }

            PaperCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    LabeledValue("打印机型号", "FD4022")
                    LabeledValue("飘带幅面", "80 × 1000 mm")
                    LabeledValue("打印分辨率", "203 dpi（640 × 8000）")
                    LabeledValue("SPP UUID", "00001101-0000-1000-8000-00805F9B34FB")
                    LabeledValue("当前协议", ProtocolRegistry.byId(viewModel.protocolId).label)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSettings) {
        PrintSettingsDialog(viewModel = viewModel, onDismiss = { showSettings = false })
    }
}
