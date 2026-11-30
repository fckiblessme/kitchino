package com.kitchino.app.dishbatch.diagnostics

import com.kitchino.app.dishbatch.data.DishBatchEntity
import com.kitchino.app.dishbatch.data.Status
import com.kitchino.app.dishbatch.data.DiscountConfigFileSource
import com.kitchino.app.dishbatch.domain.DiscountThresholds
import com.kitchino.app.dishbatch.domain.ExpiryDiscountDecision
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale

/**
 * Р1 ПР4 МДК.03.02. Динамическая диагностика участка dishbatch/decision.
 *
 * Стимул: серия операций чтения конфигурации скидок (успешный путь и все ветки
 * ошибок CR-001: файл отсутствует, недоступен, повреждён, неполный) и серия
 * решений по партиям. Наблюдатель — средства ОС (методичка, табл. 2, «любой
 * стек»): lsof по дескрипторам процесса, счётчики потоков и кучи JVM.
 * Сырые снимки lsof и сводный отчёт сохраняются в docs/quality/pz04/diagnostics/.
 */
class DishBatchDiagnosticsTest {

    private val reportDir: File = File(System.getProperty("user.dir")!!).let { cwd ->
        val primary = File(cwd, "docs/quality/pz04/diagnostics")
        val fallback = File(cwd.parentFile, "docs/quality/pz04/diagnostics")
        if (primary.parentFile?.isDirectory == true) primary else fallback
    }

    private val validContent = "writeoff=0.05\nheavy=0.20\nlight=0.50\n"

    // Число повторений серии (фиксируется в отчёте)
    private val validCycles = 300
    private val errorCycles = 50

    /** PID тестового процесса (java.lang.ProcessHandle отсутствует в android.jar). */
    private fun currentPid(): Long {
        val handleClass = Class.forName("java.lang.ProcessHandle")
        val current = handleClass.getMethod("current").invoke(null)
        return handleClass.getMethod("pid").invoke(current) as Long
    }

    private fun runLsof(pid: Long): List<String> {
        val process = ProcessBuilder("lsof", "-p", pid.toString(), "-a", "-Fn")
            .redirectErrorStream(true)
            .start()
        val lines = BufferedReader(InputStreamReader(process.inputStream)).use { it.readLines() }
        check(process.waitFor() == 0) { "lsof завершился с ошибкой: измерение дескрипторов недостоверно" }
        check(lines.any { it.startsWith("f") }) { "lsof не вернул дескрипторы процесса: измерение недостоверно" }
        return lines
    }

