package com.kitchino.app.warehouse.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "dish_type",
    indices = [Index(value = ["name"], unique = true)]
)
data class DishTypeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String
)
