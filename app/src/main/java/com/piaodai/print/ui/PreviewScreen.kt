package com.piaodai.print.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piaodai.print.layout.BannerSide

@Composable
fun PreviewScreen(
    viewModel: PiaodaiViewModel,
    onPrint: () -> Unit
) {
    val doc = viewModel.document
    val layout = viewModel.layout
    val zoomState = remember { BannerZoomState() }
    var exporting by remember { mutableStateOf(false) }
    var exportOutcome by remember { mutableStateOf<ExportOutcome?>(null) }

    val errorMessage = layout.left.diagnostics.error?.let { "左联：$it" }
        ?: layout.right.diagnostics.error?.let { "右联：$it" }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(
            title = "打印预览",
            subtitle = "电子校样 · 双指缩放 · 单指拖动",
            onBack = { viewModel.goBack() },
            actions = {
                TextButton(
                    onClick = {
                        exporting = true
                        viewModel.exportPng { outcome ->
                            exporting = false
                            exportOutcome = outcome
                        }
                    },
                    enabled = !exporting && !layout.hasError,
                    colors = ButtonDefaults.textButtonColors(contentColor = Ink, disabledContentColor = InkFaint)
                ) {
                    Text(if (exporting) "导出中…" else "导出 PNG", fontSize = 13.sp)
                }
                TextButton(
                    onClick = onPrint,
                    enabled = !layout.hasError,
                    colors = ButtonDefaults.textButtonColors(contentColor = Ink, disabledContentColor = InkFaint)
                ) {
                    Text("打印", fontSize = 13.sp)
                }
            }
        )

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            BannerCanvas(
                document = doc,
                layout = layout,
                selectedSide = null,
                showSelection = false,
                rightReservedPx = 0f,
                zoomState = zoomState,
                onSelectSide = {},
                modifier = Modifier.fillMaxSize()
            )

            if (errorMessage != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(10.dp),
                    shape = RoundedCornerShape(4.dp),
                    color = ErrorRedSoft,
                    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.35f))
                ) {
                    Text(
                        "$errorMessage\n请返回主界面修改内容后再预览或打印。",
                        color = ErrorRed,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clickable { zoomState.reset() },
                shape = RoundedCornerShape(4.dp),
                color = Panel.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, OutlineSoft.copy(alpha = 0.6f)),
                shadowElevation = 2.dp
            ) {
                Text(
                    "适应屏幕",
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }

    exportOutcome?.let { outcome ->
        val failed = outcome.error != null
        AlertDialog(
            onDismissRequest = { exportOutcome = null },
            containerColor = Panel,
            title = {
                Text(
                    if (failed) "导出失败" else "导出成功",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (failed) ErrorRed else Ink
                )
            },
            text = {
                if (failed) {
                    Text(outcome.error ?: "未知错误", style = MaterialTheme.typography.bodySmall)
                } else {
                    Column {
                        Text(
                            "已按 203 dpi 1:1 比例导出两张 PNG（左联、右联各一张）：",
                            style = MaterialTheme.typography.bodySmall
                        )
                        outcome.paths.forEach { path ->
                            Text(
                                text = path,
                                style = MaterialTheme.typography.bodySmall,
                                color = Ink,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        Text(
                            "位置：下载 → 飘带打印（Android 8/9 未授权存储时位于应用专属图片目录）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { exportOutcome = null }) {
                    Text("知道了", color = Ink)
                }
            }
        )
    }
}
