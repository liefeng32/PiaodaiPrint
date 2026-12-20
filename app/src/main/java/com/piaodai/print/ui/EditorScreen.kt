package com.piaodai.print.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.piaodai.print.layout.BannerSide
import com.piaodai.print.model.GenerationGroup
import com.piaodai.print.model.LeftContent
import com.piaodai.print.model.Member
import com.piaodai.print.model.RightContent

@Composable
private fun EditField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    maxLength: Int,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(maxLength)) },
        label = { Text(label, fontSize = 12.sp) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = minLines,
        supportingText = supportingText?.let { { Text(it, fontSize = 11.sp, lineHeight = 15.sp) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(4.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp)
    )
}

@Composable
fun EditorScreen(
    viewModel: PiaodaiViewModel,
    side: BannerSide
) {
    val context = LocalContext.current
    val baseLeft = remember { viewModel.document.left }
    val baseRight = remember { viewModel.document.right }

    var leftDraft by remember { mutableStateOf(baseLeft) }
    var useCustomTitle by remember { mutableStateOf(baseLeft.custom.isNotBlank()) }
    var rightDraft by remember { mutableStateOf(baseRight) }
    var edited by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }

    BackHandler { if (edited) showDiscard = true else viewModel.goHome() }

    fun setLeft(newLeft: LeftContent) {
        leftDraft = newLeft
        edited = true
    }

    fun setRight(newRight: RightContent) {
        rightDraft = newRight
        edited = true
    }

    fun setGroupTitle(index: Int, value: String) {
        val groups = rightDraft.groups.toMutableList()
        groups[index] = groups[index].copy(title = value.take(12))
        setRight(rightDraft.copy(groups = groups))
    }

    fun addMember(groupIndex: Int) {
        val groups = rightDraft.groups.toMutableList()
        groups[groupIndex] = groups[groupIndex].copy(members = groups[groupIndex].members + Member("", ""))
        setRight(rightDraft.copy(groups = groups))
    }

    fun removeMember(groupIndex: Int, memberIndex: Int) {
        val groups = rightDraft.groups.toMutableList()
        val members = groups[groupIndex].members.toMutableList()
        if (memberIndex in members.indices) members.removeAt(memberIndex)
        groups[groupIndex] = groups[groupIndex].copy(members = members)
        setRight(rightDraft.copy(groups = groups))
    }

    fun setMember(
        groupIndex: Int,
        memberIndex: Int,
        relation: String? = null,
        name: String? = null
    ) {
        val groups = rightDraft.groups.toMutableList()
        val members = groups[groupIndex].members.toMutableList()
        if (memberIndex !in members.indices) return
        val old = members[memberIndex]
        members[memberIndex] = old.copy(
            relation = (relation ?: old.relation).take(6),
            name = (name ?: old.name).take(12)
        )
        groups[groupIndex] = groups[groupIndex].copy(members = members)
        setRight(rightDraft.copy(groups = groups))
    }

    fun addGroup() {
        setRight(rightDraft.copy(groups = rightDraft.groups + GenerationGroup("", listOf(Member("", "")))))
    }

    fun removeGroup(index: Int) {
        val groups = rightDraft.groups.toMutableList()
        if (index in groups.indices) groups.removeAt(index)
        setRight(rightDraft.copy(groups = groups))
    }

    fun save() {
        if (side == BannerSide.LEFT) {
            val finalLeft = if (useCustomTitle) {
                baseLeft.copy(custom = leftDraft.custom.take(80))
            } else {
                LeftContent(
                    prefix = leftDraft.prefix.take(12),
                    appellation = leftDraft.appellation.take(12),
                    honorific = leftDraft.honorific.take(8),
                    tail = leftDraft.tail.take(8),
                    custom = ""
                )
            }
            viewModel.applyEditorResult(finalLeft, baseRight)
        } else {
            viewModel.applyEditorResult(baseLeft, rightDraft)
        }
        viewModel.goHome()
        Toast.makeText(context, "已应用修改并重新排版", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        ScreenTopBar(
            title = if (side == BannerSide.LEFT) "修改文字 · 左联" else "修改文字 · 右联",
            subtitle = if (side == BannerSide.LEFT) "左联标题 · 通常只改称谓" else "右联落款 · 孝 + 辈分 + 称谓与姓名 + 敬挽",
            onBack = { if (edited) showDiscard = true else viewModel.goHome() },
            actions = {
                TextButton(
                    onClick = { save() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Ink)
                ) {
                    Text("保存", style = MaterialTheme.typography.labelLarge)
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (side == BannerSide.LEFT) {
                PaperCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "标题预览",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        val preview = if (useCustomTitle) leftDraft.custom.trim() else leftDraft.assembled()
                        Text(
                            preview.ifBlank { "（空标题）" },
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "将按此句逐字竖排；字数多时自动分列并缩放，始终留在花边安全区内。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("使用整句自定义标题", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "开启后忽略下面的前缀/称谓/尊称/结尾分项",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = useCustomTitle, onCheckedChange = { useCustomTitle = it })
                }

                if (useCustomTitle) {
                    EditField(
                        label = "整句标题",
                        value = leftDraft.custom,
                        onValueChange = { setLeft(leftDraft.copy(custom = it)) },
                        maxLength = 80,
                        supportingText = "例如：沉痛悼念祖母老大人千古",
                        singleLine = false,
                        minLines = 2
                    )
                } else {
                    Text(
                        "左联标题通常只需替换“称谓”，其余沿用模板。",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    EditField(
                        label = "称谓（只改这里）",
                        value = leftDraft.appellation,
                        onValueChange = { setLeft(leftDraft.copy(appellation = it.take(12))) },
                        maxLength = 12,
                        supportingText = "如：祖母、祖父、父亲、母亲、伯父、姨父"
                    )
                    EditField(
                        label = "前缀",
                        value = leftDraft.prefix,
                        onValueChange = { setLeft(leftDraft.copy(prefix = it.take(12))) },
                        maxLength = 12
                    )
                    EditField(
                        label = "尊称",
                        value = leftDraft.honorific,
                        onValueChange = { setLeft(leftDraft.copy(honorific = it.take(8))) },
                        maxLength = 8
                    )
                    EditField(
                        label = "结尾",
                        value = leftDraft.tail,
                        onValueChange = { setLeft(leftDraft.copy(tail = it.take(8))) },
                        maxLength = 8
                    )
                    PaperCard(Modifier.fillMaxWidth()) {
                        Text(
                            "组合结果：${leftDraft.assembled().ifBlank { "（空）" }}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(11.dp)
                        )
                    }
                }
            } else {
                PaperCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "右联结构",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "“孝” → 辈分分组 → 每列“称谓 + 竖排姓名” → “敬挽”。第 1 列会自动排在最右侧，夫妻/多人合名请按“先主后次”的顺序添加列。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditField(
                        label = "顶部字",
                        value = rightDraft.lead,
                        onValueChange = { setRight(rightDraft.copy(lead = it.take(4))) },
                        maxLength = 4,
                        modifier = Modifier.weight(1f),
                        supportingText = "默认“孝”"
                    )
                    EditField(
                        label = "结尾字",
                        value = rightDraft.suffix,
                        onValueChange = { setRight(rightDraft.copy(suffix = it.take(4))) },
                        maxLength = 4,
                        modifier = Modifier.weight(1f),
                        supportingText = "默认“敬挽”"
                    )
                }

                if (rightDraft.groups.isEmpty()) {
                    PaperCard(Modifier.fillMaxWidth()) {
                        Text(
                            "还没有辈分分组。点击下方“添加辈分分组”开始填写落款。",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                rightDraft.groups.forEachIndexed { gi, group ->
                    PaperCard(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "分组 ${gi + 1}",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { removeGroup(gi) },
                                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRed)
                                ) {
                                    Text("删除分组", fontSize = 12.sp)
                                }
                            }
                            EditField(
                                label = "辈分（可留空）",
                                value = group.title,
                                onValueChange = { setGroupTitle(gi, it) },
                                maxLength = 12,
                                supportingText = "显示在“孝”下方的小字，如 孙、侄、姻姨侄孙"
                            )
                            Text(
                                "成员列（第 1 列排在最右）",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                            group.members.forEachIndexed { mi, member ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    EditField(
                                        label = "称谓",
                                        value = member.relation,
                                        onValueChange = { setMember(gi, mi, relation = it) },
                                        maxLength = 6,
                                        modifier = Modifier.weight(0.95f),
                                    )
                                    EditField(
                                        label = "姓名",
                                        value = member.name,
                                        onValueChange = { setMember(gi, mi, name = it) },
                                        maxLength = 12,
                                        modifier = Modifier.weight(1.45f),
                                    )
                                    IconAction(
                                        icon = UiIcon.CLOSE,
                                        onClick = { removeMember(gi, mi) },
                                        size = 36.dp,
                                        tint = ErrorRed,
                                        contentDescription = "删除这一列"
                                    )
                                }
                            }
                            if (group.members.isEmpty()) {
                                Text(
                                    "这个分组还没有成员，点击下方按钮添加一列。",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            InkButton(
                                text = "＋ 添加一列（夫妻/多人并排）",
                                onClick = { addMember(gi) },
                                filled = false,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)
                            )
                        }
                    }
                }

                InkButton(
                    text = "＋ 添加辈分分组",
                    onClick = { addGroup() },
                    filled = false,
                    modifier = Modifier.fillMaxWidth()
                )

                PaperCard(Modifier.fillMaxWidth()) {
                    Text(
                        "自动排版规则：每排最多 4 列；5 列以上会自动均分成多排；姓名不同字数会逐行对齐。字号、字距和列宽由引擎按花边安全区计算，所有笔画都在单元格内，不会重叠或越界。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        Surface(color = Panel, shadowElevation = 8.dp) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                InkButton(
                    text = if (side == BannerSide.LEFT) "保存左联修改" else "保存右联修改",
                    onClick = { save() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showDiscard) {
        ConfirmDialog(
            title = "放弃修改？",
            message = "尚未保存的文字修改会丢失。",
            confirmLabel = "放弃",
            danger = true,
            onConfirm = {
                showDiscard = false
                viewModel.goHome()
            },
            onDismiss = { showDiscard = false }
        )
    }
}
