package com.kitchino.app.dishbatch.experiment

import com.kitchino.app.dishbatch.data.CachedDiscountConfigSource
import com.kitchino.app.dishbatch.data.DiscountConfigFileSource
import com.kitchino.app.dishbatch.domain.DiscountConfigSource
import com.kitchino.app.dishbatch.domain.DiscountDecision
import com.kitchino.app.dishbatch.domain.ExpiryDiscountDecision
import com.kitchino.app.experiment.DishBatchProcessing
import com.kitchino.app.experiment.TimeMeasurer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale

class DishBatchMechanismTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val now = 1_766_000_000_000L
    private val batchCount = 2_000

    private fun prepareConfFile(): File {
        val file = tempFolder.newFile("discounts.conf")
        file.writeText(
            """
            # Пороги скидок CR-001
            writeoff=0.05
            heavy=0.20
            light=0.50
            """.trimIndent()
        )
        return file
    }

    private fun evaluateAll(
        tasks: List<DishBatchProcessing.BatchTask>,
        configSource: DiscountConfigSource
    ): List<DiscountDecision> {
        val out = ArrayList<DiscountDecision>(tasks.size)
        for (i in tasks.indices) {
            val cfg = configSource.load()
            val provider = ExpiryDiscountDecision(cfg.thresholds)
            out.add(provider.recommendAction(tasks[i].batch, now))
        }
        return out
    }

    @Test
    fun baselineVsCachedConfigSource() {
        val confFile = prepareConfFile()
        val tasks = DishBatchProcessing.buildBatches(count = batchCount, seed = 42L, nowMillis = now)

        val fileSource = DiscountConfigFileSource(confFile)
        val cachedSource = CachedDiscountConfigSource(DiscountConfigFileSource(confFile))

        // Проверка корректности: оба источника дают одинаковые решения
        val baselineDecisions = evaluateAll(tasks, fileSource)
        val cachedDecisions = evaluateAll(tasks, cachedSource)
        assertEquals("Решения с кэшем и без кэша должны совпадать", baselineDecisions, cachedDecisions)

        val protocol = TimeMeasurer(warmup = 2, repeats = 5)
        protocol.variant("базовая линия (чтение файла)") {
            evaluateAll(tasks, fileSource)
        }
        protocol.variant("альтернатива (кэш в памяти)") {
            cachedSource.invalidate()
            evaluateAll(tasks, cachedSource)
        }
        protocol.run()

        val tBase = protocol.samples("базовая линия (чтение файла)").median
        val tCached = protocol.samples("альтернатива (кэш в памяти)").median
        val reductionPct = if (tBase > 0.0) (tBase - tCached) / tBase * 100.0 else 0.0
        val speedup = TimeMeasurer.speedup(tBase, tCached)

        val notes = buildString {
            append(String.format(Locale.ROOT, "Базовая линия (медиана): %.3f мс\n", tBase))
            append(String.format(Locale.ROOT, "Альтернатива с кэшем (медиана): %.3f мс\n", tCached))
            append(String.format(Locale.ROOT, "Сокращение времени: %.2f%% (ускорение в %.2f раза)\n", reductionPct, speedup))
        }

        val conditions = TimeMeasurer.conditions() +
            "Партий: $batchCount, файл: discounts.conf (CR-001)\n"
        val title = "Р5, Р6. Механизм зоны (CR-001): чтение discounts.conf с диска против кэша в памяти"

        protocol.print(title)
        println(notes)
        protocol.save("pz04-dishbatch-mechanism", title, conditions, notes)
    }
}
