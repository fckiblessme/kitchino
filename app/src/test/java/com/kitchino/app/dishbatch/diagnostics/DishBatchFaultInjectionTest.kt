package com.kitchino.app.dishbatch.diagnostics

import com.kitchino.app.dishbatch.data.DiscountConfigFileSource
import com.kitchino.app.dishbatch.domain.DiscountThresholds
import org.junit.Test
import java.io.File

/**
 * Р2 ПР4 МДК.03.02. Внесение отказов и проверка устойчивости dishbatch/decision.
 *
 * Ожидаемые реакции выведены из CR-001 ДО прогона (docs/cr/CR-001.md, раздел 3):
 *   К1. Отказ или ошибка чтения -> пороги по умолчанию; сообщение; работа продолжается.
 *   К2. Повреждённое содержимое (не число; вне 0..1; нарушен порядок; не все ключи)
 *       -> пороги по умолчанию; сообщение; работа продолжается.
 *   К3. Таймаут и повтор не требуются (файл локальный); ожидается корректный
 *       результат после задержки.
 *   К4. На всех путях (успех, отказ, ранний выход) дескриптор файла закрыт.
 *
 * Статус прогона: PASS, если реакция соответствует ожиданию, иначе FAIL.
 */
class DishBatchFaultInjectionTest {

    private val reportDir: File = File(System.getProperty("user.dir")!!).let { cwd ->
        val primary = File(cwd, "docs/quality/pz04/diagnostics")
        val fallback = File(cwd.parentFile, "docs/quality/pz04/diagnostics")
        if (primary.parentFile?.isDirectory == true) primary else fallback
    }

    private val validContent = "writeoff=0.10\nheavy=0.30\nlight=0.60\n"
    private val expectedFromFile = DiscountThresholds(0.10, 0.30, 0.60)

    private fun filesUnchanged(dir: File, file: File, expected: String): Boolean =
        file.isFile && file.readText() == expected &&
            dir.listFiles()?.map { it.name }?.toSet() == setOf(file.name)
    private val outOfRangeContent = "writeoff=1.1\nheavy=0.4\nlight=0.2\n" // нарушен порядок и диапазон
    private val delayMs = 150L
    private val delayCycles = 10

    private fun newTempDir(): File = File.createTempFile("fault", "").let { f ->
        f.delete(); File(f.absolutePath + ".dir").apply { mkdirs(); deleteOnExit() }
    }

