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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piaodai.print.model.BannerTemplate
import com.piaodai.print.util.Formats

@Composable
private fun TemplateCard(
    template: BannerTemplate,
    isActive: Boolean,
    description: String,
    meta: String,
    onUse: () -> Unit,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    PaperCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isActive) {
                    StatusPill("当前编辑", foreground = AccentCyanDeep, background = androidx.compose.ui.graphics.Color(0xFFD6F1EF))
                }
            }
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InkButton(
                    text = "使用",
                    onClick = onUse,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                )
                if (onRename != null) {
                    Spacer(Modifier.width(6.dp))
                    InkButton(
                        text = "重命名",
                        onClick = onRename,
                        filled = false,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp)
                    )
                }
                if (onDelete != null) {
                    Spacer(Modifier.width(6.dp))
                    InkButton(
                        text = "删除",
                        onClick = onDelete,
                        filled = false,
                        danger = true,
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RenameDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("重命名模板", style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(24) },
                label = { Text("模板名称", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim().ifBlank { "未命名模板" }) }) {
                Text("保存", color = Ink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = InkSoft) }
        }
    )
}

@Composable
fun TemplatesScreen(viewModel: PiaodaiViewModel) {
    val context = LocalContext.current
    val builtIn = remember { viewModel.builtInTemplates() }
    var custom by remember { mutableStateOf(viewModel.customTemplates()) }
    var pendingLoad by remember { mutableStateOf<BannerTemplate?>(null) }
    var renameTarget by remember { mutableStateOf<BannerTemplate?>(null) }
    var deleteTarget by remember { mutableStateOf<BannerTemplate?>(null) }
    var showNewConfirm by remember { mutableStateOf(false) }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    fun refreshCustom() {
        custom = viewModel.customTemplates()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(
            title = "模板库",
            subtitle = "内置模板可一键载入；示例姓名请替换后再打印",
            onBack = { viewModel.goBack() },
            actions = {
                TextButton(
                    onClick = { showNewConfirm = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = Ink)
                ) {
                    Text("新建空白", style = MaterialTheme.typography.labelLarge)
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
                    Text(
                        "内置模板按常见白事称谓预置了左联标题结构与右联辈分/成员示例；其中的人名均为演示数据。载入后回到主界面，点“修改文字”即可换成实际称谓和姓名。自定义模板可通过主界面“保存”按钮创建。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            item { SectionHeading("内置模板（${builtIn.size}）") }
            items(builtIn, key = { it.id }) { template ->
                TemplateCard(
                    template = template,
                    isActive = viewModel.activeIsBuiltIn && viewModel.activeTemplateId == template.id,
                    description = template.description,
                    meta = "",
                    onUse = { pendingLoad = template }
                )
            }
            item {
                SectionHeading(
                    "我的模板（${custom.size}）",
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            if (custom.isEmpty()) {
                item {
                    PaperCard(Modifier.fillMaxWidth()) {
                        Text(
                            "还没有自定义模板。\n在主界面修改内容后点右下角“保存”，起个名字即可存到这里；之后可载入、重命名或删除。",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            } else {
                items(custom, key = { it.id }) { template ->
                    TemplateCard(
                        template = template,
                        isActive = !viewModel.activeIsBuiltIn && viewModel.activeTemplateId == template.id,
                        description = viewModel.templateSummary(template.document),
                        meta = "最近保存：${Formats.timestamp(template.updatedAt)}",
                        onUse = { pendingLoad = template },
                        onRename = { renameTarget = template },
                        onDelete = { deleteTarget = template }
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    pendingLoad?.let { template ->
        ConfirmDialog(
            title = "载入“${template.name}”？",
            message = "当前编辑区内容会被替换为这个模板的新副本。已保存的模板不受影响；如当前有未保存的自定义修改，请先返回主界面点“保存”。",
            confirmLabel = "载入",
            onConfirm = {
                pendingLoad = null
                viewModel.loadTemplate(template)
            },
            onDismiss = { pendingLoad = null }
        )
    }

    renameTarget?.let { template ->
        RenameDialog(
            initialName = template.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                val updated = viewModel.renameCustomTemplate(template.id, newName)
                renameTarget = null
                refreshCustom()
                toast(if (updated != null) "已重命名为“${updated.name}”" else "模板已不存在")
            }
        )
    }

    deleteTarget?.let { template ->
        ConfirmDialog(
            title = "删除自定义模板？",
            message = "将永久删除“${template.name}”。如果它正在编辑区使用，当前内容会保留为未保存草稿，可重新保存为模板。",
            confirmLabel = "删除模板",
            danger = true,
            onConfirm = {
                deleteTarget = null
                val deleted = viewModel.deleteCustomTemplate(template.id)
                refreshCustom()
                toast(if (deleted) "已删除“${template.name}”" else "模板已不存在")
            },
            onDismiss = { deleteTarget = null }
        )
    }

    if (showNewConfirm) {
        ConfirmDialog(
            title = "新建空白模板？",
            message = "当前编辑区内容会被替换为空白草稿（已保存模板不受影响）。新建后会自动进入左联标题编辑。",
            confirmLabel = "新建空白",
            onConfirm = {
                showNewConfirm = false
                viewModel.newBlank(openEditor = true)
            },
            onDismiss = { showNewConfirm = false }
        )
    }
}
