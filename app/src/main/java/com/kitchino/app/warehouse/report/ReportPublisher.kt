package com.kitchino.app.warehouse.report

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.IOException

object ReportPublisher {

    private const val MIME_CSV = "text/csv"

    const val PUBLIC_FOLDER = "Kitchino"

    fun publish(context: Context, file: File): PublishedReport? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Log.w("WarehouseDiag", "Публичная папка «Документы» доступна только с Android 10")
            return null
        }
        return try {
            insertToDocuments(context, file)
        } catch (e: IOException) {
            Log.e("WarehouseDiag", "Не удалось опубликовать отчёт: ${e.message}")
            null
        } catch (e: SecurityException) {
            Log.e("WarehouseDiag", "Нет доступа к «Документам»: ${e.message}")
            null
        }
    }

    private fun insertToDocuments(context: Context, file: File): PublishedReport? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_CSV)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOCUMENTS}/$PUBLIC_FOLDER"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val collection = MediaStore.Files.getContentUri("external")
        val uri: Uri = resolver.insert(collection, values) ?: return null

        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IOException("Не удалось открыть поток записи")
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
            return PublishedReport(
                displayPath = "${Environment.DIRECTORY_DOCUMENTS}/$PUBLIC_FOLDER/${file.name}",
                uri = uri
            )
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}

data class PublishedReport(
    val displayPath: String,
    val uri: Uri
)