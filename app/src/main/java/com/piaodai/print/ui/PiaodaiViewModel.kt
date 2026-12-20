package com.piaodai.print.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.piaodai.print.data.AppPrefs
import com.piaodai.print.data.BuiltInTemplates
import com.piaodai.print.data.HistoryRepository
import com.piaodai.print.data.TemplateRepository
import com.piaodai.print.layout.BannerLayout
import com.piaodai.print.layout.BannerSide
import com.piaodai.print.layout.LayoutEngine
import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.BannerTemplate
import com.piaodai.print.model.GenerationGroup
import com.piaodai.print.model.HistoryEntry
import com.piaodai.print.model.LeftContent
import com.piaodai.print.model.Member
import com.piaodai.print.model.RightContent
import com.piaodai.print.model.freshCopy
import com.piaodai.print.print.PrintJobSpec
import com.piaodai.print.print.PrintQueue
import com.piaodai.print.print.PrintRecord
import com.piaodai.print.print.PrintSettings
import com.piaodai.print.util.Formats
import com.piaodai.print.util.PngExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface AppScreen {
    data object Home : AppScreen
    data class Editor(val side: BannerSide) : AppScreen
    data object Templates : AppScreen
    data object Printer : AppScreen
    data object Queue : AppScreen
    data object History : AppScreen
    data object Preview : AppScreen
}

data class ExportOutcome(val paths: List<String>, val error: String? = null)

/**
 * Single source of truth for the Compose UI.  Document edits are normalized, persisted
 * and re-laid-out immediately; layout stays a pure function of the document + fonts.
 */
class PiaodaiViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application.applicationContext
    private val prefs = AppPrefs(app)
    private val templateRepo = TemplateRepository(app)
    private val historyRepo = HistoryRepository(app)
    private val engine = LayoutEngine(AndroidGlyphMeasurer())
    val queue: PrintQueue = PrintQueue.get(app)

    private val storedDocument = prefs.loadWorkingDocument()
    private val defaultTemplate = BuiltInTemplates.ALL.first()

    var document by mutableStateOf(storedDocument ?: defaultTemplate.document.freshCopy(defaultTemplate.name))
        private set
    var layout by mutableStateOf(engine.layout(document))
        private set
    var selectedSide by mutableStateOf(BannerSide.LEFT)
    var screen by mutableStateOf<AppScreen>(AppScreen.Home)
        private set

    var activeTemplateId by mutableStateOf(
        if (storedDocument == null) defaultTemplate.id else prefs.activeTemplateId()
    )
        private set
    var activeIsBuiltIn by mutableStateOf(
        if (storedDocument == null) true else prefs.activeTemplateIsBuiltIn()
    )
        private set

    var printerMac by mutableStateOf(prefs.printerMac())
        private set
    var printerName by mutableStateOf(prefs.printerName())
        private set
    var protocolId by mutableStateOf(prefs.protocolId())
        private set

    val queueRecords: SnapshotStateList<PrintRecord> = mutableStateListOf()

    private val queueListener = PrintQueue.QueueListener { records ->
        queueRecords.clear()
        queueRecords.addAll(records)
    }

    init {
        if (storedDocument == null) {
            prefs.saveWorkingDocument(document)
            prefs.saveActiveTemplate(activeTemplateId, activeIsBuiltIn)
        }
        queue.addListener(queueListener)
        queueRecords.clear()
        queueRecords.addAll(queue.snapshot())
    }

    override fun onCleared() {
        queue.removeListener(queueListener)
        super.onCleared()
    }

    // ---------------------------------------------------------------- navigation
    fun navigate(target: AppScreen) {
        screen = target
    }

    fun openQueueFromIntent() {
        // Never replace an active editor (and its unsaved local draft) just because the
        // user tapped the ongoing-print notification.
        if (screen == AppScreen.Home) screen = AppScreen.Queue
    }

    fun goHome() {
        screen = AppScreen.Home
    }

    fun goBack() {
        if (screen != AppScreen.Home) screen = AppScreen.Home
    }

    fun selectSide(side: BannerSide) {
        selectedSide = side
    }

    // ---------------------------------------------------------------- document editing
    fun updateDocument(newDocument: BannerDocument) {
        val normalized = newDocument.normalized().copy(updatedAt = System.currentTimeMillis())
        document = normalized
        layout = engine.layout(normalized)
        prefs.saveWorkingDocument(normalized)
    }

    fun applyEditorResult(left: LeftContent, right: RightContent) {
        updateDocument(document.copy(left = left, right = right))
    }

    /** Rebuilds layout and returns fresh diagnostics; used by the auto-layout report. */
    fun recomputeLayout(): BannerLayout {
        val fresh = engine.layout(document)
        layout = fresh
        return fresh
    }

    fun clearSelectedStrip(side: BannerSide) {
        if (side == BannerSide.LEFT) {
            updateDocument(
                document.copy(left = LeftContent(prefix = "", appellation = "", honorific = "", tail = "", custom = ""))
            )
        } else {
            // Keep 孝 / 敬挽; only clear generation groups and names.
            updateDocument(document.copy(right = RightContent(lead = document.right.lead, groups = emptyList(), suffix = document.right.suffix)))
        }
    }

    fun addMemberAndEdit() {
        val groups = document.right.groups.toMutableList()
        if (groups.isEmpty()) {
            groups.add(GenerationGroup("", listOf(Member("", ""))))
        } else {
            val index = groups.lastIndex
            groups[index] = groups[index].copy(members = groups[index].members + Member("", ""))
        }
        updateDocument(document.copy(right = document.right.copy(groups = groups)))
        selectedSide = BannerSide.RIGHT
        screen = AppScreen.Editor(BannerSide.RIGHT)
    }

    // ---------------------------------------------------------------- templates & saving
    fun builtInTemplates(): List<BannerTemplate> = templateRepo.builtInTemplates()
    fun customTemplates(): List<BannerTemplate> = templateRepo.customTemplates()
    fun templateSummary(doc: BannerDocument): String = templateRepo.summaryOf(doc)

    fun loadTemplate(template: BannerTemplate) {
        val copy = template.document.freshCopy(template.name)
        document = copy
        layout = engine.layout(copy)
        activeTemplateId = template.id
        activeIsBuiltIn = template.builtIn
        prefs.saveWorkingDocument(copy)
        prefs.saveActiveTemplate(template.id, template.builtIn)
        screen = AppScreen.Home
    }

    fun newBlank(openEditor: Boolean = true) {
        val blank = BannerDocument.blank()
        document = blank
        layout = engine.layout(blank)
        activeTemplateId = null
        activeIsBuiltIn = false
        prefs.saveWorkingDocument(blank)
        prefs.saveActiveTemplate(null, false)
        screen = if (openEditor) AppScreen.Editor(BannerSide.LEFT) else AppScreen.Home
    }

    fun customTemplate(id: String?): BannerTemplate? = id?.let { templateRepo.findById(it, templateRepo.customTemplates()) }

    fun canQuickSave(): Boolean = !activeIsBuiltIn && activeTemplateId != null && customTemplate(activeTemplateId) != null

    /** Updates the active custom template; returns false when it no longer exists. */
    fun saveActiveCustom(): Boolean {
        val id = activeTemplateId ?: return false
        if (activeIsBuiltIn) return false
        val updated = templateRepo.update(id, document, document.name) ?: return false
        document = updated.document
        layout = engine.layout(document)
        prefs.saveWorkingDocument(document)
        return true
    }

    fun saveAsCustom(name: String): BannerTemplate {
        val template = templateRepo.saveNew(document, name)
        document = template.document
        layout = engine.layout(document)
        activeTemplateId = template.id
        activeIsBuiltIn = false
        prefs.saveWorkingDocument(document)
        prefs.saveActiveTemplate(template.id, false)
        historyRepo.add("保存模板", template.description, template.document)
        return template
    }

    /**
     * Bottom "删除": for an active custom template it removes the template while keeping
     * the current document as an unsaved draft; otherwise the UI resets the draft.
     */
    fun deleteActiveCustomTemplate(): Boolean {
        val id = activeTemplateId ?: return false
        if (activeIsBuiltIn) return false
        val deleted = templateRepo.delete(id)
        activeTemplateId = null
        activeIsBuiltIn = false
        prefs.saveActiveTemplate(null, false)
        prefs.saveWorkingDocument(document)
        return deleted
    }

    fun resetToActiveBuiltIn(): Boolean {
        val id = activeTemplateId ?: return false
        if (!activeIsBuiltIn) return false
        val template = BuiltInTemplates.ALL.firstOrNull { it.id == id } ?: return false
        val copy = template.document.freshCopy(template.name)
        document = copy
        layout = engine.layout(copy)
        prefs.saveWorkingDocument(copy)
        return true
    }

    fun resetToDefaultTemplate() {
        loadTemplate(defaultTemplate)
    }

    fun renameCustomTemplate(id: String, name: String): BannerTemplate? {
        val updated = templateRepo.rename(id, name) ?: return null
        if (!activeIsBuiltIn && activeTemplateId == id) {
            document = document.copy(name = updated.name)
            layout = engine.layout(document)
            prefs.saveWorkingDocument(document)
        }
        return updated
    }

    fun deleteCustomTemplate(id: String): Boolean {
        val deleted = templateRepo.delete(id)
        if (deleted && !activeIsBuiltIn && activeTemplateId == id) {
            activeTemplateId = null
            activeIsBuiltIn = false
            prefs.saveActiveTemplate(null, false)
            prefs.saveWorkingDocument(document)
        }
        return deleted
    }

    // ---------------------------------------------------------------- history
    fun historyEntries(): List<HistoryEntry> = historyRepo.entries()

    fun deleteHistory(id: String) {
        historyRepo.delete(id)
    }

    fun clearHistory() {
        historyRepo.clear()
    }

    fun restoreHistory(entry: HistoryEntry) {
        val copy = entry.document.freshCopy(entry.document.name)
        document = copy
        layout = engine.layout(copy)
        activeTemplateId = null
        activeIsBuiltIn = false
        prefs.saveWorkingDocument(copy)
        prefs.saveActiveTemplate(null, false)
        screen = AppScreen.Home
    }

    // ---------------------------------------------------------------- printer settings
    fun selectPrinter(name: String, mac: String) {
        prefs.savePrinter(name, mac)
        printerName = name
        printerMac = mac
    }

    fun clearPrinter() {
        prefs.clearPrinter()
        printerName = null
        printerMac = null
    }

    fun setProtocol(id: String) {
        prefs.saveProtocol(id)
        protocolId = id
    }

    fun currentPrintSettings(): PrintSettings = PrintSettings(
        retries = prefs.printRetries(),
        connectTimeoutMs = prefs.connectTimeoutMs(),
        writeTimeoutMs = prefs.writeTimeoutMs(),
        releaseDelayMs = prefs.releaseDelayMs(),
        drainPauseMs = prefs.drainPauseMs()
    )

    fun savePrintSettings(retries: Int, connectTimeoutMs: Int, writeTimeoutMs: Int, releaseDelayMs: Int) {
        prefs.savePrintSettings(retries, connectTimeoutMs, writeTimeoutMs, releaseDelayMs)
    }

    // ---------------------------------------------------------------- queue
    fun enqueueCurrentDocument(): PrintRecord? {
        val record = queue.enqueueCurrentDocument(document, document.copies) ?: return null
        screen = AppScreen.Queue
        return record
    }

    fun enqueueConnectionTest(): PrintRecord? {
        val record = queue.enqueueConnectionTest() ?: return null
        screen = AppScreen.Queue
        return record
    }

    fun cancelQueueRecord(id: String): Boolean = queue.cancel(id)

    fun retryQueueRecord(id: String): PrintRecord? {
        val record = queue.retry(id) ?: return null
        screen = AppScreen.Queue
        return record
    }

    fun clearFinishedQueueRecords(): Int = queue.clearFinished()

    // ---------------------------------------------------------------- PNG export
    fun exportPng(onResult: (ExportOutcome) -> Unit) {
        val snapshot = document
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    val doc = snapshot.normalized()
                    val layout = LayoutEngine(AndroidGlyphMeasurer()).layout(doc)
                    if (layout.hasError) {
                        ExportOutcome(emptyList(), layout.left.diagnostics.error ?: layout.right.diagnostics.error ?: "排版错误")
                    } else {
                        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                        val base = PngExporter.sanitizeName(doc.name)
                        val paths = ArrayList<String>()
                        val sides = listOf("左联" to layout.left, "右联" to layout.right)
                        for ((label, plan) in sides) {
                            val bitmap = BannerRenderer.renderStripBitmap(plan, doc)
                            try {
                                val fileName = "${base}_${label}_$stamp.png"
                                paths.add(PngExporter.savePng(app, bitmap, fileName))
                            } finally {
                                bitmap.recycle()
                            }
                        }
                        ExportOutcome(paths)
                    }
                } catch (e: OutOfMemoryError) {
                    ExportOutcome(emptyList(), "内存不足，无法导出整幅 PNG")
                } catch (e: Throwable) {
                    ExportOutcome(emptyList(), e.message ?: "导出失败")
                }
            }
            onResult(outcome)
        }
    }

    fun sizeText(): String = "${Formats.oneDecimal(document.widthMm)}*${Formats.oneDecimal(document.heightMm)}"

    fun selectedLabel(): String = if (selectedSide == BannerSide.LEFT) "左联" else "右联"
}
