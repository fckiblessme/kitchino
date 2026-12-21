package com.kitchino.app.warehouse.data.entity

import org.junit.Assert.assertEquals
import org.junit.Test

class IngredientCategoryShelfLifeTest {

    private val categories = listOf(
        IngredientCategoryEntity(name = "Рыба", shelfLifeDays = 2),
        IngredientCategoryEntity(name = "Мясо", shelfLifeDays = 3),
        IngredientCategoryEntity(name = "Молоко", shelfLifeDays = 7),
        IngredientCategoryEntity(name = "Масла и жиры", shelfLifeDays = 365),
        IngredientCategoryEntity(name = "Специи и приправы", shelfLifeDays = 730)
    )

    @Test
    fun exactMatch() {
        assertEquals(2, IngredientCategoryEntity.shelfLifeDaysFor("Рыба", categories))
        assertEquals(3, IngredientCategoryEntity.shelfLifeDaysFor("Мясо", categories))
        assertEquals(730, IngredientCategoryEntity.shelfLifeDaysFor("Специи и приправы", categories))
    }

    @Test
    fun trimmedAndCaseInsensitive() {
        assertEquals(2, IngredientCategoryEntity.shelfLifeDaysFor("  Рыба  ", categories))
        assertEquals(2, IngredientCategoryEntity.shelfLifeDaysFor("рыба", categories))
        assertEquals(365, IngredientCategoryEntity.shelfLifeDaysFor("МАСЛА И ЖИРЫ", categories))
    }

    @Test
    fun missingAndBlankUseDefault() {
        assertEquals(365, IngredientCategoryEntity.shelfLifeDaysFor("Неизвестная категория", categories))
        assertEquals(365, IngredientCategoryEntity.shelfLifeDaysFor("", categories))
        assertEquals(365, IngredientCategoryEntity.shelfLifeDaysFor("   ", categories))
    }
}