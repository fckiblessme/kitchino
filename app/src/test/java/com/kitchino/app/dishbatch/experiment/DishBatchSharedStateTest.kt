package com.kitchino.app.dishbatch.experiment

import com.kitchino.app.dishbatch.data.DecisionType
import com.kitchino.app.dishbatch.domain.DiscountDecision
import com.kitchino.app.experiment.DishBatchProcessing
import com.kitchino.app.experiment.TimeMeasurer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class DishBatchSharedStateTest {

    private val now = 1_766_000_000_000L
    private val threads = 8
    private val batchesPerThread = 25_000
    private val expectedTotal = threads * batchesPerThread

    private class SharedCounters {
        var writeoff = 0
        var heavy = 0
        var light = 0
        var noAction = 0

        fun recordUnsafe(decision: DiscountDecision) {
            when (decision.decisionType) {
                DecisionType.WRITE_OFF -> {
                    val tmp = writeoff
                    Thread.yield()
                    writeoff = tmp + 1
                }
                DecisionType.DISCOUNT -> if ((decision.discountPercent ?: 0.0) >= 50.0) {
                    val tmp = heavy
                    Thread.yield()
                    heavy = tmp + 1
                } else {
                    val tmp = light
                    Thread.yield()
                    light = tmp + 1
                }
                DecisionType.NO_ACTION -> {
                    val tmp = noAction
                    Thread.yield()
                    noAction = tmp + 1
                }
            }
        }
        @Synchronized
        fun recordLocked(decision: DiscountDecision) {
            when (decision.decisionType) {
                DecisionType.WRITE_OFF -> writeoff++
                DecisionType.DISCOUNT -> if ((decision.discountPercent ?: 0.0) >= 50.0) heavy++ else light++
                DecisionType.NO_ACTION -> noAction++
            }
        }

        fun total(): Int = writeoff + heavy + light + noAction
    }

    private fun runUnsafe(tasks: List<DishBatchProcessing.BatchTask>): Int {
        val counters = SharedCounters()
        val pool = Executors.newFixedThreadPool(threads)
        try {
            val chunk = tasks.size / threads
            val jobs = List(threads) { w ->
                Callable {
                    val from = w * chunk
                    val to = from + chunk
                    val localList = DishBatchProcessing.calculateSequential(tasks.subList(from, to), now)
                    for (d in localList) counters.recordUnsafe(d)
                }
            }
            pool.invokeAll(jobs).forEach { it.get() }
            return counters.total()
        } finally {
            pool.shutdown()
        }
    }

    private fun runLocked(tasks: List<DishBatchProcessing.BatchTask>): Int {
        val counters = SharedCounters()
        val pool = Executors.newFixedThreadPool(threads)
        try {
            val chunk = tasks.size / threads
            val jobs = List(threads) { w ->
                Callable {
                    val from = w * chunk
                    val to = from + chunk
                    val localList = DishBatchProcessing.calculateSequential(tasks.subList(from, to), now)
                    for (d in localList) counters.recordLocked(d)
                }
            }
            pool.invokeAll(jobs).forEach { it.get() }
            return counters.total()
        } finally {
            pool.shutdown()
        }
    }

    private fun runLocalCounters(tasks: List<DishBatchProcessing.BatchTask>): Int {
        val pool = Executors.newFixedThreadPool(threads)
        try {
            val chunk = tasks.size / threads
            val jobs = List(threads) { w ->
                Callable {
                    val from = w * chunk
                    val to = from + chunk
                    var writeoff = 0
                    var heavy = 0
                    var light = 0
                    var noAction = 0
                    val localList = DishBatchProcessing.calculateSequential(tasks.subList(from, to), now)
                    for (d in localList) {
                        when (d.decisionType) {
                            DecisionType.WRITE_OFF -> writeoff++
                            DecisionType.DISCOUNT -> if ((d.discountPercent ?: 0.0) >= 50.0) heavy++ else light++
                            DecisionType.NO_ACTION -> noAction++
                        }
                    }
                    intArrayOf(writeoff, heavy, light, noAction)
                }
            }
            val futures = pool.invokeAll(jobs)
            var sum = 0
            for (f in futures) {
                val counts = f.get()
                sum += counts[0] + counts[1] + counts[2] + counts[3]
            }
            return sum
        } finally {
            pool.shutdown()
        }
    }

    @Test
    fun reproduceRaceVerifyFixAndMeasureSyncCost() {
        val tasks = DishBatchProcessing.buildBatches(count = expectedTotal, seed = 42L, nowMillis = now)
        val runs = 20

        var raceFailures = 0
        var lastUnsafeTotal = 0
        for (i in 0 until runs) {
            lastUnsafeTotal = runUnsafe(tasks)
            if (lastUnsafeTotal != expectedTotal) raceFailures++
        }
        assertTrue("Ожидалось проявление гонки (нарушение инварианта sum == $expectedTotal)", raceFailures > 0)

        var lockedOk = 0
        var localOk = 0
        for (i in 0 until runs) {
            if (runLocked(tasks) == expectedTotal) lockedOk++
            if (runLocalCounters(tasks) == expectedTotal) localOk++
        }
        assertEquals("Вариант с блокировкой должен соблюдать инвариант", runs, lockedOk)
        assertEquals("Вариант с локальными счётчиками должен соблюдать инвариант", runs, localOk)

        // Стоимость синхронизации сравнивается только между корректными вариантами
        val protocol = TimeMeasurer(warmup = 2, repeats = 5)
        protocol.variant("с блокировкой (synchronized)") {
            runLocked(tasks)
        }
        protocol.variant("локальные счётчики") {
            runLocalCounters(tasks)
        }
        protocol.run()

        val tLocked = protocol.samples("с блокировкой (synchronized)").median
        val tLocal = protocol.samples("локальные счётчики").median
        val ratio = if (tLocal > 0.0) tLocked / tLocal else Double.NaN
        val costMs = tLocked - tLocal

        val notes = buildString {
            append("Инвариант: writeoff + heavy + light + noAction == $expectedTotal\n")
            append("Гонка без синхронизации: нарушен инвариант в $raceFailures из $runs запусков (пример итога: $lastUnsafeTotal вместо $expectedTotal)\n")
            append("Повторная проверка (блокировка): инвариант выполнен в $lockedOk из $runs запусков\n")
            append("Повторная проверка (локальные счётчики): инвариант выполнен в $localOk из $runs запусков\n")
            append("Стоимость синхронизации (только корректные варианты): ")
            append(String.format(Locale.ROOT, "Tблокировка - Tлокальные = %.2f мс (отношение %.2f)\n", costMs, ratio))
        }

        val conditions = TimeMeasurer.conditions() +
            "Потоков: $threads, партий на поток: $batchesPerThread, ожидаемый итог: $expectedTotal\n"
        val title = "Р4. Разделяемое состояние: статистика решений, гонка и цена синхронизации (dishbatch)"

        protocol.print(title)
        println(notes)
        protocol.save("pz04-dishbatch-state", title, conditions, notes)
    }
}
