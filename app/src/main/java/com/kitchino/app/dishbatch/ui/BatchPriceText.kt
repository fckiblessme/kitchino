package com.kitchino.app.dishbatch.ui

import java.math.BigDecimal
import java.math.RoundingMode

internal fun calculateBatchUnitPrice(
    basePriceKopecks: Long?,
    appliedDiscountPercent: Double?
) : Long? {
    val base = basePriceKopecks ?: return null
    val percent = appliedDiscountPercent ?: 0.0
    if(base < 0 || !percent.isFinite() || percent !in 0.0..100.0){ return null}

    return BigDecimal.valueOf(base)
        .multiply(BigDecimal.ONE.subtract(BigDecimal.valueOf(percent).movePointLeft(2)))
        .setScale(0, RoundingMode.HALF_UP).longValueExact()

}

internal fun formatBatchPrice(priceKopecks: Long?,
                              appliedDiscountPercent: Double? = null): String {
    if (priceKopecks == null) return "Цена не задана"
    fun rubles(kopecks: Long): String =
        BigDecimal.valueOf(kopecks, 2).toPlainString().replace('.', ',')
    val percent = appliedDiscountPercent
    if (percent == null || percent == 0.0){
        return "Цена: ${rubles(priceKopecks)} Р за порцию"
    }

    if(!percent.isFinite() || percent < 0 || percent > 100){
        return "Некорректная скидка"
    }

    val discountedKopecks = calculateBatchUnitPrice(priceKopecks, percent) ?: return "Некорректная цена или скидка"

    return "Со скидкой: ${rubles(discountedKopecks)} Р за порцию\n" +
            "Без скидки: ${rubles(priceKopecks)} Р"
}
