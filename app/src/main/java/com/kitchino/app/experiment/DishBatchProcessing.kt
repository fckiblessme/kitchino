package com.kitchino.app.experiment

import com.kitchino.app.dishbatch.data.DishBatchEntity
import com.kitchino.app.dishbatch.data.Status
import com.kitchino.app.dishbatch.domain.DiscountDecision
import com.kitchino.app.dishbatch.domain.DiscountDecisionProvider
import com.kitchino.app.dishbatch.domain.ExpiryDiscountDecision
import com.kitchino.app.dishbatch.domain.VelocityDiscountDecision
import java.util.Random
import java.util.concurrent.Callable
import java.util.concurrent.Executors

object DishBatchProcessing {

    data class BatchTask(
        val batch: DishBatchEntity,
        val portionsPerHour: Double?
    )

    fun buildBatches(
        count: Int,
        seed: Long = 42L,
        nowMillis: Long = 1_766_000_000_000L
    ): List<BatchTask> {
        val random = Random(seed)
        val result = ArrayList<BatchTask>(count)
        for (i in 0 until count) {
            val lifeHours = 4L + random.nextInt(45)
            val lifeMillis = lifeHours * 3_600_000L
            val elapsedRatio = random.nextDouble() * 1.05
            val madeAt = nowMillis - (lifeMillis * elapsedRatio).toLong()
            val expiresAt = madeAt + lifeMillis
            val quantity = 1 + random.nextInt(30)
            val velocity = if (random.nextDouble() < 0.15) null else 0.2 + random.nextDouble() * 6.0
            result.add(
                BatchTask(
                    batch = DishBatchEntity(
                        idDishBatch = (i + 1).toLong(),
                        idDish = (1 + random.nextInt(50)).toLong(),
                        idEmployee = (1 + random.nextInt(10)).toLong(),
                        quantity = quantity,
                        madeAt = madeAt,
                        expiresAt = expiresAt,
                        status = Status.ACTIVE
                    ),
                    portionsPerHour = velocity
                )
            )
        }
        return result
    }

    /**
     * Последовательная версия (Р1): обходит все партии по очереди.
     */
    fun calculateSequential(
        tasks: List<BatchTask>,
        nowMillis: Long,
        baseProvider: DiscountDecisionProvider = ExpiryDiscountDecision()
    ): List<DiscountDecision> {
        val result = ArrayList<DiscountDecision>(tasks.size)
        for (i in tasks.indices) {
            val task = tasks[i]
            val provider = VelocityDiscountDecision(task.portionsPerHour, baseProvider)
            result.add(provider.recommendAction(task.batch, nowMillis))
        }
        return result
    }

    /**
     * Параллельная версия (Р1): делит список партий на p непрерывных диапазонов,
     * каждый диапазон обрабатывается отдельным потоком без общих изменяемых структур,
     * затем результаты объединяются в один список в исходном порядке.
     */
    fun calculateParallel(
        tasks: List<BatchTask>,
        nowMillis: Long,
        parallelism: Int,
        baseProvider: DiscountDecisionProvider = ExpiryDiscountDecision()
    ): List<DiscountDecision> {
        require(parallelism >= 1) { "parallelism must be >= 1" }
        if (tasks.isEmpty()) return emptyList()

        val workers = minOf(parallelism, tasks.size)
        val pool = Executors.newFixedThreadPool(workers)
        try {
            val chunkSize = (tasks.size + workers - 1) / workers
            val callables = ArrayList<Callable<List<DiscountDecision>>>(workers)

            for (w in 0 until workers) {
                val from = w * chunkSize
                val to = minOf(from + chunkSize, tasks.size)
                if (from >= to) break
                callables.add(Callable {
                    val local = ArrayList<DiscountDecision>(to - from)
                    for (i in from until to) {
                        val task = tasks[i]
                        val provider = VelocityDiscountDecision(task.portionsPerHour, baseProvider)
                        local.add(provider.recommendAction(task.batch, nowMillis))
                    }
                    local
                })
            }

            // Объединение результатов после завершения всех потоков
            val futures = pool.invokeAll(callables)
            val merged = ArrayList<DiscountDecision>(tasks.size)
            for (future in futures) {
                merged.addAll(future.get())
            }
            return merged
        } finally {
            pool.shutdown()
        }
    }

    fun sameResult(expected: List<DiscountDecision>, actual: List<DiscountDecision>): Boolean {
        return expected == actual
    }
}
