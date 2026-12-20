package com.piaodai.print.data

import android.content.Context
import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.HistoryEntry
import com.piaodai.print.model.JsonCodec

/** Save/print history snapshots.  Used by the "历史记录" button and the queue worker. */
class HistoryRepository(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences(AppPrefs.PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun entries(): List<HistoryEntry> =
        JsonCodec.historyFromJsonString(sp.getString(KEY_HISTORY, null))

    @Synchronized
    fun add(action: String, detail: String, document: BannerDocument): HistoryEntry {
        val entry = HistoryEntry(
            action = action,
            detail = detail,
            document = document.copy(),
            createdAt = System.currentTimeMillis()
        )
        val list = (listOf(entry) + entries()).take(MAX_ENTRIES)
        sp.edit().putString(KEY_HISTORY, JsonCodec.historyToJsonString(list)).apply()
        return entry
    }

    @Synchronized
    fun delete(id: String) {
        val list = entries().filterNot { it.id == id }
        sp.edit().putString(KEY_HISTORY, JsonCodec.historyToJsonString(list)).apply()
    }

    @Synchronized
    fun clear() {
        sp.edit().remove(KEY_HISTORY).apply()
    }

    companion object {
        private const val KEY_HISTORY = "history_entries"
        private const val MAX_ENTRIES = 60
    }
}
