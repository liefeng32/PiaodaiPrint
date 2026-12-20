package com.piaodai.print.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piaodai.print.layout.BannerLayout
import com.piaodai.print.layout.PX_PER_MM
import com.piaodai.print.BuildConfig
import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.BorderKind
import com.piaodai.print.model.BorderStyle
import com.piaodai.print.model.FontChoice
import com.piaodai.print.model.MAX_LEFT_FONT_SIZE_MM
import com.piaodai.print.model.MAX_RIGHT_FONT_SIZE_MM
import com.piaodai.print.util.Formats

@Composable
private fun DialogAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false
) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> InkFaint
                danger -> ErrorRed
                else -> Ink
            }
        )
    }
}

/** Shows auto size as an empty field, so typing a value opts into a manual size. */
private fun fontSizeField(valueMm: Float): String {
    if (!valueMm.isFinite() || valueMm <= 0f) return ""
    return valueMm.toString().removeSuffix(".0")
}

/** Keeps only digits and one decimal point in a millimetre input. */
private fun filterDecimalInput(raw: String): String {
    val out = StringBuilder()
    var sawDot = false
    for (ch in raw) {
        when {
            ch.isDigit() -> out.append(ch)
            ch == '.' && !sawDot -> {
                sawDot = true
                out.append(ch)
            }
        }
    }
    return out.toString().take(5)
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(message, style = MaterialTheme.typography.bodySmall, lineHeight = 19.sp) },
        confirmButton = { DialogAction(confirmLabel, onConfirm, danger = danger) },
        dismissButton = { DialogAction("取消", onDismiss) }
    )
}

@Composable
internal fun DialogField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    maxLength: Int = 80,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    supportingText: String? = null,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(maxLength)) },
        label = { Text(label, fontSize = 12.sp) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = minLines,
        isError = isError,
        supportingText = supportingText?.let { { Text(it, fontSize = 11.sp) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp)
    )
}

@Composable
fun SaveAsTemplateDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("保存为自定义模板", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(
                    "当前内容来自内置预设或尚未命名。给它起个名字，之后可在“模板库 → 我的模板”里反复载入、重命名或删除。",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))
                DialogField(name, { name = it }, "模板名称", maxLength = 24)
            }
        },
        confirmButton = { DialogAction("保存", { onConfirm(name.trim().ifBlank { "未命名模板" }) }) },
        dismissButton = { DialogAction("取消", onDismiss) }
    )
}

