package com.kitchino.app.dishbatch.diagnostics

import com.kitchino.app.dishbatch.domain.DiscountConfig
import com.kitchino.app.dishbatch.domain.DiscountConfigSource
import com.kitchino.app.dishbatch.domain.DiscountThresholds
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader

/**
 * Р3 ПР4 МДК.03.02. Изолированная копия участка (DiscountConfigFileSource).
 *
 * История: в эту копию был внесён учебный дефект — ранний выход на ветке
 * повреждённой строки без закрытия потока (утечка дескриптора, обнаружена
 * наблюдателем lsof, docs/quality/pz04/defect-issue.md). Дефект исправлен
 * исправлением первопричины: закрытие потока гарантировано на всех путях
 * через try/finally; регрессионный тест — DishBatchDefectRegressionTest.
 */
class DefectiveDiscountConfigSource(private val file: File) : DiscountConfigSource {

    override fun load(): DiscountConfig {
        if (!file.exists() || !file.canRead()) {
            return DiscountConfig(
                DiscountThresholds.DEFAULT, false,
                "Файл конфигурации скидок отсутствует или недоступен, применены пороги по умолчанию"
            )
        }
        val values = HashMap<String, Double>()
        val failedLine = try {
            read(values)
        } catch (e: IOException) {
            return DiscountConfig(
                DiscountThresholds.DEFAULT, false,
                "Ошибка чтения файла конфигурации скидок, применены пороги по умолчанию"
            )
        }
        val thresholds = thresholdsOf(values)
        if (!thresholds.isValid()) {
            return DiscountConfig(
                DiscountThresholds.DEFAULT, false,
                if (failedLine == null) {
                    "Файл конфигурации скидок повреждён, применены пороги по умолчанию"
                } else {
                    "Строка $failedLine файла конфигурации повреждена, применены пороги по умолчанию"
                }
            )
        }
        return DiscountConfig(thresholds, true, null)
    }

    private fun thresholdsOf(values: Map<String, Double>): DiscountThresholds = DiscountThresholds(
        values["writeoff"] ?: Double.NaN,
        values["heavy"] ?: Double.NaN,
        values["light"] ?: Double.NaN
    )

    private fun read(values: MutableMap<String, Double>): Int? {
        // Исправление первопричины (дефект «ранний выход без close» закрыт):
        // закрытие потока гарантировано на всех путях — try/finally.
        val reader = BufferedReader(InputStreamReader(file.inputStream(), Charsets.UTF_8))
        try {
            var index = 0
            for (raw in reader.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) { index++; continue }
                val sep = line.indexOf('=')
                if (sep <= 0) return index + 1
                val key = line.substring(0, sep).trim()
                val value = line.substring(sep + 1).trim().toDoubleOrNull()
                if (key !in setOf("writeoff", "heavy", "light") || value == null) {
                    return index + 1
                }
                values[key] = value
                index++
            }
            return if (setOf("writeoff", "heavy", "light").all { it in values }) null else 0
        } finally {
            reader.close()
        }
    }
}
