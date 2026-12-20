package com.piaodai.print.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piaodai.print.layout.BannerLayout
import com.piaodai.print.layout.BannerSide
import com.piaodai.print.model.BannerDocument

@Composable
fun HomeScreen(
    viewModel: PiaodaiViewModel,
    onRequestPrint: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val doc = viewModel.document
    val layout = viewModel.layout
    val selectedSide = viewModel.selectedSide
    val zoomState = remember { BannerZoomState() }

    var menuExpanded by remember { mutableStateOf(false) }
    var showProperties by remember { mutableStateOf(false) }
    var showShopDialog by remember { mutableStateOf(false) }
    var showBorderDialog by remember { mutableStateOf(false) }
    var showSaveAs by remember { mutableStateOf(false) }
    var saveAsName by remember { mutableStateOf(doc.name) }
    var showNewConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showClearStripConfirm by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var reportLayout by remember { mutableStateOf<BannerLayout?>(null) }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    val panelWidth = 86.dp
    val reservedRightPx = with(density) { (panelWidth + 14.dp).toPx() }
    val errorMessage = layout.left.diagnostics.error?.let { "左联：$it" }
        ?: layout.right.diagnostics.error?.let { "右联：$it" }

    fun handleSave() {
        if (viewModel.canQuickSave() && viewModel.saveActiveCustom()) {
            toast("已保存到“我的模板”")
        } else {
            saveAsName = viewModel.document.name
            showSaveAs = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth()) {
                HomeTopBar(
                    title = doc.name,
                    sizeText = viewModel.sizeText(),
                    selectedLabel = viewModel.selectedLabel(),
                    onTitleClick = { viewModel.navigate(AppScreen.Templates) },
                    onMenuClick = { menuExpanded = true }
                )
                DropdownMenu(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 48.dp, end = 4.dp),
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("模板库", fontSize = 14.sp) },
                        onClick = { menuExpanded = false; viewModel.navigate(AppScreen.Templates) }
                    )
                    DropdownMenuItem(
                        text = { Text("蓝牙打印机 / 打印设置", fontSize = 14.sp) },
                        onClick = { menuExpanded = false; viewModel.navigate(AppScreen.Printer) }
                    )
                    DropdownMenuItem(
                        text = { Text("打印队列", fontSize = 14.sp) },
                        onClick = { menuExpanded = false; viewModel.navigate(AppScreen.Queue) }
                    )
                    DropdownMenuItem(
                        text = { Text("历史记录", fontSize = 14.sp) },
                        onClick = { menuExpanded = false; viewModel.navigate(AppScreen.History) }
                    )
                    HorizontalDivider(color = OutlineSoft.copy(alpha = 0.4f))
                    DropdownMenuItem(
                        text = { Text("关于飘带打印", fontSize = 14.sp) },
                        onClick = { menuExpanded = false; showAbout = true }
                    )
                }
            }

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    BannerCanvas(
                        document = doc,
                        layout = layout,
                        selectedSide = selectedSide,
                        showSelection = true,
                        rightReservedPx = reservedRightPx,
                        zoomState = zoomState,
                        onSelectSide = { viewModel.selectSide(it) },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (errorMessage != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(start = 8.dp, top = 8.dp, end = panelWidth + 20.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = ErrorRedSoft,
                            border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = errorMessage,
                                color = ErrorRed,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    val panelMaxHeight = (maxHeight - 16.dp).coerceAtLeast(140.dp)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 6.dp)
                            .width(panelWidth)
                            .heightIn(max = panelMaxHeight),
                        shape = RoundedCornerShape(4.dp),
                        color = Panel.copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, OutlineSoft.copy(alpha = 0.55f)),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SidePanelButton("修改\n文字") { viewModel.navigate(AppScreen.Editor(selectedSide)) }
                            SidePanelButton("新增\n文字") { viewModel.addMemberAndEdit() }
                            SidePanelButton("自动\n排版") { reportLayout = viewModel.recomputeLayout() }
                            SidePanelButton("打印\n队列") { viewModel.navigate(AppScreen.Queue) }
                            SidePanelButton("属性") { showProperties = true }
                            SidePanelButton("店名") { showShopDialog = true }
                            SidePanelButton("燕尾") {
                                val next = !doc.swallowtail
                                viewModel.updateDocument(doc.copy(swallowtail = next))
                                toast(if (next) "已开启燕尾裁切参考线，上下两端会预留裁剪空间" else "已关闭燕尾裁切参考线")
                            }
                            SidePanelButton("花边") { showBorderDialog = true }
                            SidePanelButton("删除") { showClearStripConfirm = true }
                            SidePanelButton("历史\n记录") { viewModel.navigate(AppScreen.History) }
                        }
                    }

                    RoundOverlayButton(
                        icon = UiIcon.CHEVRON_LEFT,
                        onClick = { viewModel.selectSide(BannerSide.LEFT) },
                        label = "选择左联",
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 10.dp, bottom = 12.dp)
                    )
                    RoundOverlayButton(
                        icon = UiIcon.CHEVRON_RIGHT,
                        onClick = { viewModel.selectSide(BannerSide.RIGHT) },
                        label = "选择右联",
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = panelWidth + 18.dp, bottom = 12.dp)
                    )
                    RoundOverlayButton(
                        icon = UiIcon.CHEVRON_UP,
                        onClick = { viewModel.navigate(AppScreen.Editor(selectedSide)) },
                        label = "编辑当前选中的一联",
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                    )
                }
            }

            Surface(color = Panel, shadowElevation = 10.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BottomBarButton(
                        icon = UiIcon.NEW, label = "新建",
                        onClick = { showNewConfirm = true },
                        modifier = Modifier.weight(1f)
                    )
                    BottomBarButton(
                        icon = UiIcon.TRASH, label = "删除",
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.weight(1f)
                    )
                    BottomBarButton(
                        icon = UiIcon.EYE, label = "预览",
                        onClick = { viewModel.navigate(AppScreen.Preview) },
                        modifier = Modifier.weight(1f)
                    )
                    PrintCircleButton(onClick = onRequestPrint, modifier = Modifier.weight(1f))
                    BottomBarButton(
                        icon = UiIcon.ZOOM_IN, label = "放大",
                        onClick = { zoomState.zoomBy(1.25f) },
                        modifier = Modifier.weight(1f)
                    )
                    BottomBarButton(
                        icon = UiIcon.ZOOM_OUT, label = "缩小",
                        onClick = { zoomState.zoomBy(0.8f) },
                        modifier = Modifier.weight(1f)
                    )
                    BottomBarButton(
                        icon = UiIcon.SAVE, label = "保存",
                        onClick = { handleSave() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // ---------------------------------------------------------------- dialogs
        if (showSaveAs) {
            SaveAsTemplateDialog(
                initialName = saveAsName,
                onDismiss = { showSaveAs = false },
                onConfirm = { name ->
                    val template = viewModel.saveAsCustom(name)
                    showSaveAs = false
                    toast("已保存为自定义模板“${template.name}”")
                }
            )
        }
        if (showProperties) {
            PropertiesDialog(
                doc = doc,
                currentLayout = layout,
                onDismiss = { showProperties = false },
                onApply = { name, copies, leftFontId, rightFontId, leftSizeMm, rightSizeMm ->
                    viewModel.updateDocument(
                        doc.copy(
                            name = name,
                            copies = copies,
                            leftFontId = leftFontId,
                            rightFontId = rightFontId,
                            leftFontSizeMm = leftSizeMm,
                            rightFontSizeMm = rightSizeMm
                        )
                    )
                    showProperties = false
                    toast("属性已更新")
                }
            )
        }
        if (showShopDialog) {
            ShopDialog(
                doc = doc,
                onDismiss = { showShopDialog = false },
                onApply = { show, name, phone ->
                    viewModel.updateDocument(doc.copy(showShop = show, shopName = name, shopPhone = phone))
                    showShopDialog = false
                    toast(if (show && (name.isNotBlank() || phone.isNotBlank())) "已更新店名设置" else "已关闭店名落款")
                }
            )
        }
        if (showBorderDialog) {
            BorderDialog(
                doc = doc,
                onDismiss = { showBorderDialog = false },
                onApply = { border ->
                    viewModel.updateDocument(doc.copy(border = border))
                    showBorderDialog = false
                    toast("花边已更新")
                }
            )
        }
        if (showNewConfirm) {
            ConfirmDialog(
                title = "新建空白草稿？",
                message = "当前编辑内容会被替换为空白草稿（已保存到“我的模板”的模板不受影响）。",
                confirmLabel = "新建",
                onConfirm = {
                    showNewConfirm = false
                    viewModel.newBlank(openEditor = true)
                },
                onDismiss = { showNewConfirm = false }
            )
        }
        if (showClearStripConfirm) {
            val isLeft = selectedSide == BannerSide.LEFT
            ConfirmDialog(
                title = if (isLeft) "清空左联标题？" else "清空右联落款？",
                message = if (isLeft) {
                    "左联的前缀、称谓、尊称、结尾和自定义整句都会被清空。"
                } else {
                    "所有辈分分组、称谓和姓名都会被清空，顶部“${doc.right.lead.ifBlank { "孝" }}”与结尾“${doc.right.suffix.ifBlank { "敬挽" }}”会保留。"
                },
                confirmLabel = "清空",
                danger = true,
                onConfirm = {
                    showClearStripConfirm = false
                    viewModel.clearSelectedStrip(selectedSide)
                    toast(if (isLeft) "左联标题已清空" else "右联姓名与辈分已清空")
                },
                onDismiss = { showClearStripConfirm = false }
            )
        }
        if (showDeleteConfirm) {
            val activeId = viewModel.activeTemplateId
            val hasCustomActive = !viewModel.activeIsBuiltIn && activeId != null
            val hasBuiltInActive = viewModel.activeIsBuiltIn && activeId != null
            val title: String
            val message: String
            when {
                hasCustomActive -> {
                    title = "删除自定义模板？"
                    message = "将永久删除自定义模板“${doc.name}”。当前编辑区会保留为草稿，可继续编辑并重新保存；删除后的模板不在“我的模板”中。"
                }
                hasBuiltInActive -> {
                    title = "重置内置模板？"
                    message = "将丢弃当前修改，恢复为内置模板的初始内容（姓名等示例数据也会恢复）。"
                }
                else -> {
                    title = "恢复默认示例？"
                    message = "当前草稿没有关联模板。将丢弃当前内容并恢复为默认“祖母”示例模板。"
                }
            }
            ConfirmDialog(
                title = title,
                message = message,
                confirmLabel = if (hasCustomActive) "删除模板" else "重置",
                danger = true,
                onConfirm = {
                    showDeleteConfirm = false
                    when {
                        hasCustomActive -> {
                            val deleted = viewModel.deleteActiveCustomTemplate()
                            toast(
                                if (deleted) "自定义模板已删除，当前内容保留为草稿"
                                else "模板已不存在，当前内容保留为草稿"
                            )
                        }
                        hasBuiltInActive -> {
                            viewModel.resetToActiveBuiltIn()
                            toast("已重置为内置模板初始内容")
                        }
                        else -> {
                            viewModel.resetToDefaultTemplate()
                            toast("已恢复默认示例模板")
                        }
                    }
                },
                onDismiss = { showDeleteConfirm = false }
            )
        }
        if (showAbout) {
            AboutDialog(onDismiss = { showAbout = false })
        }
        reportLayout?.let { report ->
            LayoutReportDialog(layout = report, onDismiss = { reportLayout = null })
        }
    }
}
