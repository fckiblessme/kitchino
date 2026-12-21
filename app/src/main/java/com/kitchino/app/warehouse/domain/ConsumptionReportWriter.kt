package com.kitchino.app.warehouse.domain

import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

class ConsumptionReportWriter(
    private val reportDir: File,
    private val targetFileFactory: (String) -> File = { name -> File(reportDir, name) },
    private val openWriter: (File) -> java.io.Writer = { file -> file.bufferedWriter() },
    private val onPublished: (File) -> String? = { null }
) {

    fun write(rows: List<ReportRow>): ReportWriteResult {
        if (rows.isEmpty()) {
            return ReportWriteResult.Error("Нет данных для отчета")
        }
        if (!reportDir.exists() && !reportDir.mkdirs()) {
            return ReportWriteResult.Error("Каталог отчета недоступен: ${reportDir.absolutePath}")
        }
        val file = targetFileFactory(
            "consumption_report_${System.currentTimeMillis()}_${writeSequence.incrementAndGet()}.csv"
        )
        var published = false
        return try {
            openWriter(file).use { out ->
                out.appendLine("ingredient;amount;timestamp")
                rows.forEach { r ->
                    out.appendLine("${escapeCsv(r.ingredient)};${r.amount};${r.timestamp}")
                }
            }
            published = true
            val visiblePath = onPublished(file) ?: file.absolutePath
            ReportWriteResult.Ok(visiblePath)
        } catch (e: IOException) {
            ReportWriteResult.Error("Ошибка записи отчета: ${e.message}")
        } catch (e: SecurityException) {
            ReportWriteResult.Error("Доступ к каталогу отчета запрещен: ${e.message}")
        } finally {
            if (!published) {
                file.delete()
            }
        }
    }

    private fun escapeCsv(value: String): String {
        val sanitized = value
            .replace("\r\n", " ")
            .replace('\n', ' ')
            .replace('\r', ' ')
        return if (sanitized.contains(';') || sanitized.contains('"')) {
            "\"" + sanitized.replace("\"", "\"\"") + "\""
        } else {
            sanitized
        }
    }

    private companion object {
        val writeSequence = AtomicLong(0L)
    }
}

data class ReportRow(
    val ingredient: String,
    val amount: Double,
    val timestamp: Long
)

sealed interface ReportWriteResult {
    data class Ok(val path: String) : ReportWriteResult
    data class Error(val message: String) : ReportWriteResult
}