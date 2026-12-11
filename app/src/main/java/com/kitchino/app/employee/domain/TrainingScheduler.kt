package com.kitchino.app.employee.domain

import androidx.room.util.copy
import com.kitchino.app.employee.data.TrainingProgressEntity
import kotlin.math.max
import kotlin.math.roundToInt

object Sm2Scheduler {

    private const val MIN_EASE_FACTOR = 1.3
    private const val DAY_MILLIS = 86_400_000L
    private const val FIRST_INTERVAL_DAYS = 1
    private const val SECOND_INTERVAL_DAYS = 6

    fun schedule(progress: TrainingProgressEntity, quality: Int, now: Long): TrainingProgressEntity {
        require(quality in 0..5) { "Оценка должна быть от 0 до 5" }

        val newEaseFactor = calculateEaseFactor(progress.factor, quality)

        //Если ответ плохой (0-2), сбрасываем прогресс
        if (quality < 3) {
            return progress.copy(
                interval = FIRST_INTERVAL_DAYS,
                factor = newEaseFactor,
                repetition = 0,
                nextReview = now + FIRST_INTERVAL_DAYS * DAY_MILLIS
            )
        }

        //Если ответ хороший (3-5), увеличиваем интервал
        val newRepetition = progress.repetition + 1
        val newInterval = when (newRepetition) {
            1 -> FIRST_INTERVAL_DAYS
            2 -> SECOND_INTERVAL_DAYS
            else -> max(1, (progress.interval * newEaseFactor).roundToInt())
        }

        return progress.copy(
            interval = newInterval,
            factor = newEaseFactor,
            repetition = newRepetition,
            nextReview = now + newInterval * DAY_MILLIS
        )
    }

    private fun calculateEaseFactor(currentEf: Double, quality: Int): Double {
        val difference = 5 - quality
        val penalty = difference * (0.08 + difference * 0.02)
        val updatedEf = currentEf + 0.1 - penalty

        return max(MIN_EASE_FACTOR, updatedEf)
    }
}