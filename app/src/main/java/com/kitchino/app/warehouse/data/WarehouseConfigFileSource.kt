package com.kitchino.app.warehouse.data

import com.kitchino.app.warehouse.domain.WarehouseConfig
import com.kitchino.app.warehouse.domain.WarehouseLimits
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader


class WarehouseConfigFileSource(private val file: File) {

    fun load(): WarehouseConfig {
        if (!file.exists() || !file.canRead()) {
            return WarehouseConfig(
                WarehouseLimits.DEFAULT,
                false,
                "Файл настроек склада отсутствует, применены пределы по умолчанию"
            )
        }

        val values = HashMap<String, Double>()
        val failedLine = try {
            read(values)
        } catch (e: IOException) {
            return WarehouseConfig(
                WarehouseLimits.DEFAULT,
                false,
                "Ошибка чтения файла настроек склада, применены пределы по умолчанию"
            )
        }

        if (failedLine != null) {
            return WarehouseConfig(
                WarehouseLimits.DEFAULT,
                false,
                "Строка $failedLine файла настроек склада повреждена, " +
                        "применены пределы по умолчанию"
            )
        }

        if (values.isEmpty()) {
            return WarehouseConfig(
                WarehouseLimits.DEFAULT,
                false,
                "Файл настроек склада пуст, применены пределы по умолчанию"
            )
        }

        val defaults = WarehouseLimits.DEFAULT
        val limits = WarehouseLimits(
            maxPortionsInStock = values[KEY_PORTIONS_IN_STOCK]?.toInt()
                ?: defaults.maxPortionsInStock,
            maxPortionsPerDay = values[KEY_PORTIONS_PER_DAY]?.toInt()
                ?: defaults.maxPortionsPerDay,
            maxStockKilograms = values[KEY_MAX_STOCK] ?: defaults.maxStockKilograms
        )

        if (!limits.isValid()) {
            return WarehouseConfig(
                WarehouseLimits.DEFAULT,
                false,
                "Пределы в файле настроек склада некорректны, применены значения по умолчанию"
            )
        }

        return WarehouseConfig(limits, true, null)
    }

    private fun read(values: MutableMap<String, Double>): Int? {
        file.inputStream().use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).useLines { lines ->
                lines.forEachIndexed { index, raw ->
                    val line = raw.trim()
                    if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
                    val sep = line.indexOf('=')
                    if (sep <= 0) return index + 1
                    val key = line.substring(0, sep).trim()
                    val value = line.substring(sep + 1).trim().toDoubleOrNull()
                    if (key !in KEYS || value == null) return index + 1
                    values[key] = value
                }
            }
        }
        return null
    }

    private companion object {
        const val KEY_PORTIONS_IN_STOCK = "max_portions_in_stock"
        const val KEY_PORTIONS_PER_DAY = "max_portions_per_day"
        const val KEY_MAX_STOCK = "max_stock_kilograms"
        val KEYS = setOf(KEY_PORTIONS_IN_STOCK, KEY_PORTIONS_PER_DAY, KEY_MAX_STOCK)
    }
}