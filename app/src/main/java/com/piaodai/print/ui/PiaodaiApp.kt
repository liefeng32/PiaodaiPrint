package com.piaodai.print.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.piaodai.print.print.VirtualPrinter
import com.piaodai.print.util.BluetoothPermissions

private enum class PrintAction { PRINT_CURRENT, TEST_CONNECTION }

/**
 * Root composable and print/Bluetooth permission state machine.
 *
 * Runtime permission requests are ActivityResultLauncher-based; callbacks only bump
 * monotonic counters, and LaunchedEffect blocks consume the result.  This keeps the flow
 * easy to reason about even when a permission grant leads straight into the system
 * Bluetooth-enable dialog and then into the queue.
 */
@Composable
fun PiaodaiApp(viewModel: PiaodaiViewModel) {
    val context = LocalContext.current
    val paperBrush = remember { PaperTexture.brush() }

    var pendingAction by remember { mutableStateOf<PrintAction?>(null) }
    var permissionEvents by remember { mutableIntStateOf(0) }
    var enableEvents by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionEvents++ }
    val enableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { enableEvents++ }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun execute(action: PrintAction) {
        when (action) {
            PrintAction.PRINT_CURRENT -> {
                if (viewModel.layout.hasError) {
                    val error = viewModel.layout.left.diagnostics.error
                        ?: viewModel.layout.right.diagnostics.error
                        ?: "排版错误"
                    toast("当前内容存在排版错误，无法打印：$error")
                    return
                }
                if (viewModel.printerMac == null) {
                    toast("请先选择打印机")
                    viewModel.navigate(AppScreen.Printer)
                    return
                }
                if (viewModel.enqueueCurrentDocument() == null) {
                    toast("请先选择打印机")
                    viewModel.navigate(AppScreen.Printer)
                }
            }
            PrintAction.TEST_CONNECTION -> {
                if (viewModel.printerMac == null) {
                    toast("请先选择打印机")
                    viewModel.navigate(AppScreen.Printer)
                    return
                }
                if (viewModel.enqueueConnectionTest() == null) {
                    toast("请先选择打印机")
                    viewModel.navigate(AppScreen.Printer)
                }
            }
        }
    }

    /**
     * Given a chosen real printer: request CONNECT (if needed), then ask the system to
     * enable Bluetooth (if needed), then execute.  The virtual printer bypasses all of
     * this.
     */
    fun proceedAfterSetup(action: PrintAction) {
        if (viewModel.printerMac == VirtualPrinter.MAC) {
            pendingAction = null
            execute(action)
            return
        }
        if (!BluetoothPermissions.hasConnect(context)) {
            pendingAction = action
            val missing = BluetoothPermissions.missingForPrint(context)
                .ifEmpty { listOf(Manifest.permission.BLUETOOTH_CONNECT) }
            permissionLauncher.launch(missing.toTypedArray())
            return
        }
        if (!BluetoothPermissions.isBluetoothEnabled(context)) {
            pendingAction = action
            try {
                enableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            } catch (_: Throwable) {
                pendingAction = null
                toast("无法打开系统蓝牙开关，请手动开启蓝牙后重试")
            }
            return
        }
        pendingAction = null
        execute(action)
    }

    fun requestAction(action: PrintAction) {
        if (viewModel.printerMac == null) {
            toast("请先选择打印机")
            viewModel.navigate(AppScreen.Printer)
            return
        }
        pendingAction = action
        proceedAfterSetup(action)
    }

    LaunchedEffect(permissionEvents) {
        if (permissionEvents > 0) {
            val action = pendingAction
            if (action != null) {
                if (!BluetoothPermissions.hasConnect(context)) {
                    pendingAction = null
                    toast("未授予“附近的设备”权限，无法连接蓝牙打印机")
                } else {
                    // proceedAfterSetup clears or re-arms pendingAction if Bluetooth still
                    // needs the system enable dialog.
                    proceedAfterSetup(action)
                }
            }
        }
    }

    LaunchedEffect(enableEvents) {
        if (enableEvents > 0) {
            val action = pendingAction
            pendingAction = null
            if (action != null) {
                when {
                    !BluetoothPermissions.hasConnect(context) ->
                        toast("缺少蓝牙权限，请重新授予后再打印")
                    !BluetoothPermissions.isBluetoothEnabled(context) ->
                        toast("蓝牙未开启，无法打印")
                    else -> execute(action)
                }
            }
        }
    }

    val currentScreen = viewModel.screen
    BackHandler(
        enabled = currentScreen != AppScreen.Home && currentScreen !is AppScreen.Editor
    ) {
        viewModel.goBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(paperBrush)
    ) {
        when (currentScreen) {
            AppScreen.Home -> HomeScreen(
                viewModel = viewModel,
                onRequestPrint = { requestAction(PrintAction.PRINT_CURRENT) }
            )
            is AppScreen.Editor -> key(currentScreen.side) {
                EditorScreen(viewModel = viewModel, side = currentScreen.side)
            }
            AppScreen.Templates -> TemplatesScreen(viewModel = viewModel)
            AppScreen.Printer -> PrinterScreen(
                viewModel = viewModel,
                onTestConnection = { requestAction(PrintAction.TEST_CONNECTION) }
            )
            AppScreen.Queue -> QueueScreen(
                viewModel = viewModel,
                onTestConnection = { requestAction(PrintAction.TEST_CONNECTION) }
            )
            AppScreen.History -> HistoryScreen(viewModel = viewModel)
            AppScreen.Preview -> PreviewScreen(
                viewModel = viewModel,
                onPrint = { requestAction(PrintAction.PRINT_CURRENT) }
            )
        }
    }
}
