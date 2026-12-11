package com.kitchino.app.warehouse.domain

import kotlin.math.abs

const val MAX_STOCK_KILOGRAMS = 100.0

fun maxStockFor(unit: String, maxKilograms: Double = MAX_STOCK_KILOGRAMS): Double {
    return when (unit.trim().lowercase()) {
        "г", "гр", "грамм", "мл" -> maxKilograms * 1000.0
        "кг", "л" -> maxKilograms
        else -> 1000.0
    }
}

fun formatQuantity(value: Double, unit: String): String {
    val trimmedUnit = unit.trim()
    val rounded = (value * 100).toLong() / 100.0
    return when (trimmedUnit.lowercase()) {
        "г", "гр", "грамм" ->
            if (rounded >= 1000.0) {
                "${trimNumber(rounded / 1000.0)} кг"
            } else {
                "${trimNumber(rounded)} г"
            }
        "мл" ->
            if (rounded >= 1000.0) {
                "${trimNumber(rounded / 1000.0)} л"
            } else {
                "${trimNumber(rounded)} мл"
            }
        else -> "${trimNumber(rounded)} $trimmedUnit"
    }
}

fun formatSignedQuantity(value: Double, unit: String): String {
    val sign = if (value < 0.0) "-" else "+"
    return sign + formatQuantity(abs(value), unit)
}

private fun trimNumber(value: Double): String {
    val scaled = (value * 100).toLong() / 100.0
    return if (scaled % 1.0 == 0.0) {
        scaled.toLong().toString()
    } else {
        scaled.toString().replace('.', ',')
    }
}