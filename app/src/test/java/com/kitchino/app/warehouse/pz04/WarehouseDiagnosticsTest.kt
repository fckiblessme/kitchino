package com.kitchino.app.warehouse.pz04

import com.kitchino.app.warehouse.domain.ConsumptionReportWriter
import com.kitchino.app.warehouse.domain.ReportRow
import com.kitchino.app.warehouse.domain.ReportWriteResult
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File


class WarehouseDiagnosticsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun row() = ReportRow(ingredient = "Картофель", amount = 200.0, timestamp = 1_000L)

    @Test
    fun diag01_seriesOfSuccessfulWrites_resourcesReturnToBaseline() {
        val dir = tmp.newFolder("diag-series")
        val counter = ResourceCounter()
        val writer = ConsumptionReportWriter(dir, openWriter = counter::observe)

        var successes = 0
        var duplicates = 0
        val distinctPaths = LinkedHashSet<String>()
        repeat(200) {
            when (val result = writer.write(listOf(row()))) {
                is ReportWriteResult.Ok -> {
                    successes++
                    if (!distinctPaths.add(result.path)) duplicates++
                }

                is ReportWriteResult.Error -> Unit
            }
        }
        val files = dir.listFiles()?.size ?: 0
        Protocol.note(
            "СЦЕНАРИЙ 1 (серия 200 успешных записей, повторное открытие и закрытие): " +
                    "успешных=$successes, различных путей=${distinctPaths.size}, " +
                    "повторных путей=$duplicates, файлов в каталоге=$files"
        )
        Protocol.note("СЦЕНАРИЙ 1 (ресурсы, счетчик): $counter")

        assertEquals("каждая запись в доступный каталог завершается успехом", 200, successes)
        assertEquals("после серии не остается открытых писателей", 0, counter.stillOpen())
    }

    @Test
    fun diag02_unavailableDirectory_seriesOfFailures_opensNoResource() {
        val blocking = tmp.newFile("blocking")
        val counter = ResourceCounter()
        val writer = ConsumptionReportWriter(blocking, openWriter = counter::observe)

        var errors = 0
        repeat(100) {
            if (writer.write(listOf(row())) is ReportWriteResult.Error) errors++
        }
        Protocol.note("СЦЕНАРИЙ 2 (недоступный каталог, 100 запусков): отказов=$errors, ресурсы, $counter")

        assertEquals("недоступный каталог дает отказ на всех 100 запусках", 100, errors)
        assertEquals("при недоступном каталоге писатель не открывается", 0, counter.opened())
    }

    @Test
    fun diag03_errorInputs_observedResults() {
        val dir = tmp.newFolder("diag-inputs")
        val counter = ResourceCounter()
        val writer = ConsumptionReportWriter(dir, openWriter = counter::observe)

        val emptyResult = writer.write(emptyList())
        val separatorResult = writer.write(listOf(ReportRow("Картофель;200.0;1000", 200.0, 1_000L)))
        val negativeResult = writer.write(listOf(ReportRow("Картофель", -5.0, 1_000L)))
        val nanResult = writer.write(listOf(ReportRow("Картофель", Double.NaN, 1_000L)))

        val separatorText = (separatorResult as? ReportWriteResult.Ok)
            ?.let { File(it.path).readText().replace("\n", " | ") }
            ?: "файл не создан"

        Protocol.note("СЦЕНАРИЙ 3 (некорректный вход): пустой список -> $emptyResult")
        Protocol.note("СЦЕНАРИЙ 3 (некорректный вход): разделитель в поле -> $separatorResult")
        Protocol.note("СЦЕНАРИЙ 3 (некорректный вход): содержимое файла -> $separatorText")
        Protocol.note("СЦЕНАРИЙ 3 (некорректный вход): отрицательное количество -> $negativeResult")
        Protocol.note("СЦЕНАРИЙ 3 (некорректный вход): NaN в количестве -> $nanResult")
        Protocol.note("СЦЕНАРИЙ 3 (ресурсы, счетчик): $counter")

        assertTrue("пустой вход дает отказ", emptyResult is ReportWriteResult.Error)
        assertEquals("после серии ошибочных входов не остается открытых писателей", 0, counter.stillOpen())
    }

    companion object {

        @JvmStatic
        @BeforeClass
        fun conditions() {
            Protocol.note(
                "УСЛОВИЯ: JDK=${System.getProperty("java.version")}, " +
                        "ОС=${System.getProperty("os.name")} ${System.getProperty("os.version")}"
            )
            Protocol.note(
                "СРЕДСТВО: JDK Flight Recorder, ключ -XX:StartFlightRecording=settings=profile,dumponexit=true; " +
                        "события jdk.JavaExceptionThrow, jdk.FileWrite, jdk.FileRead, jdk.GCHeapSummary, jdk.ThreadStart, jdk.ThreadEnd"
            )
        }

        @JvmStatic
        @AfterClass
        fun flushProtocol() {
            val file = Protocol.flush()
            println("[PROTOCOL] ${file.absolutePath}")
        }
    }
}