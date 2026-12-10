package com.kitchino.app.dishbatch.diagnostics

import com.kitchino.app.dishbatch.data.DiscountConfigFileSource
import com.kitchino.app.dishbatch.domain.DiscountConfig
import com.kitchino.app.dishbatch.domain.DiscountConfigSource
import java.io.File

/**
 * Р2 ПР4 МДК.03.02. Механизм внесения отказов для источника конфигурации.
 *
 * Хранится в тестовом наборе исходников и в сборку поставки не входит.
 * По умолчанию отключён (delayMs = 0 — отказов нет, поведение совпадает
 * с базовым DiscountConfigFileSource).
 */

/** Класс отказа «задержка и таймаут»: источник отвечает с фиксированной паузой. */
class DelayingConfigSource(
    private val delegate: DiscountConfigSource,
    /** Задержка перед каждым чтением, мс. По умолчанию 0 — механизм отключён. */
    private val delayMs: Long = 0L
) : DiscountConfigSource {

    override fun load(): DiscountConfig {
        if (delayMs > 0) Thread.sleep(delayMs)
        return delegate.load()
    }
}

/**
 * Класс отказа «отказ или недоступность ресурса»: конфигурационный файл,
 * читаемый DiscountConfigFileSource, заменяется каталогом с тем же именем.
 * Реализуется средствами ОС в изолированном временном каталоге; механизм
 * возвращает файл в исходное состояние после проверки.
 */
object ResourceFaults {

    fun fileReplacedByDirectory(source: DiscountConfigFileSource, file: File): DiscountConfig {
        val content = file.readText()
        file.delete()
        val dir = File(file.absolutePath).apply { mkdirs() }
        val config = source.load()
        dir.delete()
        file.writeText(content)
        return config
    }
}
