package com.kitchino.app.warehouse.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.kitchino.app.warehouse.data.entity.IngredientCategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IngredientCategoryDao {
    @Query("select * from ingredient_category order by name")
    fun observeAll(): Flow<List<IngredientCategoryEntity>>

    @Query("select * from ingredient_category order by name")
    suspend fun getAllOnce(): List<IngredientCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(category: IngredientCategoryEntity)
}