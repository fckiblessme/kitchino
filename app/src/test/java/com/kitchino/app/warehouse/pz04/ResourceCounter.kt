package com.kitchino.app.warehouse.pz04

import java.io.File
import java.io.Writer
import java.util.concurrent.atomic.AtomicInteger


class ResourceCounter {

    private val opened = AtomicInteger(0)
    private val closed = AtomicInteger(0)
    private val interrupted = AtomicInteger(0)

    fun observe(file: File): Writer = CountingWriter(file.bufferedWriter(), opened, closed, interrupted)

    fun opened(): Int = opened.get()

    fun interrupted(): Int = interrupted.get()

    fun stillOpen(): Int = opened.get() - closed.get()

    override fun toString(): String =
        "открыто=${opened.get()}, закрыто=${closed.get()}, осталось открытых=${stillOpen()}, прервано записей=${interrupted.get()}"
}

private class CountingWriter(
    private val delegate: Writer,
    private val opened: AtomicInteger,
    private val closed: AtomicInteger,
    private val interrupted: AtomicInteger
) : Writer() {

    init {
        opened.incrementAndGet()
    }

    override fun write(cbuf: CharArray, off: Int, len: Int) {
        try {
            delegate.write(cbuf, off, len)
        } catch (e: Throwable) {
            interrupted.incrementAndGet()
            throw e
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