@Composable
fun PropertiesDialog(
    doc: BannerDocument,
    currentLayout: BannerLayout,
    onDismiss: () -> Unit,
    onApply: (
        name: String,
        copies: Int,
        leftFontId: String,
        rightFontId: String,
        leftSizeMm: Float,
        rightSizeMm: Float
    ) -> Unit
) {
    var name by remember { mutableStateOf(doc.name) }
    var copiesText by remember { mutableStateOf(doc.copies.toString()) }
    var leftFont by remember { mutableStateOf(doc.leftFontId) }
    var rightFont by remember { mutableStateOf(doc.rightFontId) }
    var leftSizeText by remember { mutableStateOf(fontSizeField(doc.leftFontSizeMm)) }
    var rightSizeText by remember { mutableStateOf(fontSizeField(doc.rightFontSizeMm)) }
    val copies = copiesText.toIntOrNull()
    val copiesValid = copies != null && copies in 1..10
    val leftSizeNumber = leftSizeText.trim().toFloatOrNull()
    val rightSizeNumber = rightSizeText.trim().toFloatOrNull()
    val leftSizeValid = leftSizeText.isBlank() ||
        (leftSizeNumber != null && (leftSizeNumber == 0f || leftSizeNumber in 1f..MAX_LEFT_FONT_SIZE_MM))
    val rightSizeValid = rightSizeText.isBlank() ||
        (rightSizeNumber != null && (rightSizeNumber == 0f || rightSizeNumber in 1f..MAX_RIGHT_FONT_SIZE_MM))
    val leftSizeMm = if (leftSizeText.isBlank() || leftSizeNumber == 0f) 0f else leftSizeNumber ?: 0f
    val rightSizeMm = if (rightSizeText.isBlank() || rightSizeNumber == 0f) 0f else rightSizeNumber ?: 0f
    val leftStateLabel = currentLayout.left.diagnostics.mainFontPx
        .takeIf { it > 0f }?.let { Formats.oneDecimal(it / PX_PER_MM) } ?: "—"
    val rightStateLabel = currentLayout.right.diagnostics.mainFontPx
        .takeIf { it > 0f }?.let { Formats.oneDecimal(it / PX_PER_MM) } ?: "—"
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("属性", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DialogField(name, { name = it }, "模板名称", maxLength = 24)
                Spacer(Modifier.height(10.dp))
                Text(
                    "幅面：${Formats.oneDecimal(doc.widthMm)} × ${Formats.oneDecimal(doc.heightMm)} mm · ${doc.dpi} dpi\nFD4022 标准 80 × 1000 mm 竖排飘带（尺寸已锁定以保证安全区校验）",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))
                DialogField(
                    copiesText,
                    { copiesText = it.filter { ch -> ch.isDigit() }.take(2) },
                    "打印份数（1–10）",
                    maxLength = 2,
                    keyboardType = KeyboardType.Number,
                    isError = !copiesValid,
                    supportingText = if (!copiesValid) "请输入 1 到 10 之间的份数" else "每份会依次打印左联、右联各一张"
                )
                Spacer(Modifier.height(8.dp))
                Text("左联字体", style = MaterialTheme.typography.labelMedium, color = InkSoft)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FontChoice.entries.forEach { font ->
                        ChoiceChip(font.label, leftFont == font.id, { leftFont = font.id })
                    }
                }
                Text("右联字体", style = MaterialTheme.typography.labelMedium, color = InkSoft)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FontChoice.entries.forEach { font ->
                        ChoiceChip(font.label, rightFont == font.id, { rightFont = font.id })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("字号（毫米）", style = MaterialTheme.typography.labelMedium, color = InkSoft)
                DialogField(
                    leftSizeText,
                    { leftSizeText = filterDecimalInput(it) },
                    "左联标题字号",
                    maxLength = 5,
                    keyboardType = KeyboardType.Decimal,
                    isError = !leftSizeValid,
                    supportingText = if (!leftSizeValid) {
                        "请输入 0（自动）或 1–${MAX_LEFT_FONT_SIZE_MM.toInt()} 之间的字号"
                    } else {
                        "留空/填 0 = 自动适配；本次排版约 $leftStateLabel mm"
                    }
                )
                Spacer(Modifier.height(4.dp))
                DialogField(
                    rightSizeText,
                    { rightSizeText = filterDecimalInput(it) },
                    "右联姓名字号",
                    maxLength = 5,
                    keyboardType = KeyboardType.Decimal,
                    isError = !rightSizeValid,
                    supportingText = if (!rightSizeValid) {
                        "请输入 0（自动）或 1–${MAX_RIGHT_FONT_SIZE_MM.toInt()} 之间的字号"
                    } else {
                        "留空/填 0 = 自动适配；本次排版约 $rightStateLabel mm"
                    }
                )
                Text(
                    "右联的“孝”、辈分、称谓、敬挽随姓名字号按比例缩放。手动字号超过安全区或列宽时会自动缩小，并在自动排版报告中提示。",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "默认马善政楷书。可选字体均为 SIL OFL 1.1 开源字体：马善政楷书、志莽行书、思源宋体（简/繁）、思源黑体、流江毛草（草书）。若个别生僻字缺失，会逐字回退到系统宋体。",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            DialogAction("应用", {
                if (copiesValid && leftSizeValid && rightSizeValid) {
                    onApply(
                        name.trim().ifBlank { doc.name }, copies!!, leftFont, rightFont,
                        leftSizeMm, rightSizeMm
                    )
                }
            }, enabled = copiesValid && leftSizeValid && rightSizeValid)
        },
        dismissButton = { DialogAction("取消", onDismiss) }
    )
}

