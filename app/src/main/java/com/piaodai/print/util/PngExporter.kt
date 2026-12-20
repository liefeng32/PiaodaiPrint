package com.piaodai.print.util

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.io.File

/** Writes 1:1 proof PNGs to Downloads/飘带打印 on Android 10+, with a safe fallback. */
object PngExporter {

    fun sanitizeName(name: String): String {
        val cleaned = name.trim().map { ch ->
            if (ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == '（' || ch == '）') ch else '_'
        }.joinToString("").trim('_')
        return cleaned.ifBlank { "飘带" }.take(32)
    }

    /** @return a user-readable location; throws on I/O failure. */
    fun savePng(context: Context, bitmap: Bitmap, fileName: String): String {
        val bytes = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)) {
            throw IllegalStateException("PNG 编码失败")
        }
        val data = bytes.toByteArray()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "image/png")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/飘带打印")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法在下载目录创建文件")
            try {
                resolver.openOutputStream(uri)?.use { it.write(data) }
                    ?: throw IllegalStateException("无法写入下载目录")
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            } catch (e: Throwable) {
                try {
                    resolver.delete(uri, null, null)
                } catch (_: Throwable) {
                }
                throw e
            }
            return "下载/飘带打印/$fileName"
        }

        // Android 8/9: public Downloads needs WRITE_EXTERNAL_STORAGE. If not granted, use
        // the app's external pictures directory and return its absolute path.
        val canWritePublic = ContextCompat.checkSelfPermission(
            context, Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        val dir = if (canWritePublic) {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "飘带打印")
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir, "飘带打印")
        }
        if (!dir.exists() && !dir.mkdirs()) throw IllegalStateException("无法创建导出目录")
        val file = File(dir, fileName)
        file.outputStream().use { it.write(data) }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
        return file.absolutePath
    }
}
