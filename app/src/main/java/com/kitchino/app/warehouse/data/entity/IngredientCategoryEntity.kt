package com.kitchino.app.warehouse.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ingredient_category")
data class IngredientCategoryEntity(
    @PrimaryKey val name: String,
    val shelfLifeDays: Int
) {
    companion object {
        const val DEFAULT_SHELF_LIFE_DAYS = 365

        fun shelfLifeDaysFor(
            category: String,
            categories: List<IngredientCategoryEntity>
        ): Int {
            val name = category.trim()
            if (name.isEmpty()) return DEFAULT_SHELF_LIFE_DAYS
            val matched = categories.firstOrNull { it.name.trim() == name }
                ?: categories.firstOrNull { it.name.trim().equals(name, ignoreCase = true) }
            return matched?.shelfLifeDays ?: DEFAULT_SHELF_LIFE_DAYS
        }
    }
}