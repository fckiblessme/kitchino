package com.kitchino.app.employee.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.system.measureNanoTime

class ExperimentTest {

    @Test
    fun runCpuExperiment() = runBlocking {
        val iterations = 20_000
        val threads = 4

        println("--- СТАРТ ЭКСПЕРИМЕНТА CPU-BOUND ---")


        println("Прогрев...")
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
}