package com.piaodai.print.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piaodai.print.print.PrintRecord
import com.piaodai.print.print.PrintStatus
import com.piaodai.print.util.Formats

private data class StatusUi(val label: String, val fg: Color, val bg: Color)

private fun statusUi(status: PrintStatus): StatusUi = when (status) {
    PrintStatus.PENDING -> StatusUi("排队中", WarnAmber, WarnAmberSoft)
    PrintStatus.PREPARING -> StatusUi("生成数据", AccentCyanDeep, Color(0xFFD6F1EF))
    PrintStatus.CONNECTING -> StatusUi("连接打印机", AccentCyanDeep, Color(0xFFD6F1EF))
    PrintStatus.PRINTING -> StatusUi("正在发送", AccentCyanDeep, Color(0xFFD6F1EF))
    PrintStatus.DRAINING -> StatusUi("释放连接", AccentCyanDeep, Color(0xFFD6F1EF))
    PrintStatus.DONE -> StatusUi("已发送", OkGreen, OkGreenSoft)
    PrintStatus.FAILED -> StatusUi("失败", ErrorRed, ErrorRedSoft)
    PrintStatus.CANCELLED -> StatusUi("已取消", InkMuted, Color(0xFFEAE5DD))
}

@Composable
private fun QueueRecordCard(
    record: PrintRecord,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onReprint: () -> Unit
) {
    val ui = statusUi(record.status)
    PaperCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (record.spec.testOnly) "连接测试" else record.spec.title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusPill(ui.label, foreground = ui.fg, background = ui.bg)
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = buildString {
                    append(record.spec.deviceName)
                    append(" · ")
                    append(record.protocolLabel)
                    if (!record.spec.testOnly) {
                        append(" · ${record.spec.copies} 份（${record.totalStrips} 张）")
                    } else {
                        append(" · 仅连接，不打印")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = InkFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(7.dp))
            if (!record.status.isTerminal) {
                LinearProgressIndicator(
                    progress = { record.progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = AccentCyanDeep,
                    trackColor = Color(0xFFDCD6CA)
                )
                Spacer(Modifier.height(5.dp))
            }
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = record.message.ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall,
                    color = when (record.status) {
                        PrintStatus.FAILED -> ErrorRed
                        PrintStatus.CANCELLED -> InkMuted
                        PrintStatus.DONE -> InkSoft
                        else -> InkSoft
                    },
                    modifier = Modifier.weight(1f),
                    lineHeight = 18.sp
                )
                Text(
                    text = Formats.shortTime(record.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkFaint,
                    modifier = Modifier.padding(start = 8.dp, top = 1.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                if (record.status == PrintStatus.PENDING) {
                    InkButton(
                        text = "取消",
                        onClick = onCancel,
                        filled = false,
                        danger = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    )
                } else if (record.status.isActive) {
                    InkButton(
                        text = "取消",
                        onClick = onCancel,
                        filled = false,
                        danger = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    )
                } else if (!record.spec.testOnly) {
                    if (record.status == PrintStatus.DONE) {
                        InkButton(
                            text = "再印一份",
                            onClick = onReprint,
                            filled = false,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        )
                    } else {
                        InkButton(
                            text = "重试",
                            onClick = onRetry,
                            filled = false,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QueueScreen(
    viewModel: PiaodaiViewModel,
    onTestConnection: () -> Unit
) {
    val context = LocalContext.current
    val records = viewModel.queueRecords
    var confirmCancelId by remember { mutableStateOf<String?>(null) }

    val ordered = records.sortedWith(
        compareBy<PrintRecord> { if (it.status.isTerminal) 1 else 0 }
            .thenBy { if (it.status.isTerminal) -it.createdAt else it.createdAt }
    )
    val activeCount = records.count { !it.status.isTerminal }
    val finishedCount = records.count { it.status.isTerminal }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(
            title = "打印队列",
            subtitle = "串行发送 · 每个任务结束立即断开并释放打印机" +
                if (activeCount > 0) " · 进行中/等待 $activeCount 个" else "",
            onBack = { viewModel.goBack() },
            actions = {
                if (finishedCount > 0) {
                    TextButton(
                        onClick = {
                            val removed = viewModel.clearFinishedQueueRecords()
                            toast("已清理 $removed 条已结束记录")
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Ink)
                    ) {
                        Text("清空已完成", fontSize = 13.sp)
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                PaperCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("当前打印机", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                                Spacer(Modifier.height(2.dp))
                                if (viewModel.printerMac == null) {
                                    Text("未选择", style = MaterialTheme.typography.titleSmall, color = ErrorRed)
                                } else {
                                    Text(
                                        viewModel.printerName ?: viewModel.printerMac.orEmpty(),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        viewModel.printerMac.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkFaint
                                    )
                                }
                            }
                            if (viewModel.printerMac == null) {
                                InkButton(
                                    text = "去选择",
                                    onClick = { viewModel.navigate(AppScreen.Printer) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                                )
                            } else {
                                InkButton(
                                    text = "连接测试",
                                    onClick = onTestConnection,
                                    filled = false,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "同一时刻只有一个任务在发送。每个任务都会先关闭旧的本地连接并重新建立 SPP，发送完成后立即断开；其他手机占用打印机时，会根据“重试次数”自动重连。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (ordered.isEmpty()) {
                item {
                    PaperCard(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 30.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            UiIconView(icon = UiIcon.PRINTER, color = InkFaint, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(12.dp))
                            Text("暂无打印任务", style = MaterialTheme.typography.titleSmall, color = InkSoft)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                "返回主界面点黑色打印按钮，即可将左联、右联按串行队列发送。",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted
                            )
                        }
                    }
                }
            } else {
                items(ordered, key = { it.id }) { record ->
                    QueueRecordCard(
                        record = record,
                        onCancel = {
                            if (record.status == PrintStatus.PENDING) {
                                if (viewModel.cancelQueueRecord(record.id)) toast("已取消排队中的任务")
                            } else {
                                confirmCancelId = record.id
                            }
                        },
                        onRetry = {
                            if (viewModel.retryQueueRecord(record.id) != null) {
                                toast("已重新加入队列")
                            } else {
                                toast("无法重试该任务")
                            }
                        },
                        onReprint = {
                            if (viewModel.retryQueueRecord(record.id) != null) {
                                toast("已重新加入队列")
                            } else {
                                toast("无法重新打印")
                            }
                        }
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    confirmCancelId?.let { id ->
        ConfirmDialog(
            title = "取消当前打印任务？",
            message = "如果已经有部分数据发送到打印机，可能只打印出半截或半张飘带；剩余数据会被丢弃，连接也会被关闭。打印机会在本次断开后释放给其他手机。",
            confirmLabel = "取消打印",
            danger = true,
            onConfirm = {
                confirmCancelId = null
                if (viewModel.cancelQueueRecord(id)) {
                    toast("正在取消当前任务…")
                }
            },
            onDismiss = { confirmCancelId = null }
        )
    }
}
