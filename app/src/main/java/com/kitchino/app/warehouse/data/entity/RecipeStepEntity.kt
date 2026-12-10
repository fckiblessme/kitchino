package com.kitchino.app.warehouse.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "recipe_step",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["idRecipe"],
            childColumns = ["idRecipe"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("idRecipe")]
)
data class RecipeStepEntity(
    @PrimaryKey(autoGenerate = true) val idStep: Long = 0,
    val idRecipe: Long,
    val stepNumber: Int,
    val text: String
)
