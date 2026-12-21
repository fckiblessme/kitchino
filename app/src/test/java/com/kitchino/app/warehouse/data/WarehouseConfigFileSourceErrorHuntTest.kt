package com.kitchino.app.warehouse.data

import com.kitchino.app.warehouse.domain.WarehouseLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WarehouseConfigFileSourceErrorHuntTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun fileWith(text: String): File {
        val f = tmp.newFile("warehouse-hunt.conf")
        f.writeText(text)
        return f
    }

    @Test
    fun crlfLineEndings_areHandled() {
        val config = WarehouseConfigFileSource(
            fileWith("max_portions_in_stock=10\r\nmax_portions_per_day=40\r\nmax_stock_kilograms=250.5\r\n")
        ).load()
        assertTrue("CRLF не должен ломать парсинг", config.loaded)
        assertEquals(10, config.limits.maxPortionsInStock)
    }

    @Test
    fun spacesAroundEquals_areHandledOrReported() {
        val config = WarehouseConfigFileSource(
            fileWith("max_portions_in_stock = 10\nmax_portions_per_day = 40\n")
        ).load()
        assertTrue(config.loaded || config.warning != null)
    }

    @Test
    fun nanKilograms_isDamaged() {
        val config = WarehouseConfigFileSource(
            fileWith("max_stock_kilograms=NaN")
        ).load()
        assertFalse(config.loaded)
        assertEquals(WarehouseLimits.DEFAULT, config.limits)
    }

    @Test
    fun infinityKilograms_isDamaged() {
        val config = WarehouseConfigFileSource(
            fileWith("max_stock_kilograms=Infinity")
        ).load()
        assertFalse(config.loaded)
    }

    @Test
    fun zeroPortions_isDamaged() {
        val config = WarehouseConfigFileSource(
            fileWith("max_portions_in_stock=0")
        ).load()
        assertFalse(config.loaded)
        assertEquals(WarehouseLimits.DEFAULT, config.limits)
    }

    @Test
    fun duplicateKey_isExplicit() {
        val config = WarehouseConfigFileSource(
            fileWith("max_portions_in_stock=10\nmax_portions_in_stock=20")
        ).load()
        assertTrue(config.warning != null || config.limits.maxPortionsInStock in listOf(10, 20))
    }

    @Test
    fun emptyFile_isNotLoaded() {
        val config = WarehouseConfigFileSource(fileWith("")).load()
        assertFalse(config.loaded)
        assertEquals(WarehouseLimits.DEFAULT, config.limits)
    }
}