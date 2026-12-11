package com.kitchino.app.warehouse.domain

const val REASON_CONSUME_RECIPE = "consume_recipe"
const val REASON_EXPIRED = "expired"
const val REASON_SUPPLY = "supply"

fun reasonLabel(reason: String): String {
    return when (reason) {
        REASON_CONSUME_RECIPE -> "Приготовление блюда"
        REASON_EXPIRED -> "Истёк срок годности"
        REASON_SUPPLY -> "Поставка"
        else -> reason
    }
}