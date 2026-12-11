package com.kitchino.app.warehouse.data

import com.kitchino.app.warehouse.domain.WarehouseLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WarehouseConfigFileSourceTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun configFile(text: String): File {
        val file = tmp.newFile("warehouse.conf")
        file.writeText(text)
        return file
    }

    @Test
    fun missingFile_usesDefaultsWithWarning() {
        val source = WarehouseConfigFileSource(File(tmp.root, "нет-такого.conf"))

        val config = source.load()

        assertFalse(config.loaded)
        assertNotNull(config.warning)
        assertEquals(WarehouseLimits.DEFAULT, config.limits)
    }

    @Test
    fun fullFile_overridesAllLimits() {
        val source = WarehouseConfigFileSource(
            configFile(
                """
                # пределы склада
                max_portions_in_stock=10
                max_portions_per_day=40
                max_stock_kilograms=250.5
                """.trimIndent()
            )
        )

        val config = source.load()

        assertTrue(config.loaded)
        assertNull(config.warning)
        assertEquals(10, config.limits.maxPortionsInStock)
        assertEquals(40, config.limits.maxPortionsPerDay)
        assertEquals(250.5, config.limits.maxStockKilograms, 0.001)
    }

    @Test
    fun partialFile_missingKeysKeepDefaults() {
        val source = WarehouseConfigFileSource(
            configFile("max_portions_in_stock=10")
        )

        val config = source.load()

        assertTrue(config.loaded)
        assertEquals(10, config.limits.maxPortionsInStock)
        assertEquals(WarehouseLimits.DEFAULT.maxPortionsPerDay, config.limits.maxPortionsPerDay)
        assertEquals(
            WarehouseLimits.DEFAULT.maxStockKilograms,
            config.limits.maxStockKilograms,
            0.001
        )
    }

    @Test
    fun brokenLine_usesDefaultsWithLineNumber() {
        val source = WarehouseConfigFileSource(
            configFile(
                """
                max_portions_in_stock=10
                это не настройка
                """.trimIndent()
            )
        )

        val config = source.load()

        assertFalse(config.loaded)
        assertTrue(config.warning!!.contains("2"))
        assertEquals(WarehouseLimits.DEFAULT, config.limits)
    }

    @Test
    fun unknownKey_isTreatedAsBroken() {
        val source = WarehouseConfigFileSource(
            configFile("unknown_key=5")
        )

        val config = source.load()

        assertFalse(config.loaded)
        assertNotNull(config.warning)
    }

    @Test
    fun negativeValue_usesDefaults() {
        val source = WarehouseConfigFileSource(
            configFile("max_portions_in_stock=-5")
        )

        val config = source.load()

        assertFalse(config.loaded)
        assertEquals(WarehouseLimits.DEFAULT, config.limits)
    }

    @Test
    fun stockLimitBiggerThanDailyLimit_usesDefaults() {
        val source = WarehouseConfigFileSource(
            configFile(
                """
                max_portions_in_stock=100
                max_portions_per_day=10
                """.trimIndent()
            )
        )

        val config = source.load()

        assertFalse(config.loaded)
        assertEquals(WarehouseLimits.DEFAULT, config.limits)
    }
}