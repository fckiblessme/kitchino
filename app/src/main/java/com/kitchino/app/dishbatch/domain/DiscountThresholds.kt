package com.kitchino.app.dishbatch.domain

data class DiscountThresholds(
    val writeoff: Double,
    val heavy: Double,
    val light: Double
) {
    fun isValid(): Boolean =
        writeoff >= 0.0 && writeoff < heavy && heavy < light && light <= 1.0

    fun writeoffPercentText(): String = percentText(writeoff)

    fun heavyPercentText(): String = percentText(heavy)

    fun lightPercentText(): String = percentText(light)

    private fun percentText(value: Double): String {
        val rounded = Math.round(value * TENTHS_OF_PERCENT) / TENTHS_PER_PERCENT
        return if (rounded == Math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
    }

    companion object {
        private const val TENTHS_OF_PERCENT = 1000.0
        private const val TENTHS_PER_PERCENT = 10.0

        val DEFAULT = DiscountThresholds(0.05, 0.20, 0.50)
    }
}
