package com.kitchino.app.dishbatch.experiment

import com.kitchino.app.experiment.DishBatchProcessing
import com.kitchino.app.experiment.TimeMeasurer
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.time.Clock.System.now

class DishBatchCpuBenchmarkTest {

    private val now = 1_766_000_000_000L
    private val batchCount = 50_000
    private val passes = 10

    @Test
    fun sequentialAndParallelVersionsGiveSameResult() {
        val tasks = DishBatchProcessing.buildBatches(count = 5_000, seed = 42L, nowMillis = now)
        val expected = DishBatchProcessing.calculateSequential(tasks, now)
        val processors = Runtime.getRuntime().availableProcessors()
        val pValues = listOf(2, 4, processors).distinct().filter { it >= 2 }

        for (p in pValues) {
            val actual = DishBatchProcessing.calculateParallel(tasks, now, p)
            assertTrue(
                "Результаты не совпали при p = $p",
                DishBatchProcessing.sameResult(expected, actual)
            )
        }
    }

    @Test
    fun measurementSeries() {
        val tasks = DishBatchProcessing.buildBatches(count = batchCount, seed = 42L, nowMillis = now)
        val processors = Runtime.getRuntime().availableProcessors()
        val pValues = listOf(2, 4, processors).distinct().filter { it >= 2 }

        val protocol = TimeMeasurer(warmup = 3, repeats = 5)
        protocol.variant("последовательная версия") {
            for (pass in 0 until passes) {
                DishBatchProcessing.calculateSequential(tasks, now)
            }
        }
        for (p in pValues) {
            protocol.variant("параллельная, p = $p") {
                for (pass in 0 until passes) {
                    DishBatchProcessing.calculateParallel(tasks, now, p)
                }
            }
        }
        protocol.run()

        val t1 = protocol.samples("последовательная версия").median
        val summary = StringBuilder()
        summary.append(
            String.format(
                Locale.ROOT,
                "%-14s %10s %8s %8s %8s %12s\n",
                "вариант", "медиана", "S", "E", "f", "предел 1/f"
            )
        )
        summary.append("-".repeat(64)).append('\n')
        for (p in pValues) {
            val tp = protocol.samples("параллельная, p = $p").median
            val s = TimeMeasurer.speedup(t1, tp)
            val e = TimeMeasurer.efficiency(s, p)
            val f = TimeMeasurer.sequentialShare(s, p)
            val limit = TimeMeasurer.amdahlLimit(f)
            summary.append(
                String.format(
                    Locale.ROOT,
                    "%-14s %10s %8s %7.1f%% %8s %12s\n",
                    "p = $p",
                    TimeMeasurer.format(tp, 2),
                    TimeMeasurer.format(s, 2),
                    e * 100.0,
                    TimeMeasurer.format(f, 3),
                    TimeMeasurer.format(limit, 1)
                )
            )
        }
        summary.append("-".repeat(64)).append('\n')
        summary.append("S = T1 / Tp, E = S / p, f = (1/S - 1/p) / (1 - 1/p), предел = 1/f\n")
        summary.append("T1 — медиана отдельной последовательной версии\n")

        val conditions = TimeMeasurer.conditions() +
            "Входные данные: партий $batchCount, seed = 42, проходов в одном замере: $passes\n"
        val title = "Р1, Р2. CPU-bound: пакетный расчёт решений о скидках (dishbatch)"

        protocol.print(title)
        println(summary.toString())
        protocol.save("pz04-dishbatch-cpu", title, conditions, summary.toString())
    }
}
