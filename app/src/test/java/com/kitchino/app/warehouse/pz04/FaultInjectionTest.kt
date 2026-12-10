package com.kitchino.app.warehouse.pz04

import com.kitchino.app.warehouse.domain.ConsumptionReportWriter
import com.kitchino.app.warehouse.domain.ReportRow
import com.kitchino.app.warehouse.domain.ReportWriteResult
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File


class FaultInjectionTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun row() = ReportRow(ingredient = "Картофель", amount = 200.0, timestamp = 1_000L)

    @Before
    fun requireFaults() {
        Assume.assumeTrue("механизм внесения отказов выключен (нет ключа -Ppz04Faults=true)", FaultSwitches.enabled())
    }

    @Test
    fun o1_uncreatableDirectory_noFileAndNoResource() {
        val parentAsFile = tmp.newFile("parent")
        val reportDir = File(parentAsFile, "reports")
        val counter = FaultCounter()
        val writer = ConsumptionReportWriter(
            reportDir,
            openWriter = { file -> counter.openWriter(file, FaultMode.NONE) }
        )

        val result = writer.write(listOf(row()))
        FaultProtocol.note(
            "О1 каталог нельзя создать: результат=$result; ресурсы, $counter; " +
                    "каталог создан=${reportDir.exists()}"
        )

        assertTrue("ожидается результат Error без исключения", result is ReportWriteResult.Error)
        assertEquals("писатель не должен открываться", 0, counter.opened())
        assertTrue("каталог отчета не должен создаваться", !reportDir.exists())
    }

    @Test
    fun o2_writeIoError_partialFileRemoved() {
        val dir = tmp.newFolder("fault-io")
        val counter = FaultCounter()
        val writer = ConsumptionReportWriter(
            dir,
            openWriter = { file -> counter.openWriter(file, FaultMode.WRITE_IO) }
        )

        val result = writer.write(listOf(row()))
        val files = dir.listFiles()
        FaultProtocol.note(
            "О2 отказ записи IOException: результат=$result; ресурсы, $counter; " +
                    "файлов после отказа=${files?.size ?: 0}; размеры=${files?.joinToString { it.length().toString() }}"
        )

        assertTrue("ожидается результат Error", result is ReportWriteResult.Error)
        assertEquals("частичный файл должен быть удален", 0, files?.size ?: 0)
        assertEquals("писатель должен быть закрыт", 0, counter.stillOpen())
    }

    @Test
    fun o3_writeRefusalNotIo_expectedErrorWithoutPartialFile() {
        val dir = tmp.newFolder("fault-security")
        val counter = FaultCounter()
        val writer = ConsumptionReportWriter(
            dir,
            openWriter = { file -> counter.openWriter(file, FaultMode.WRITE_SECURITY) }
        )

        var escaped: Throwable? = null
        val result = try {
            writer.write(listOf(row()))
        } catch (t: Throwable) {
            escaped = t
            null
        }
        val files = dir.listFiles()
        FaultProtocol.note(
            "О3 отказ записи не-IOException: исключение=${escaped?.javaClass?.simpleName}: ${escaped?.message}; " +
                    "результат=$result; ресурсы, $counter; " +
                    "файлов после отказа=${files?.size ?: 0}; размеры=${files?.joinToString { it.length().toString() }}"
        )

        assertNull(
            "ожидается результат Error, а исключение наружу не выходит; фактически выброшено: " +
                    "${escaped?.javaClass?.simpleName}: ${escaped?.message}",
            escaped
        )
        assertTrue("ожидается результат Error", result is ReportWriteResult.Error)
        assertEquals("частичный файл должен быть удален", 0, files?.size ?: 0)
    }

    companion object {

        @JvmStatic
        @BeforeClass
        fun conditions() {
            FaultProtocol.note(
                "УСЛОВИЯ: JDK=${System.getProperty("java.version")}, " +
                        "ОС=${System.getProperty("os.name")} ${System.getProperty("os.version")}"
            )
            FaultProtocol.note(
                "МЕХАНИЗМ: обертка FaultCounter.openWriter (тестовые источники, по умолчанию выключен, " +
                        "включается ключом -Ppz04Faults=true)"
            )
        }

        @JvmStatic
        @AfterClass
        fun flushProtocol() {
            if (!FaultSwitches.enabled()) {
                return
            }
            val file = FaultProtocol.flush()
            println("[PROTOCOL] ${file.absolutePath}")
        }
    }
}