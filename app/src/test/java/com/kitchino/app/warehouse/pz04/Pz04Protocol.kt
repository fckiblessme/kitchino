package com.kitchino.app.warehouse.pz04

import java.io.File

object ProjectPaths {

    fun rootDir(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null && !File(dir, "settings.gradle.kts").isFile) {
            dir = dir.parentFile
        }
        return dir ?: File(System.getProperty("user.dir") ?: ".").absoluteFile
    }

    fun pz04Dir(): File = File(rootDir(), "docs/quality/pz04")
}


object Protocol {

    private val lines = mutableListOf<String>()

    fun note(line: String) {
        lines += line
    }

    fun flush(): File {
        val dir = ProjectPaths.pz04Dir()
        dir.mkdirs()
        val file = File(dir, "diagnostics-observations.txt")
        val header = listOf(
            "Протокол динамической диагностики участка warehouse (ПЗ4 МДК.03.02)",
            "=================================================================="
        )
        file.writeText("\uFEFF" + (header + lines).joinToString(System.lineSeparator()))
        return file
    }
}