@Composable
fun ShopDialog(
    doc: BannerDocument,
    onDismiss: () -> Unit,
    onApply: (show: Boolean, name: String, phone: String) -> Unit
) {
    var show by remember { mutableStateOf(doc.showShop) }
    var name by remember { mutableStateOf(doc.shopName) }
    var phone by remember { mutableStateOf(doc.shopPhone) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("店名与联系方式", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("在左联底部印制店名与电话", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = show, onCheckedChange = { show = it })
                }
                Spacer(Modifier.height(8.dp))
                DialogField(name, { name = it }, "店名（最多 40 字）", maxLength = 40)
                Spacer(Modifier.height(8.dp))
                DialogField(phone, { phone = it }, "联系电话（最多 24 字）", maxLength = 24, keyboardType = KeyboardType.Phone)
                Spacer(Modifier.height(8.dp))
                Text(
                    "开启后左联标题区会自动为店名、电话让出底部 30 mm 并重新排版，不会压住标题。店名、电话都为空时视为未开启。",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = { DialogAction("应用", { onApply(show, name.trim(), phone.trim()) }) },
        dismissButton = { DialogAction("取消", onDismiss) }
    )
}

@Composable
fun BorderDialog(
    doc: BannerDocument,
    onDismiss: () -> Unit,
    onApply: (BorderStyle) -> Unit
) {
    var enabled by remember { mutableStateOf(doc.border.enabled) }
    var kind by remember { mutableStateOf(if (doc.border.kind == BorderKind.NONE) BorderKind.MEANDER else doc.border.kind) }
    var widthText by remember { mutableStateOf(Formats.oneDecimal(doc.border.widthMm)) }
    var marginText by remember { mutableStateOf(Formats.oneDecimal(doc.border.marginMm)) }
    val width = widthText.toFloatOrNull()
    val margin = marginText.toFloatOrNull()
    val widthValid = width != null && width in 1f..12f
    val marginValid = margin != null && margin in 0f..10f
    val sumValid = width != null && margin != null && width + margin <= 14f
    val valid = widthValid && marginValid && sumValid
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("花边设置", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("启用竖排花边", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Spacer(Modifier.height(6.dp))
                Text("花边样式", style = MaterialTheme.typography.labelMedium, color = InkSoft)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(BorderKind.MEANDER, BorderKind.DOUBLE, BorderKind.SINGLE).forEach { k ->
                        ChoiceChip(k.label, kind == k, { kind = k }, modifier = if (enabled) Modifier else Modifier)
                    }
                }
                Text(
                    "回纹为参考图的回字连续纹；双线、单线为简洁款。关闭后左右各留 10 mm 安全边距。",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogField(
                        widthText,
                        { widthText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(4) },
                        "花边宽度 mm",
                        modifier = Modifier.weight(1f),
                        maxLength = 4,
                        keyboardType = KeyboardType.Decimal,
                        isError = enabled && !widthValid,
                        supportingText = if (enabled && !widthValid) "1–12" else null
                    )
                    DialogField(
                        marginText,
                        { marginText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(4) },
                        "外侧留白 mm",
                        modifier = Modifier.weight(1f),
                        maxLength = 4,
                        keyboardType = KeyboardType.Decimal,
                        isError = enabled && !marginValid,
                        supportingText = if (enabled && !marginValid) "0–10" else null
                    )
                }
                if (enabled && width != null && margin != null && !sumValid) {
                    Text("花边宽度 + 外侧留白不能超过 14 mm，否则安全区太窄。", color = ErrorRed, fontSize = 11.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "花边从纸张边缘向内占用“外侧留白 + 花边宽度”，引擎再自动额外留 0.5 mm 空隙，任何笔画都不会碰到花边。",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            DialogAction("应用", {
                if (valid && width != null && margin != null) {
                    onApply(
                        BorderStyle(
                            enabled = enabled,
                            kind = if (enabled) kind else BorderKind.NONE,
                            widthMm = width,
                            marginMm = margin
                        ).let { if (enabled) it else it.copy(enabled = false, kind = if (kind == BorderKind.NONE) BorderKind.MEANDER else kind) }
                    )
                }
            }, enabled = valid)
        },
        dismissButton = { DialogAction("取消", onDismiss) }
    )
}

private fun mmOrDash(px: Float): String =
    if (px <= 0f) "—" else "${Formats.oneDecimal(px / PX_PER_MM)} mm"

@Composable
fun LayoutReportDialog(
    layout: BannerLayout,
    onDismiss: () -> Unit
) {
    val left = layout.left
    val right = layout.right
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("自动排版报告", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (left.hasError) {
                    Text("左联排版失败", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                    Text(left.diagnostics.error ?: "", color = ErrorRed, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                } else {
                    SectionHeading("左联")
                    LabeledValue("标题字号", mmOrDash(left.diagnostics.mainFontPx))
                    LabeledValue("标题列数", left.diagnostics.columns.toString())
                    LabeledValue("每列最大字数", left.diagnostics.rows.toString())
                }
                Spacer(Modifier.height(10.dp))
                if (right.hasError) {
                    Text("右联排版失败", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                    Text(right.diagnostics.error ?: "", color = ErrorRed, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                } else {
                    SectionHeading("右联")
                    LabeledValue("姓名字号", mmOrDash(right.diagnostics.mainFontPx))
                    LabeledValue("每排姓名列数", right.diagnostics.columns.toString())
                    LabeledValue("最长姓名行数", right.diagnostics.rows.toString())
                    LabeledValue("辈分分组数", right.diagnostics.groupCount.toString())
                    LabeledValue("落款排数", right.diagnostics.bandCount.toString())
                    LabeledValue("孝字字号", mmOrDash(right.diagnostics.leadFontPx))
                    LabeledValue("称谓字号", mmOrDash(right.diagnostics.relationFontPx))
                    LabeledValue("辈分字号", mmOrDash(right.diagnostics.generationFontPx))
                }
                val warnings = listOfNotNull(left.diagnostics.warning, right.diagnostics.warning)
                Spacer(Modifier.height(10.dp))
                LabeledValue(
                    "两联首尾对齐",
                    when {
                        layout.aligned -> "已对齐（首字同高、末字同高）"
                        layout.hasError -> "—"
                        else -> "未对齐（内容或安全区限制）"
                    }
                )
                if (warnings.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    warnings.forEach {
                        Text("⚠ $it", color = WarnAmber, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (layout.hasError) {
                        "当前存在排版错误，打印已禁用。请打开“修改文字”精简内容或调整辈分/姓名后重新排版。"
                    } else {
                        "所有字形均按 8 dot/mm 实测，并已通过“笔画在单元格内、单元格在花边安全区内、单元格互不重叠”校验。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (layout.hasError) ErrorRed else InkMuted
                )
            }
        },
        confirmButton = { DialogAction("好的", onDismiss) }
    )
}

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        title = { Text("关于飘带打印", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("版本 ${BuildConfig.VERSION_NAME} · 80 × 1000 mm 双联挽联飘带", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "独立开源项目（Apache-2.0 许可证），与福道科技、NMark 及原厂 App 无关联。适配热敏连续纸 FD4022（SPP：00001101-0000-1000-8000-00805F9B34FB），属于非官方兼容实现。\n\n" +
                        "打印协议：默认使用 FD4022 兼容图形路径——蓝牙接口握手、TSPL 风格页面命令、每 832 行一条 GRAPHEX/TOPIX 压缩位图，最后 PRINT。CPCL、ESC/POS、TSPL 为实验性备用协议。\n\n" +
                        "排版：结构化竖排引擎，实测字形并按花边安全区自动缩放字号、自动分列/换排，夫妻与多人合名并排。\n\n" +
                        "蓝牙：串行打印队列；每个任务前关闭旧连接并重新建立，发送完成后立即断开释放。Android 无法强制断开其他手机的链路；若打印机仍被占用，会自动重试并提示您让对方退出打印。\n\n" +
                        "多手机共用建议：让上一部手机退出打印界面或关闭蓝牙；本应用不会在后台长期占用打印机。\n\n" +
                        "字体：全部使用 SIL OFL 1.1 开源字体——马善政楷书、志莽行书、思源宋体（简/繁）、思源黑体、流江毛草（草书）。许可证随字体资源附带。\n\n" +
                        "调试：可在“蓝牙打印机”中选择“演示打印机”，完整走通队列、进度与历史记录而不真正连接蓝牙。",
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 18.sp
                )
            }
        },
        confirmButton = { DialogAction("知道了", onDismiss) }
    )
}
