package com.kitchino.app.dishbatch.diagnostics

import com.kitchino.app.dishbatch.data.DiscountConfigFileSource
import com.kitchino.app.dishbatch.domain.DiscountConfig
import com.kitchino.app.dishbatch.domain.DiscountConfigSource
import com.kitchino.app.dishbatch.domain.DiscountThresholds
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader

/**
 * Р3 ПР4 МДК.03.02. Изолированная копия участка (DiscountConfigFileSource)
 * с ВНЕСЁННЫМ УЧЕБНЫМ ДЕФЕКТОМ для полного цикла работы с дефектом.
 *
 * УЧЕБНЫЙ ДЕФЕКТ (не входит в расчёт по Миллсу): поток чтения закрывается
 * только на успешном пути; на ветке «повреждённая строка» происходит ранний
 * выход без close(), и дескриптор файла остаётся незакрытым.
 *
 * В боевой DiscountConfigFileSource дефект не вносится; копия существует
 * только в тестовых исходниках.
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
        // УЧЕБНЫЙ ДЕФЕКТ: вместо use{} поток закрывается вручную только на
        // успешном пути; ранний выход на ветке повреждённой строки оставляет
        // дескриптор открытым.
        val reader = BufferedReader(InputStreamReader(file.inputStream(), Charsets.UTF_8))
        var index = 0
        for (raw in reader.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) { index++; continue }
            val sep = line.indexOf('=')
            if (sep <= 0) { reader.close(); return index + 1 }
            val key = line.substring(0, sep).trim()
            val value = line.substring(sep + 1).trim().toDoubleOrNull()
            if (key !in setOf("writeoff", "heavy", "light") || value == null) {
                // УЧЕБНЫЙ ДЕФЕКТ: ранний выход без close() — дескриптор файла
                // остаётся незакрытым (в оригинале use{} закрывает на всех путях)
                return index + 1
            }
            values[key] = value
            index++
        }
        reader.close()
        return if (setOf("writeoff", "heavy", "light").all { it in values }) null else 0
    }
}
