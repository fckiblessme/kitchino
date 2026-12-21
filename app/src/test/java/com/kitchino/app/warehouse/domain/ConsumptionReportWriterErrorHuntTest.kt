package com.kitchino.app.warehouse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ConsumptionReportWriterErrorHuntTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun row(i: Int) = ReportRow(ingredient = "Ингредиент $i", amount = i.toDouble(), timestamp = i.toLong())

    @Test
    fun semicolonInIngredient_doesNotBreakCsv() {
        val dir = tmp.newFolder("semicolon")
        val writer = ConsumptionReportWriter(dir)
        val result = writer.write(
            listOf(ReportRow(ingredient = "Картофель; варёный", amount = 1.0, timestamp = 1L))
        )
        assertTrue(result is ReportWriteResult.Ok)
        val text = File((result as ReportWriteResult.Ok).path).readText()
        assertTrue(
            "Поле с ';' должно быть экранировано или заменено",
            text.contains("\"Картофель; варёный\"") || !text.contains("Картофель; варёный")
        )
    }

    @Test
    fun newlineInIngredient_doesNotBreakRows() {
        val dir = tmp.newFolder("newline")
        val writer = ConsumptionReportWriter(dir)
        val result = writer.write(
            listOf(ReportRow(ingredient = "Картофель\nварёный", amount = 1.0, timestamp = 1L))
        )
        assertTrue(result is ReportWriteResult.Ok)
        val lines = File((result as ReportWriteResult.Ok).path).readLines()
        assertEquals(2, lines.size)
    }

    @Test
    fun manyRows_allWritten() {
        val dir = tmp.newFolder("many")
        val writer = ConsumptionReportWriter(dir)
        val result = writer.write((1..1000).map { row(it) })
        assertTrue(result is ReportWriteResult.Ok)
        val lines = File((result as ReportWriteResult.Ok).path).readLines()
        assertEquals(1001, lines.size)
    }

    @Test
    fun secondWrite_doesNotOverwriteFirstSilentlyOrExplicitly() {
        val dir = tmp.newFolder("twice")
        val writer = ConsumptionReportWriter(dir)
        val first = writer.write(listOf(row(1)))
        val second = writer.write(listOf(row(2)))
        assertTrue(first is ReportWriteResult.Ok)
        assertTrue(second is ReportWriteResult.Ok)
        assertTrue(
            "Два отчёта должны иметь разные пути или явно перезаписывать",
            (first as ReportWriteResult.Ok).path != (second as ReportWriteResult.Ok).path
        )
    }
}