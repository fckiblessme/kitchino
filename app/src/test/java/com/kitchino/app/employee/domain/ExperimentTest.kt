package com.kitchino.app.employee.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import org.junit.Test
import java.io.File
import kotlin.system.measureNanoTime

class ExperimentTest {

    @Test
    fun runCpuExperiment() = runBlocking {
        val iterations = 20_000
        val threads = 4

        println("---CPU-BOUND ---")

        runSequential(iterations)
        runParallel(iterations, threads)

        val seqTimes = mutableListOf<Long>()
        val parTimes = mutableListOf<Long>()

        for (i in 1..5) {
            val seqTime = runSequential(iterations)
            seqTimes.add(seqTime)

            val parTime = runParallel(iterations, threads)
            parTimes.add(parTime)
            println("Повтор $i: Последовательно = $seqTime мс, Параллельно ($threads потока) = $parTime мс")
        }

        seqTimes.sort()
        parTimes.sort()
        val medianSeq = seqTimes[2]
        val medianPar = parTimes[2]

        println("--- РЕЗУЛЬТАТЫ ---")
        println("Медиана Последовательной: $medianSeq мс")
        println("Медиана Параллельной: $medianPar мс")

        val speedup = medianSeq.toDouble() / medianPar.toDouble()
        println("Ускорение (S): $speedup")
        println("Эффективность (E): ${speedup / threads}")
    }

    private fun runSequential(iterations: Int): Long {
        return measureNanoTime {
            var hash = "initial"
            for (i in 0 until iterations) {
                hash = AuditChain.computeHash(hash, 1L, "TEST", "payload_$i", 1L)
            }
        } / 1_000_000
    }

    private suspend fun runParallel(iterations: Int, threads: Int): Long {
        val chunkSize = iterations / threads
        return measureNanoTime {
            coroutineScope {
                val jobs = (0 until threads).map { index ->
                    async(Dispatchers.Default) {
                        val start = index * chunkSize
                        val end = if (index == threads - 1) iterations else (index + 1) * chunkSize
                        var hash = "part_$index"
                        for (i in start until end) {
                            hash = AuditChain.computeHash(hash, 1L, "TEST", "p_$i", 1L)
                        }
                        hash
                    }
                }
                jobs.awaitAll()
            }
        } / 1_000_000
    }


    @Test
    fun runIoExperiment(): Unit = runBlocking {
        val filesCount = 10
        val testDir = File(System.getProperty("java.io.tmpdir"), "io_test_dir")
        testDir.mkdirs()

        repeat(filesCount) { i ->
            File(testDir, "file_$i.txt").writeText("Data $i".repeat(1000))
        }

        println("--- I/O-BOUND ---")

        runSync(testDir, filesCount)
        runAsync(testDir, filesCount)

        val syncTimes = mutableListOf<Long>()
        val asyncTimes = mutableListOf<Long>()

        for (i in 1..5) {
            val syncTime = runSync(testDir, filesCount)
            syncTimes.add(syncTime)

            val asyncTime = runAsync(testDir, filesCount)
            asyncTimes.add(asyncTime)
            println("Повтор $i: Синхронно = $syncTime мс, Асинхронно = $asyncTime мс")
        }

        syncTimes.sort()
        asyncTimes.sort()
        val medianSync = syncTimes[2]
        val medianAsync = asyncTimes[2]

        println("--- РЕЗУЛЬТАТЫ ---")
        println("Медиана Синхронной: $medianSync мс")
        println("Медиана Асинхронной: $medianAsync мс")

        testDir.deleteRecursively()
    }

    private fun runSync(dir: java.io.File, count: Int): Long {
        return measureNanoTime {
            for (i in 0 until count) {
                java.io.File(dir, "file_$i.txt").readText()
            }
        } / 1_000_000
    }