    private fun openFdsTo(dir: File): Int {
        val pid = Class.forName("java.lang.ProcessHandle")
            .getMethod("current").invoke(null)
            .let { Class.forName("java.lang.ProcessHandle").getMethod("pid").invoke(it) as Long }
        val process = ProcessBuilder("lsof", "-p", pid.toString(), "-a", "-Fn")
            .redirectErrorStream(true).start()
        var count = 0
        var lastFd = ""
        process.inputStream.reader().readLines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("f")) lastFd = line
            if (line.startsWith("n") && line.contains(dir.absolutePath) && lastFd.isNotEmpty()) count++
        }
        check(process.waitFor() == 0) { "lsof завершился с ошибкой: измерение дескрипторов недостоверно" }
        check(lastFd.isNotEmpty()) { "lsof не вернул дескрипторы процесса: измерение недостоверно" }
        return count
    }

    @Test
    fun faultInjection_reactionsMatchRequirements() {
        reportDir.mkdirs()
        val report = StringBuilder()
        report.appendLine("Р2. Внесение отказов и проверка устойчивости участка dishbatch/decision")
        report.appendLine("=".repeat(104))
        report.appendLine("Дата: 30.11.2026. ОС: macOS ${System.getProperty("os.version")}. Изолированная среда: временный каталог JVM-теста.")
        report.appendLine("Механизм внесения отказов: манипуляции средствами ОС с файлом в изолированном каталоге")
        report.appendLine("и обёртка DelayingConfigSource (app/src/test/.../diagnostics/FaultInjection.kt, по умолчанию отключена, в сборку поставки не входит).")
        report.appendLine()
        report.appendLine("Ожидаемые реакции (выведены из CR-001 до прогона):")
        report.appendLine("  К1 отказ/ошибка чтения -> пороги по умолчанию + сообщение + работа продолжается")
        report.appendLine("  К2 некорректный вход (вне 0..1, нарушен порядок) -> пороги по умолчанию + сообщение + работа продолжается")
        report.appendLine("  К3 задержка -> таймаут контрактом не предусмотрен, ожидается корректный результат после ожидания")
        report.appendLine("  К4 после каждого отказа дескриптор файла закрыт")
        report.appendLine()

        data class Row(val condition: String, val expected: String, val actual: StringBuilder = StringBuilder()) {
            var pass: Boolean = true
        }
        val rows = ArrayList<Row>()

        // ---- Отказ 1: класс «отказ или недоступность ресурса» — файл заменён каталогом ----
        run {
            val dir = newTempDir()
            val file = File(dir, "discounts.conf").apply { writeText(validContent) }
            val source = DiscountConfigFileSource(file)
            val row = Row(
                "отказ ресурса: файл discounts.conf заменён каталогом с тем же именем",
                "К1 + К4: пороги по умолчанию, сообщение, дескрипторы закрыты"
            )
            val config = ResourceFaults.fileReplacedByDirectory(source, file)
            val preserved = filesUnchanged(dir, file, validContent)
            row.actual.append("файл восстановлен механизмом отказа, лишних артефактов нет = $preserved; ")
            row.actual.append("пороги по умолчанию = ${config.thresholds == DiscountThresholds.DEFAULT}")
            row.actual.append("; сообщение: \"${config.warning}\"")
            System.gc()
            Thread.sleep(150)
            val fds = openFdsTo(dir)
            row.actual.append("; дескрипторов после: $fds")
            row.pass = config.thresholds == DiscountThresholds.DEFAULT &&
                config.warning != null && config.appliedFromFile.not() && fds == 0
            row.pass = row.pass && preserved
            rows += row
        }

        // ---- Отказ 2: класс «некорректный или выходящий за границы вход» ----
        run {
            val dir = newTempDir()
            val file = File(dir, "discounts.conf").apply { writeText(outOfRangeContent) }
            val source = DiscountConfigFileSource(file)
            val row = Row(
                "некорректный вход: значения вне 0..1 и нарушен порядок writeoff < heavy < light",
                "К2 + К4: пороги по умолчанию, сообщение, дескрипторы закрыты"
            )
            val config = source.load()
            val preserved = filesUnchanged(dir, file, outOfRangeContent)
            row.actual.append("файл не изменён, лишних артефактов нет = $preserved; ")
            row.actual.append("пороги по умолчанию = ${config.thresholds == DiscountThresholds.DEFAULT}")
            row.actual.append("; сообщение: \"${config.warning}\"")
            System.gc()
            Thread.sleep(150)
            val fds = openFdsTo(dir)
            row.actual.append("; дескрипторов после: $fds")
            row.pass = config.thresholds == DiscountThresholds.DEFAULT &&
                config.warning != null && config.appliedFromFile.not() && fds == 0
            row.pass = row.pass && preserved
            rows += row
        }

        // ---- Отказ 3: класс «задержка и таймаут» — источник с внесённой паузой ----
        run {
            val dir = newTempDir()
            val file = File(dir, "discounts.conf").apply { writeText(validContent) }
            val base = DiscountConfigFileSource(file)
            val source = DelayingConfigSource(base, delayMs)
            val row = Row(
                "задержка и таймаут: каждая операция чтения внесённой задержкой $delayMs мс, повторов $delayCycles",
                "К3 + К4: результат корректен после ожидания; таймаут не предусмотрен CR-001; дескрипторы закрыты; потоки не создаются"
            )
            val threadsBefore = Thread.getAllStackTraces().size
            var allCorrect = true
            repeat(delayCycles) {
                val config = source.load()
                if (config.thresholds != expectedFromFile || !config.appliedFromFile || config.warning != null) allCorrect = false
            }
            val threadsAfter = Thread.getAllStackTraces().size
            System.gc()
            Thread.sleep(150)
            val fds = openFdsTo(dir)
            row.actual.append("результаты корректны (из файла) = $allCorrect")
            row.actual.append("; потоки $threadsBefore -> $threadsAfter; дескрипторов после: $fds")
            val preserved = filesUnchanged(dir, file, validContent)
            row.actual.append("; файл не изменён, лишних артефактов нет = $preserved")
            row.pass = allCorrect && threadsBefore == threadsAfter && fds == 0 && preserved
            rows += row
        }

        // ---- сводка ----
        report.appendLine("Таблица внесённых отказов:")
        rows.forEachIndexed { i, row ->
            report.appendLine("  ${i + 1}) Условие: ${row.condition}")
            report.appendLine("     Ожидаемое (из CR-001): ${row.expected}")
            report.appendLine("     Фактическое: ${row.actual}")
            report.appendLine("     Статус: ${if (row.pass) "PASS" else "FAIL"}")
            report.appendLine()
        }
        val failed = rows.count { !it.pass }
        report.appendLine("Итог: ${rows.size - failed} из ${rows.size} PASS, FAIL: $failed")
        report.appendLine("Непроверенные условия (внесение отказов не выполнялось): нехватка памяти процесса и лимита дескрипторов ОС (влияет на весь процесс теста),")
        report.appendLine("прерывание операции извне (контракт CR-001 для локального файла не задаёт реакцию на прерывание — уточнялось в ПР3 МДК.01.04).")

        println(report)
        val outFile = File(reportDir, "dishbatch-fault-injection-report.txt")
        outFile.writeText(report.toString())

        junit.framework.TestCase.assertTrue(
            "Все внесённые отказы должны соответствовать ожиданиям CR-001",
            rows.all { it.pass }
        )
    }
}
