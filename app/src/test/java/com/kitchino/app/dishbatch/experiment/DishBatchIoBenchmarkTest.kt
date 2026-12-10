package com.kitchino.app.dishbatch.experiment

import com.kitchino.app.dishbatch.data.DiscountConfigFileSource
import com.kitchino.app.dishbatch.domain.DiscountConfig
import com.kitchino.app.experiment.TimeMeasurer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class DishBatchIoBenchmarkTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val fileCount = 64
    private val artificialIoDelayMs = 15L
    private fun prepareConfigFiles(): List<File> {
        val dir = tempFolder.newFolder("configs")
        val content = buildString {
            append("# Конфигурация скидок\n")
            append("writeoff=0.05\n")
            append("heavy=0.20\n")
            append("light=0.50\n")
        }
        return List(fileCount) { idx ->
            File(dir, "discounts_$idx.conf").apply { writeText(content) }
        }
    }
    private fun readSingleConfig(file: File): DiscountConfig {
        Thread.sleep(artificialIoDelayMs)
        return DiscountConfigFileSource(file).load()
    }
    private fun loadSync(files: List<File>): List<DiscountConfig> {
        return files.map { readSingleConfig(it) }
    }
    private fun loadConcurrent(files: List<File>, concurrency: Int): List<DiscountConfig> {
        val pool = Executors.newFixedThreadPool(concurrency)
        try {
            val tasks = files.map { file -> Callable { readSingleConfig(file) } }
            return pool.invokeAll(tasks).map { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    @Test
    fun syncAndConcurrentGiveSameResultAndMeasureThroughput() {
        val files = prepareConfigFiles()
        val syncResult = loadSync(files)
        val concResult = loadConcurrent(files, 8)
        assertEquals("Результаты синхронной и конкурентной загрузки должны совпадать", syncResult, concResult)

        val concurrencyLevels = listOf(4, 8, 16)
        val protocol = TimeMeasurer(warmup = 2, repeats = 5)
        protocol.variant("синхронно (k = 1)") {
            loadSync(files)
        }
        for (k in concurrencyLevels) {
            protocol.variant("конкурентно, k = $k") {
                loadConcurrent(files, k)
            }
        }
        protocol.run()

        val summary = StringBuilder()
        summary.append(
            String.format(
                Locale.ROOT,
                "%-24s %12s %16s %10s\n",
                "вариант", "медиана, мс", "опер./с", "ускорение"
            )
        )
        summary.append("-".repeat(66)).append('\n')
        val tSync = protocol.samples("синхронно (k = 1)").median
        for (label in protocol.labels()) {
            val med = protocol.samples(label).median
            val opsPerSec = if (med > 0.0) fileCount / (med / 1000.0) else 0.0
            val speedup = TimeMeasurer.speedup(tSync, med)
            summary.append(
                String.format(
                    Locale.ROOT,
                    "%-24s %12s %16s %10s\n",
                    label,
                    TimeMeasurer.format(med, 2),
                    TimeMeasurer.format(opsPerSec, 1),
                    TimeMeasurer.format(speedup, 2)
                )
            )
        }
        summary.append("-".repeat(66)).append('\n')
        summary.append("Источник задержки: чтение файлов ОС + моделирование ожидания $artificialIoDelayMs мс/файл\n")
        summary.append("Состояние кэша ФС: тёплый (файлы созданы перед серией в одной папке)\n")

        val conditions = TimeMeasurer.conditions() +
            "Файлов конфигурации: $fileCount, задержка на операцию: $artificialIoDelayMs мс\n"
        val title = "Р3. I/O-bound: синхронная и конкурентная загрузка файлов конфигурации (dishbatch)"

        protocol.print(title)
        println(summary.toString())
        protocol.save("pz04-dishbatch-io", title, conditions, summary.toString())
    }
}
