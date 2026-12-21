package com.kitchino.app.warehouse.pz04

import com.kitchino.app.warehouse.domain.ConsumptionReportWriter
import com.kitchino.app.warehouse.domain.ReportRow
import com.kitchino.app.warehouse.domain.ReportWriteResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WarehouseDiagnosticsErrorHuntTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun row() = ReportRow(ingredient = "Картофель", amount = 200.0, timestamp = 1_000L)

    @Test
    fun seriesOf200Writes_leavesNoOpenResources_andNoDuplicatePaths() {
        val dir = tmp.newFolder("series")
        val counter = ResourceCounter()
        val writer = ConsumptionReportWriter(dir, openWriter = counter::observe)
        val paths = mutableSetOf<String>()
        repeat(200) {
            val result = writer.write(listOf(row()))
            assertTrue(result is ReportWriteResult.Ok)
            paths.add((result as ReportWriteResult.Ok).path)
        }
        assertEquals("Все 200 записей должны иметь уникальные пути", 200, paths.size)
        assertEquals("Открытых писателей не осталось", 0, counter.stillOpen())
    }

    @Test
    fun unavailableDir_100Failures_noWriterOpened() {
        val blocking = tmp.newFile("blocking")
        val counter = ResourceCounter()
        val writer = ConsumptionReportWriter(blocking, openWriter = counter::observe)
        repeat(100) {
            assertTrue(writer.write(listOf(row())) is ReportWriteResult.Error)
        }
        assertEquals("Писатель не должен открываться", 0, counter.opened())
    }

    @Test
    fun separatorInField_isEscapedOrRejected() {
        val dir = tmp.newFolder("sep")
        val writer = ConsumptionReportWriter(dir)
        val result = writer.write(
            listOf(ReportRow(ingredient = "Картофель;200.0;1000", amount = 200.0, timestamp = 1_000L))
        )
        assertTrue(result is ReportWriteResult.Ok)
        val text = File((result as ReportWriteResult.Ok).path).readText()
        // Если не экранировано, строка разобьётся на лишние колонки
        val dataLine = text.lines().first { it.contains("Картофель") }
        val columns = dataLine.split(";")
        assertTrue(
            "Поле с ';' должно быть экранировано (иначе колонок > 3): $columns",
            columns.size == 3 || dataLine.contains("\"")
        )
    }

    @Test
    fun negativeAmount_andNaN_areEitherRejectedOrWrittenExplicitly() {
        val dir = tmp.newFolder("bad")
        val writer = ConsumptionReportWriter(dir)
        val neg = writer.write(listOf(ReportRow("Картофель", -5.0, 1_000L)))
        val nan = writer.write(listOf(ReportRow("Картофель", Double.NaN, 1_000L)))
        // Фиксируем: либо Error, либо Ok с явным значением — но не исключение
        assertTrue(neg is ReportWriteResult.Ok || neg is ReportWriteResult.Error)
        assertTrue(nan is ReportWriteResult.Ok || nan is ReportWriteResult.Error)
    }
}