    private suspend fun runAsync(dir: java.io.File, count: Int): Long {
        return measureNanoTime {
            coroutineScope {
                val jobs = (0 until count).map { i ->
                    async(Dispatchers.IO) {
                        java.io.File(dir, "file_$i.txt").readText()
                    }
                }
                jobs.awaitAll()
            }
        } / 1_000_000
    }


    @Test
    fun runRaceExperiment() = runBlocking {
        val threads = 10
        val incrementsPerThread = 10_000
        val expectedTotal = threads * incrementsPerThread

        println("--- ГОНКА (P4) ---")
        println("Ожидаемое значение счетчика (инвариант): $expectedTotal")

        var raceCounter = 0
        coroutineScope {
            val jobs = (0 until threads).map {
                async(Dispatchers.Default) {
                    for (i in 0 until incrementsPerThread) {
                        raceCounter++ // Гонка: чтение, прибавление, запись не атомарны
                    }
                }
            }
            jobs.awaitAll()
        }
        println("Фактическое значение (без синхронизации): $raceCounter")
        println("Потеряно инкрементов: ${expectedTotal - raceCounter}")


        var safeCounter = 0
        val mutex = kotlinx.coroutines.sync.Mutex()

        val startSync = System.nanoTime()
        coroutineScope {
            val jobs = (0 until threads).map {
                async(Dispatchers.Default) {
                    for (i in 0 until incrementsPerThread) {
                        mutex.withLock {
                            safeCounter++
                        }
                    }
                }
            }
            jobs.awaitAll()
        }
        val syncTimeMs = (System.nanoTime() - startSync) / 1_000_000
        println("Фактическое значение (с мьютексом): $safeCounter")
        println("Время с синхронизацией: $syncTimeMs мс")


        if (raceCounter != expectedTotal) {
            println("РЕЗУЛЬТАТ: Гонка данных воспроизведена! Инвариант нарушен.")
        } else {
            println("РЕЗУЛЬТАТ: Гонки не произошло (повезло с планировщиком).")
        }
        if (safeCounter == expectedTotal) {
            println("РЕЗУЛЬТАТ: Синхронизация устранила гонку. Инвариант выполнен.")
        }
    }


    @Test
    fun runBufferExperiment(): Unit = runBlocking {
        val linesToWrite = 50_000

        val textData = (1..linesToWrite).joinToString("\n") {
            "ID: $it, Action: WRITE_OFF, Actor: 1, Hash: abcdef123456"
        }
        val fileBaseline = File(System.getProperty("java.io.tmpdir"), "baseline.txt")
        val fileAlternative = File(System.getProperty("java.io.tmpdir"), "alternative.txt")

        println("--- БУФЕР (P5-P6) ---")

        fileBaseline.bufferedWriter().use { it.write(textData) }
        fileAlternative.bufferedWriter(Charsets.UTF_8, 65536).use { it.write(textData) }

        val baselineTimes = mutableListOf<Long>()
        val alternativeTimes = mutableListOf<Long>()

        for (i in 1..5) {
            val timeBase = measureNanoTime {
                fileBaseline.bufferedWriter().use { it.write(textData) }
            } / 1_000_000
            baselineTimes.add(timeBase)


            val timeAlt = measureNanoTime {
                fileAlternative.bufferedWriter(Charsets.UTF_8, 65536).use { it.write(textData) }
            } / 1_000_000
            alternativeTimes.add(timeAlt)

            println("Повтор $i: Базовая (8КБ) = $timeBase мс, Альтернатива (64КБ) = $timeAlt мс")
        }

        baselineTimes.sort()
        alternativeTimes.sort()
        val medianBase = baselineTimes[2]
        val medianAlt = alternativeTimes[2]

        println("--- РЕЗУЛЬТАТЫ ---")
        println("Медиана Базовой (8КБ): $medianBase мс")
        println("Медиана Альтернативы (64КБ): $medianAlt мс")

        val improvement = ((medianBase - medianAlt).toDouble() / medianBase) * 100
        println("Улучшение: ${"%.1f".format(improvement)}%")

        fileBaseline.delete()
        fileAlternative.delete()
    }
}