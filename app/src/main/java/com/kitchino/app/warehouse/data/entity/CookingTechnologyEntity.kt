package com.kitchino.app.warehouse.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cooking_technology",
    indices = [Index(value = ["name"], unique = true)]
)
data class CookingTechnologyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String
)
