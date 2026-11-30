package com.kitchino.app.warehouse.pz04

import java.io.File
import java.io.IOException
import java.io.Writer
import java.util.concurrent.atomic.AtomicInteger

object FaultSwitches {

    private const val PROPERTY = "kitchino.faults.enabled"

    fun enabled(): Boolean = System.getProperty(PROPERTY) == "true"
}


enum class FaultMode {
    NONE,
    WRITE_IO,
    WRITE_SECURITY
}


class FaultCounter {

    private val opened = AtomicInteger(0)
    private val closed = AtomicInteger(0)
    private val interrupted = AtomicInteger(0)

    fun openWriter(file: File, mode: FaultMode): Writer {
        val delegate = file.bufferedWriter()
        opened.incrementAndGet()
        return FaultedWriter(delegate, mode, closed, interrupted)
    }

    fun opened(): Int = opened.get()

    fun stillOpen(): Int = opened.get() - closed.get()

    override fun toString(): String =
        "открыто=${opened.get()}, закрыто=${closed.get()}, осталось открытых=${stillOpen()}, " +
                "прервано записей=${interrupted.get()}"
}

private class FaultedWriter(
    private val delegate: Writer,
    private val mode: FaultMode,
    private val closed: AtomicInteger,
    private val interrupted: AtomicInteger
) : Writer() {

    override fun write(cbuf: CharArray, off: Int, len: Int) {
        if (mode == FaultMode.NONE) {
            delegate.write(cbuf, off, len)
            return
        }
        delegate.write(cbuf, off, if (len < 8) len else 8)
        interrupted.incrementAndGet()
        when (mode) {
            FaultMode.WRITE_IO -> throw IOException("смоделированный отказ записи")
            FaultMode.WRITE_SECURITY -> throw SecurityException("нет права записи в каталог отчета")
            FaultMode.NONE -> Unit
        }
    }

    override fun flush() {
        delegate.flush()
    }

    override fun close() {
        try {
            delegate.close()
        } finally {
            closed.incrementAndGet()
        }
    }
}

object FaultProtocol {

    private val lines = mutableListOf<String>()

    fun note(line: String) {
        lines += line
    }

    fun flush(): File {
        val dir = ProjectPaths.pz04Dir()
        dir.mkdirs()
        val file = File(dir, "warehouse-faults-observations.txt")
        val header = listOf(
            "Протокол внесения отказов, участок warehouse (ПЗ4 МДК.03.02)",
            "=".repeat(66)
        )
        file.writeText("\uFEFF" + (header + lines).joinToString(System.lineSeparator()))
        return file
    }
}