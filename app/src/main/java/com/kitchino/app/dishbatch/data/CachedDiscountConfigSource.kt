package com.kitchino.app.dishbatch.data

import com.kitchino.app.dishbatch.domain.DiscountConfig
import com.kitchino.app.dishbatch.domain.DiscountConfigSource

/**
 * Кэширующая обёртка над DiscountConfigSource (альтернатива для Р6 по CR-001):
 * читает и разбирает файл конфигурации один раз и хранит результат в памяти.
 */
class CachedDiscountConfigSource(
    private val delegate: DiscountConfigSource
) : DiscountConfigSource {

    @Volatile
    private var cached: DiscountConfig? = null

    override fun load(): DiscountConfig {
        val current = cached
        if (current != null) return current
        synchronized(this) {
            val secondCheck = cached
            if (secondCheck != null) return secondCheck
            val loaded = try {
                delegate.load()
            } catch (e: Exception) {
                throw e
            }
            cached = loaded
            return loaded
        }
    }

    fun invalidate() {
        cached = null
    }
}