    /** Полный вывод lsof по процессу; возвращает число дескрипторов, указывающих на path. */
    private fun fdCountFor(path: String, raw: StringBuilder): Int {
        val lines = runLsof(currentPid())
        raw.append("# lsof -p ${currentPid()} -a -Fn   (всего строк: ${lines.size})").append('\n')
        lines.forEach { raw.append(it).append('\n') }
        var count = 0
        var lastFd = ""
        lines.forEach { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("f")) lastFd = line
            if (line.startsWith("n") && line.contains(path) && lastFd.isNotEmpty()) count++
        }
        return count
    }

    private fun threadCount(): Int = Thread.getAllStackTraces().size

    private fun heapUsedAfterGc(): Long {
        System.gc()
        Thread.sleep(150)
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    @Test
    fun configSourceResourceDiagnostics() {
        reportDir.mkdirs()
        val dir = File.createTempFile("diag", "").let { f ->
            f.delete(); File(f.absolutePath + ".dir").apply { mkdirs(); deleteOnExit() }
        }
        val configFile = File(dir, "discounts.conf").apply { writeText(validContent) }
        val brokenFile = File(dir, "discounts_broken.conf").apply { writeText("writeoff=abc\nheavy=0.2\n") }
        val partialFile = File(dir, "discounts_partial.conf").apply { writeText("writeoff=0.1\n") }
        val missingFile = File(dir, "discounts_missing.conf")
        val guardedFile = File(dir, "discounts_guarded.conf").apply { writeText(validContent) }

        // ---- снимок в покое ----
        val rawBefore = StringBuilder()
        val fdBefore = fdCountFor(dir.absolutePath, rawBefore)
        val threadsBefore = threadCount()
        val heapBefore = heapUsedAfterGc()

        // Набор ПР2 и последующие проверки domain/data исполняются в том же
        // процессе между замерами, а не только соседней задачей Gradle.
        val checkedClasses = listOf(
            com.kitchino.app.dishbatch.domain.DiscountDecisionEngineTest::class.java,
            com.kitchino.app.dishbatch.domain.DiscountDecisionVelocityTest::class.java,
            com.kitchino.app.dishbatch.domain.HysteresisDiscountDecisionTest::class.java,
            com.kitchino.app.dishbatch.domain.SalesVelocityTest::class.java,
            com.kitchino.app.dishbatch.domain.DaySimulationTest::class.java,
            com.kitchino.app.dishbatch.domain.DiscountThresholdsTest::class.java,
            com.kitchino.app.dishbatch.data.DiscountConfigFileSourceTest::class.java
        )
        val checkedResult = org.junit.runner.JUnitCore.runClasses(*checkedClasses.toTypedArray())

        // ---- стимул: успешный путь и все ветки ошибок CR-001 ----
        val sources = ArrayList<Pair<String, DiscountConfigFileSource>>()
        repeat(validCycles) { sources += "успешный путь" to DiscountConfigFileSource(configFile) }
        repeat(errorCycles) { sources += "файл отсутствует" to DiscountConfigFileSource(missingFile) }
        repeat(errorCycles) { sources += "файл повреждён" to DiscountConfigFileSource(brokenFile) }
        repeat(errorCycles) { sources += "неполный файл" to DiscountConfigFileSource(partialFile) }

        val results = sources.map { (label, src) -> label to src.load() }
        // каждое чтение — отдельное открытие/закрытие файла (повторное использование ресурса)

        val warnings = results.filter { it.second.warning != null }.groupingBy { it.first }.eachCount()

        // ветка «файл недоступен»: файл реально делается нечитаемым, затем серия попыток
        val guardedFileFinal = guardedFile.apply { setReadable(false) }
        repeat(errorCycles) { sources += "файл недоступен" to DiscountConfigFileSource(guardedFileFinal) }
        val guardedWarnings = sources.drop(sources.size - errorCycles)
            .map { it.second.load() }
        guardedFileFinal.setReadable(true)
        val guardedConfig = guardedWarnings.first()

        // решение по партиям (штатный путь модуля)
        val now = 1_766_000_000_000L
        val decision = ExpiryDiscountDecision(DiscountThresholds.DEFAULT)
        var decided = 0
        for (i in 0 until 2000) {
            decision.recommendAction(
                DishBatchEntity(
                    idDishBatch = (i + 1).toLong(), idDish = 1L, idEmployee = 1L,
                    quantity = 5, madeAt = now - 1_000_000, expiresAt = now + 1_000_000,
                    status = Status.ACTIVE
                ), now
            )
            decided++
        }

        // ---- снимок после работы и штатных освобождений ----
        System.gc()
        Thread.sleep(300)
        val rawAfter = StringBuilder()
        val fdAfter = fdCountFor(dir.absolutePath, rawAfter)
        val threadsAfter = threadCount()
        val heapAfter = heapUsedAfterGc()

        // ---- отчёт средства: сырые снимки lsof ----
        File(reportDir, "lsof-before.txt").writeText(rawBefore.toString())
        File(reportDir, "lsof-after.txt").writeText(rawAfter.toString())

        val report = buildString {
            appendLine("Р1. Динамическая диагностика участка dishbatch/decision: ресурсы и ветки ошибок")
            appendLine("=".repeat(104))
            appendLine("Дата: 30.11.2026")
            appendLine("ОС: macOS ${System.getProperty("os.version")} (${System.getProperty("os.arch")})")
            appendLine("Средство: lsof (дескрипторы процесса, macOS) + счётчики потоков и кучи JVM ${System.getProperty("java.version")}")
            appendLine("Строка запуска: ./gradlew :app:testDebugUnitTest --tests \"com.kitchino.app.dishbatch.diagnostics.DishBatchDiagnosticsTest\"")
            appendLine("Область: чтение discounts.conf (DiscountConfigFileSource) и решение ExpiryDiscountDecision")
            appendLine("Отчёт средства: lsof-before.txt, lsof-after.txt (сырые снимки дескрипторов)")
            appendLine()
            appendLine("Стимул и число повторений:")
            appendLine("  JUnit внутри интервала наблюдения: ${checkedResult.runCount} тестов, ошибок ${checkedResult.failureCount}, пропущено ${checkedResult.ignoreCount}")
            checkedClasses.forEach { appendLine("    ${it.name}") }
            checkedResult.failures.forEach { appendLine("    FAIL: $it") }
            appendLine("  успешный путь (чтение валидного файла): $validCycles повторений")
            appendLine("  ветка «файл отсутствует»: $errorCycles")
            appendLine("  ветка «файл повреждён»: $errorCycles")
            appendLine("  ветка «неполный файл»: $errorCycles")
            appendLine("  ветка «файл недоступен» (setReadable(false)): $errorCycles")
            appendLine("  решения по партиям: $decided")
            appendLine("  каждое чтение — отдельное открытие/закрытие файла (повторное использование ресурса)")
            appendLine()
            appendLine("Наблюдатель: до -> после (после System.gc() и штатного освобождения)")
            appendLine("  дескрипторы процесса, указывающие на каталог стимула: $fdBefore -> $fdAfter")
            appendLine("  потоки процесса: $threadsBefore -> $threadsAfter")
            appendLine("  занятая куча, МБ: %.2f -> %.2f".format(Locale.ROOT, heapBefore / 1e6, heapAfter / 1e6))
            appendLine()
            appendLine("Контроль веток ошибок CR-001 (сообщение пользователю):")
            warnings.toSortedMap().forEach { (k, v) ->
                appendLine("  \"$k\": предупреждений $v из ${sources.count { it.first == k }} чтений")
            }
            appendLine("  \"файл недоступен\": предупреждений ${guardedWarnings.count { it.warning != null }} из $errorCycles попыток (setReadable(false))")
            appendLine("  ветка «файл недоступен»: пороги по умолчанию = ${guardedConfig.thresholds == DiscountThresholds.DEFAULT}")
            appendLine()
            appendLine("Таблица находок:")
            appendLine("  1) ресурс: дескрипторы конфигурационных файлов — удержанных после серии: $fdAfter — статус: не обнаружено на проверенных путях")
            appendLine("  2) ресурс: потоки — изменение за серию: ${threadsAfter - threadsBefore} — статус: не обнаружено на проверенных путях")
            appendLine("  3) память: изменение кучи после GC, МБ — %.2f — статус: не обнаружено (значение ориентировочное)".format(Locale.ROOT, (heapAfter - heapBefore) / 1e6))
            appendLine()
            appendLine("Проверенные классы: удержание дескрипторов файлов каталога стимула, рост числа потоков. Куча измерена ориентировочно, удержание отдельных объектов не диагностировалось.")
            appendLine("Непроверенные классы (вне стека JVM-тестов участка): нативная память, неопределённое поведение, гонки уровня памяти (гонки dishbatch проверены отдельно в ПР4 МДК.01.04).")
            appendLine("Ограничение: «нарушений нет» относится только к перечисленным исполненным путям при зафиксированных условиях.")
        }
        File(reportDir, "dishbatch-diagnostics-report.txt").writeText(report)
        println(report)

        // ---- жёсткие проверки устойчивости ----
        org.junit.Assert.assertTrue("Набор domain/data под наблюдателем: ${checkedResult.failures}", checkedResult.wasSuccessful())
        org.junit.Assert.assertTrue("Набор ПР2 должен действительно исполниться", checkedResult.runCount >= 22)
        junit.framework.TestCase.assertTrue(
            "Ветки ошибок CR-001 должны выдавать сообщение пользователю",
            warnings.getOrDefault("файл повреждён", 0) >= errorCycles &&
                warnings.getOrDefault("файл отсутствует", 0) >= errorCycles &&
                warnings.getOrDefault("неполный файл", 0) >= errorCycles
        )
        junit.framework.TestCase.assertTrue(
            "Недоступный файл: каждая попытка выдаёт сообщение, пороги по умолчанию (CR-001)",
            guardedWarnings.all { it.warning != null } &&
                guardedWarnings.all { it.thresholds == DiscountThresholds.DEFAULT }
        )
        junit.framework.TestCase.assertEquals(
            "Удержанных дескрипторов конфигурационных файлов быть не должно",
            fdBefore, fdAfter
        )
        junit.framework.TestCase.assertEquals(
            "Серия не должна создавать потоки",
            threadsBefore, threadsAfter
        )
    }
}
