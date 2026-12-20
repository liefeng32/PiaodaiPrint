package com.piaodai.print.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piaodai.print.model.HistoryEntry
import com.piaodai.print.util.Formats

private data class ActionStyle(val fg: Color, val bg: Color)

private fun actionStyle(action: String): ActionStyle = when {
    action.contains("失败") -> ActionStyle(ErrorRed, ErrorRedSoft)
    action.contains("保存") -> ActionStyle(WarnAmber, WarnAmberSoft)
    action.contains("演示") -> ActionStyle(AccentCyanDeep, Color(0xFFD6F1EF))
    else -> ActionStyle(OkGreen, OkGreenSoft)
}

@Composable
private fun HistoryCard(
    entry: HistoryEntry,
    summary: String,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val style = actionStyle(entry.action)
    PaperCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(entry.action, foreground = style.fg, background = style.bg)
                Spacer(Modifier.weight(1f))
                Text(
                    text = Formats.timestamp(entry.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkFaint
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = entry.document.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.detail.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                InkButton(
                    text = "删除",
                    onClick = onDelete,
                    filled = false,
                    danger = true,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                )
                Spacer(Modifier.width(8.dp))
                InkButton(
                    text = "恢复到编辑区",
                    onClick = onRestore,
                    filled = false,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun HistoryScreen(viewModel: PiaodaiViewModel) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(viewModel.historyEntries()) }
    var restoreTarget by remember { mutableStateOf<HistoryEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<HistoryEntry?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    fun refresh() {
        entries = viewModel.historyEntries()
    }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(
            title = "历史记录",
            subtitle = "保留最近 60 条保存、打印与失败记录",
            onBack = { viewModel.goBack() },
            actions = {
                TextButton(
                    onClick = { refresh() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Ink)
                ) {
                    Text("刷新", fontSize = 13.sp)
                }
            }
        )

        if (entries.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PaperCard(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("暂无历史记录", style = MaterialTheme.typography.titleSmall, color = InkSoft)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "保存自定义模板或发送打印任务后，会自动在这里保留一条快照，方便一键恢复到编辑区。",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    HistoryCard(
                        entry = entry,
                        summary = viewModel.templateSummary(entry.document),
                        onRestore = { restoreTarget = entry },
                        onDelete = { deleteTarget = entry }
                    )
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    InkButton(
                        text = "清空全部历史记录",
                        onClick = { showClearConfirm = true },
                        filled = false,
                        danger = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }

    restoreTarget?.let { entry ->
        ConfirmDialog(
            title = "恢复到编辑区？",
            message = "当前编辑内容会被替换为这条记录的快照，并作为未关联模板的草稿保存（已保存模板不受影响）。\n\n记录时间：${Formats.timestamp(entry.createdAt)}",
            confirmLabel = "恢复",
            onConfirm = {
                restoreTarget = null
                viewModel.restoreHistory(entry)
                toast("已恢复到编辑区，可修改后重新保存为模板")
            },
            onDismiss = { restoreTarget = null }
        )
    }

    deleteTarget?.let { entry ->
        ConfirmDialog(
            title = "删除这条历史记录？",
            message = "只会删除这条快照记录，不影响当前编辑内容或已保存模板。",
            confirmLabel = "删除",
            danger = true,
            onConfirm = {
                deleteTarget = null
                viewModel.deleteHistory(entry.id)
                refresh()
                toast("已删除历史记录")
            },
            onDismiss = { deleteTarget = null }
        )
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = "清空全部历史记录？",
            message = "所有历史快照将被永久删除，不影响当前编辑区和已保存模板。",
            confirmLabel = "全部清空",
            danger = true,
            onConfirm = {
                showClearConfirm = false
                viewModel.clearHistory()
                refresh()
                toast("历史记录已清空")
            },
            onDismiss = { showClearConfirm = false }
        )
    }
}
