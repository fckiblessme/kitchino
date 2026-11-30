package com.kitchino.app.dishbatch.diagnostics

import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * Р3 ПР4 МДК.03.02. Регрессионный тест дефекта «утечка дескриптора на ветке
 * повреждённой строки» (изолированная копия участка).
 *
 * Ожидание из CR-001 (раздел 3): дескриптор файла закрыт на всех путях.
 * На версии с дефектом тест завершается ошибкой по причине дефекта;
 * на исправленной версии выполняется успешно.
 */
class DishBatchDefectRegressionTest {

    private val reportDir: File = File(System.getProperty("user.dir")!!).let { cwd ->
        val primary = File(cwd, "docs/quality/pz04/diagnostics")
        val fallback = File(cwd.parentFile, "docs/quality/pz04/diagnostics")
        if (primary.parentFile?.isDirectory == true) primary else fallback
    }

    private val cycles = 30
    private val brokenContent = "writeoff=abc\nheavy=0.2\n"

    /** PID тестового процесса (java.lang.ProcessHandle отсутствует в android.jar). */
    private fun currentPid(): Long {
        val handleClass = Class.forName("java.lang.ProcessHandle")
        val current = handleClass.getMethod("current").invoke(null)
        return handleClass.getMethod("pid").invoke(current) as Long
    }

    private fun openFdsTo(dir: File): Int {
        val process = ProcessBuilder("lsof", "-p", currentPid().toString(), "-a", "-Fn")
            .redirectErrorStream(true).start()
        var count = 0
        var lastFd = ""
        BufferedReader(InputStreamReader(process.inputStream)).useLines { lines ->
            lines.forEach { rawLine ->
                val line = rawLine.trim()
                if (line.startsWith("f")) lastFd = line
                if (line.startsWith("n") && line.contains(dir.absolutePath) && lastFd.isNotEmpty()) count++
            }
        }
        check(process.waitFor() == 0) { "lsof завершился с ошибкой: измерение дескрипторов недостоверно" }
        check(lastFd.isNotEmpty()) { "lsof не вернул дескрипторы процесса: измерение недостоверно" }
        return count
    }

    @Test
    fun regression_noDescriptorLeakOnEarlyReturn() {
        reportDir.mkdirs()
        val dir = File.createTempFile("reg", "").let { f ->
            f.delete(); File(f.absolutePath + ".dir").apply { mkdirs(); deleteOnExit() }
        }
        val brokenFile = File(dir, "discounts.conf").apply { writeText(brokenContent) }

        val before = openFdsTo(dir)
        val results = (1..cycles).map { DefectiveDiscountConfigSource(brokenFile).load() }
        val after = openFdsTo(dir)

        val report = StringBuilder()
        report.appendLine("Р3. Регрессионный тест: дескрипторы закрыты на всех путях выполнения")
        report.appendLine("=".repeat(104))
        report.appendLine("Объект: изолированная копия DefectiveDiscountConfigSource (учебный дефект ветки раннего выхода).")
        report.appendLine("Стимул: $cycles чтений файла с повреждённой строкой. Наблюдатель: lsof.")
        report.appendLine("Дескрипторы до: $before, после: $after.")
        report.appendLine("Сообщения пользователю: ${results.count { it.warning != null }} из $cycles (требование CR-001).")
        report.appendLine("Итог: ${if (after == 0) "PASS — утечки нет" else "FAIL — удержано дескрипторов: $after (дефект воспроизведён)"}")
        File(reportDir, "dishbatch-defect-regression-report.txt").writeText(report.toString())
        println(report)

        junit.framework.TestCase.assertTrue(
            "CR-001: после каждого чтения дескриптор файла должен быть закрыт " +
                "(на версии с дефектом удержано: $after)",
            after == 0
        )
    }
}
