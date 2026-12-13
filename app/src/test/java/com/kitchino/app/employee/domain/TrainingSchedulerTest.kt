package com.kitchino.app.employee.domain
import com.kitchino.app.employee.data.TrainingProgressEntity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrainingSchedulerTest {
    private val now = 1_700_000_000_000L
    private val day = 86_400_000L

    private fun fresh() = TrainingProgressEntity(nextReview = 0L)

    @Test
    fun firstCorrectAnswerSchedulesTomorrow() {
        val result = Sm2Scheduler.schedule(fresh(), quality = 5, now = now)
        assertEquals(1, result.repetition)
        assertEquals(1, result.interval)
        assertEquals(now + day, result.nextReview)
    }

    @Test
    fun secondCorrectAnswerSchedulesInSixDays() {
        val first = Sm2Scheduler.schedule(fresh(), quality = 5, now = now)
        val second = Sm2Scheduler.schedule(first, quality = 5, now = now)
        assertEquals(2, second.repetition)
        assertEquals(6, second.interval)
        assertEquals(now + 6 * day, second.nextReview)
    }

    @Test
    fun thirdAnswerMultipliesIntervalByEaseFactor() {
        var progress = fresh()
        repeat(3) { progress = Sm2Scheduler.schedule(progress, quality = 5, now = now) }
        assertEquals(3, progress.repetition)
        assertTrue(progress.interval > 6)
        assertEquals(now + progress.interval * day, progress.nextReview)
    }

    @Test
    fun wrongAnswerResetsRepetitions() {
        val studied = TrainingProgressEntity(interval = 10, factor = 2.5, nextReview = 0L, repetition = 5)
        val result = Sm2Scheduler.schedule(studied, quality = 2, now = now)
        assertEquals(0, result.repetition)
        assertEquals(1, result.interval)
    }

    @Test
    fun easeFactorNeverFallsBelowMinimum() {
        var progress = fresh()
        repeat(10) { progress = Sm2Scheduler.schedule(progress, quality = 0, now = now) }
        assertTrue(progress.factor >= 1.3)
    }

    @Test(expected = IllegalArgumentException::class)
    fun qualityAboveFiveIsRejected() {
        Sm2Scheduler.schedule(fresh(), quality = 6, now = now)
    }
}