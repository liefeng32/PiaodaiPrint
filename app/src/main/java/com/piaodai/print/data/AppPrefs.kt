package com.piaodai.print.data

import android.content.Context
import android.content.SharedPreferences
import com.piaodai.print.model.BannerDocument
import com.piaodai.print.model.JsonCodec

/**
 * Single SharedPreferences-backed store for the working draft and device/print settings.
 * Small JSON blobs are fine here (dozens of documents, not megabytes).
 */
class AppPrefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- working draft
    fun loadWorkingDocument(): BannerDocument? =
        JsonCodec.documentFromJsonString(sp.getString(KEY_WORKING_DOC, null))

    fun saveWorkingDocument(doc: BannerDocument) {
        sp.edit().putString(KEY_WORKING_DOC, JsonCodec.documentToJsonString(doc)).apply()
    }

    fun activeTemplateId(): String? = sp.getString(KEY_ACTIVE_TEMPLATE, null)

    fun activeTemplateIsBuiltIn(): Boolean = sp.getBoolean(KEY_ACTIVE_BUILTIN, false)

    fun saveActiveTemplate(id: String?, builtIn: Boolean) {
        sp.edit()
            .putString(KEY_ACTIVE_TEMPLATE, id)
            .putBoolean(KEY_ACTIVE_BUILTIN, builtIn)
            .apply()
    }

    // ---------------------------------------------------------------- printer
    fun printerMac(): String? = sp.getString(KEY_PRINTER_MAC, null)?.ifBlank { null }

    fun printerName(): String? = sp.getString(KEY_PRINTER_NAME, null)?.ifBlank { null }

    fun savePrinter(name: String, mac: String) {
        sp.edit().putString(KEY_PRINTER_NAME, name).putString(KEY_PRINTER_MAC, mac).apply()
    }

    fun clearPrinter() {
        sp.edit().remove(KEY_PRINTER_NAME).remove(KEY_PRINTER_MAC).apply()
    }

    fun protocolId(): String {
        if (!sp.getBoolean(KEY_PROTOCOL_MIGRATED, false)) {
            val current = sp.getString(KEY_PROTOCOL, null)
            // Older builds defaulted to CPCL, which is not the FD4022 protocol.
            val replaceLegacyDefault = current == null || current == "cpcl_eg"
            sp.edit()
                .putBoolean(KEY_PROTOCOL_MIGRATED, true)
                .apply { if (replaceLegacyDefault) putString(KEY_PROTOCOL, DEFAULT_PROTOCOL) }
                .apply()
            if (replaceLegacyDefault) return DEFAULT_PROTOCOL
            if (current != null) return current
        }
        return sp.getString(KEY_PROTOCOL, DEFAULT_PROTOCOL) ?: DEFAULT_PROTOCOL
    }

    fun saveProtocol(id: String) {
        sp.edit().putString(KEY_PROTOCOL, id).putBoolean(KEY_PROTOCOL_MIGRATED, true).apply()
    }

    // ---------------------------------------------------------------- print stability settings
    fun printRetries(): Int = sp.getInt(KEY_RETRIES, 3).coerceIn(1, 6)

    fun connectTimeoutMs(): Int = sp.getInt(KEY_CONNECT_TIMEOUT, 12_000).coerceIn(3_000, 60_000)

    fun writeTimeoutMs(): Int = sp.getInt(KEY_WRITE_TIMEOUT, 150_000).coerceIn(10_000, 600_000)

    fun releaseDelayMs(): Int = sp.getInt(KEY_RELEASE_DELAY, 450).coerceIn(0, 5_000)

    fun drainPauseMs(): Int = sp.getInt(KEY_DRAIN_PAUSE, 350).coerceIn(0, 5_000)

    fun savePrintSettings(retries: Int, connectTimeoutMs: Int, writeTimeoutMs: Int, releaseDelayMs: Int) {
        sp.edit()
            .putInt(KEY_RETRIES, retries.coerceIn(1, 6))
            .putInt(KEY_CONNECT_TIMEOUT, connectTimeoutMs.coerceIn(3_000, 60_000))
            .putInt(KEY_WRITE_TIMEOUT, writeTimeoutMs.coerceIn(10_000, 600_000))
            .putInt(KEY_RELEASE_DELAY, releaseDelayMs.coerceIn(0, 5_000))
            .apply()
    }

    fun onboardingShown(): Boolean = sp.getBoolean(KEY_ONBOARDING, false)

    fun setOnboardingShown() {
        sp.edit().putBoolean(KEY_ONBOARDING, true).apply()
    }

    companion object {
        const val PREFS_NAME = "piaodai_print_prefs"
        const val DEFAULT_PROTOCOL = "nmark_topix"
        private const val KEY_WORKING_DOC = "working_document"
        private const val KEY_ACTIVE_TEMPLATE = "active_template_id"
        private const val KEY_ACTIVE_BUILTIN = "active_template_builtin"
        private const val KEY_PRINTER_MAC = "printer_mac"
        private const val KEY_PRINTER_NAME = "printer_name"
        private const val KEY_PROTOCOL = "protocol_id"
        private const val KEY_PROTOCOL_MIGRATED = "protocol_migrated_to_nmark"
        private const val KEY_RETRIES = "print_retries"
        private const val KEY_CONNECT_TIMEOUT = "connect_timeout"
        private const val KEY_WRITE_TIMEOUT = "write_timeout"
        private const val KEY_RELEASE_DELAY = "release_delay"
        private const val KEY_DRAIN_PAUSE = "drain_pause"
        private const val KEY_ONBOARDING = "onboarding_shown"
    }
}
