package com.kitchino.app.warehouse.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index


@Entity(
    tableName = "dish_type_technology",
    primaryKeys = ["idDishType", "idTechnology"],
    foreignKeys = [
        ForeignKey(
            entity = DishTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["idDishType"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CookingTechnologyEntity::class,
            parentColumns = ["id"],
            childColumns = ["idTechnology"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("idTechnology")]
)
data class DishTypeTechnologyEntity(
    val idDishType: Long,
    val idTechnology: Long
)
