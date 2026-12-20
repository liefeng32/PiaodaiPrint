package com.piaodai.print.data

import android.content.Context
import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.BannerTemplate
import com.piaodai.print.model.JsonCodec
import com.piaodai.print.model.freshCopy

/** Built-in presets plus user templates stored as JSON. All mutations are synchronous. */
class TemplateRepository(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences(AppPrefs.PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun customTemplates(): List<BannerTemplate> =
        JsonCodec.templatesFromJsonString(sp.getString(KEY_CUSTOM_TEMPLATES, null))

    fun builtInTemplates(): List<BannerTemplate> = BuiltInTemplates.ALL

    fun findById(id: String?, custom: List<BannerTemplate> = customTemplates()): BannerTemplate? {
        if (id.isNullOrBlank()) return null
        return BuiltInTemplates.ALL.firstOrNull { it.id == id } ?: custom.firstOrNull { it.id == id }
    }

    /** Saves a new custom template, returning the stored instance with its generated id. */
    @Synchronized
    fun saveNew(document: BannerDocument, name: String): BannerTemplate {
        val list = customTemplates().toMutableList()
        val cleanName = name.trim().ifBlank { "未命名模板" }
        val now = System.currentTimeMillis()
        val storedDoc = document.freshCopy(cleanName).copy(updatedAt = now)
        val template = BannerTemplate(
            id = "custom-" + java.util.UUID.randomUUID(),
            name = cleanName,
            description = summaryOf(storedDoc),
            builtIn = false,
            document = storedDoc,
            updatedAt = now
        )
        list.add(0, template)
        persist(list)
        return template
    }

    /** Overwrites an existing custom template; returns null if it no longer exists. */
    @Synchronized
    fun update(id: String, document: BannerDocument, name: String): BannerTemplate? {
        val list = customTemplates().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val cleanName = name.trim().ifBlank { "未命名模板" }
        val now = System.currentTimeMillis()
        val storedDoc = document.copy(name = cleanName, updatedAt = now)
        val updated = list[idx].copy(
            name = cleanName,
            description = summaryOf(storedDoc),
            document = storedDoc,
            updatedAt = now
        )
        list[idx] = updated
        persist(list)
        return updated
    }

    @Synchronized
    fun rename(id: String, newName: String): BannerTemplate? {
        val list = customTemplates().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val cleanName = newName.trim().ifBlank { "未命名模板" }
        val old = list[idx]
        val updated = old.copy(
            name = cleanName,
            description = summaryOf(old.document),
            document = old.document.copy(name = cleanName, updatedAt = System.currentTimeMillis()),
            updatedAt = System.currentTimeMillis()
        )
        list[idx] = updated
        persist(list)
        return updated
    }

    @Synchronized
    fun delete(id: String): Boolean {
        val list = customTemplates().toMutableList()
        val removed = list.removeAll { it.id == id }
        if (removed) persist(list)
        return removed
    }

    private fun persist(list: List<BannerTemplate>) {
        sp.edit().putString(KEY_CUSTOM_TEMPLATES, JsonCodec.templatesToJsonString(list)).apply()
    }

    fun summaryOf(doc: BannerDocument): String {
        val left = doc.left.resolvedTitle().ifBlank { "（空标题）" }
        val rightGroups = doc.right.groups
        val sample = rightGroups.firstOrNull { it.members.isNotEmpty() }?.members?.take(2)
            ?.joinToString("、") { listOf(it.relation, it.name).filter(String::isNotBlank).joinToString(" ") }
            .orEmpty().ifBlank { "（空落款）" }
        return "$left · $sample"
    }

    companion object {
        private const val KEY_CUSTOM_TEMPLATES = "custom_templates"
    }
}
