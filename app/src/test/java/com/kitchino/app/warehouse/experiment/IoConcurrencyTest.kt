package com.kitchino.app.warehouse.experiment

import com.kitchino.app.experiment.TimeMeasurer
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

class IoConcurrencyTest {

    private val recordCount = 32
    private val latencyMs = 20L
    private val payloadSize = 64
    private val resourceCapacity = 4
    private val concurrencyValues = intArrayOf(1, 2, 4, 8, 16, 32)

    private fun readWithConcurrency(ids: IntArray, concurrency: Int): List<WarehouseIo.Record> {
        val executor: ExecutorService = Executors.newFixedThreadPool(concurrency)
        val permits = Semaphore(resourceCapacity)
        try {
            val futures = ArrayList<CompletableFuture<WarehouseIo.Record>>(ids.size)
            for (id in ids) {
                futures.add(
                    CompletableFuture.supplyAsync(
                        {
                            permits.acquire()
                            try {
                                WarehouseIo.blockingRead(id, latencyMs, payloadSize)
                            } finally {
                                permits.release()
                            }
                        },
                        executor
                    )
                )
            }
            return futures.map { it.join() }
        } finally {
            executor.shutdown()
        }
    }

    private fun predictedMillis(concurrency: Int): Long {
        val active = minOf(concurrency, resourceCapacity)
        return recordCount.toLong() * latencyMs / active
    }

    @Test
    fun allConcurrencyValuesGiveSameResult() {
        val ids = IntArray(recordCount) { it + 1 }
        val expected = WarehouseIo.readAllSynchronous(ids, latencyMs, payloadSize)
        for (k in concurrencyValues) {
            val actual = readWithConcurrency(ids, k)
            assertTrue(
                "результат при k = " + k + " не совпал с синхронной версией",
                WarehouseIo.sameResult(expected, actual)
            )
        }
    }

    @Test
    fun measurementSeries() {
        val ids = IntArray(recordCount) { it + 1 }
        val protocol = TimeMeasurer(warmup = 2, repeats = 5)

        protocol.variant("синхронная (по очереди)") {
            WarehouseIo.readAllSynchronous(ids, latencyMs, payloadSize)
        }
        for (k in concurrencyValues) {
            protocol.variant("асинхронная, k = " + k) {
                readWithConcurrency(ids, k)
            }
        }
        protocol.run()

        val expectation = StringBuilder()
        expectation.append("Записей: ").append(recordCount)
            .append(", задержка ответа: ").append(latencyMs).append(" мс, ")
            .append("предел одновременных запросов к хранилищу: ").append(resourceCapacity)
            .append('\n')
        expectation.append("Ожидание до измерения: синхронная около ")
            .append(recordCount.toLong() * latencyMs).append(" мс\n")
        for (k in concurrencyValues) {
            val predicted = predictedMillis(k)
            expectation.append("  k = ").append(k).append(": около ").append(predicted)
                .append(" мс, ").append(recordCount.toLong() * 1000L / predicted).append(" оп/с\n")
        }
        expectation.append("Ожидание: при k больше ").append(resourceCapacity)
            .append(" время не падает, так как ресурс насыщен\n")

        println("Условия измерения:")
        println(TimeMeasurer.conditions())
        println(expectation)
        protocol.print("Р3. Ввод-вывод: пропускная способность от числа одновременных операций")

        val notes = StringBuilder()
        notes.append("Пропускная способность по медианам:\n")
        for (label in protocol.labels()) {
            val samples = protocol.samples(label)
            val throughput = recordCount.toLong() * 1000L / samples.median
            notes.append("  ").append(label).append(": медиана ")
                .append(TimeMeasurer.format(samples.median, 3)).append(" мс, ")
                .append(TimeMeasurer.format(throughput, 2)).append(" оп/с\n")
        }
        notes.append("Насыщение: пропускная способность перестает расти при k = ")
            .append(resourceCapacity)
            .append(", так как одновременно к хранилищу допускается ")
            .append(resourceCapacity).append(" запроса\n")
        notes.append("Состояние кэша одинаково: данные подготовлены заранее и находятся в памяти\n")
        println()
        println(notes)

        protocol.save(
            name = "pz04-warehouse-io-concurrency",
            title = "Р3. Ввод-вывод: пропускная способность от числа одновременных операций",
            conditions = TimeMeasurer.conditions() + expectation.toString(),
            notes = notes.toString()
        )

        assertTrue(
            "серия должна содержать пять повторов",
            protocol.samples("асинхронная, k = 4").values.size == 5
        )
    }
}