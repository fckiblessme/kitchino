package com.kitchino.app.warehouse.data.dao

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReferenceDao {
    @Query("select name from dish_type order by name")
    fun observeDishTypes(): Flow<List<String>>

    @Query("select name from cooking_technology order by name")
    fun observeCookingTechnologies(): Flow<List<String>>

    @Query(
        "select ct.name from cooking_technology ct " +
                "inner join dish_type_technology dtt on dtt.idTechnology = ct.id " +
                "inner join dish_type dt on dt.id = dtt.idDishType " +
                "where dt.name = :dishType order by ct.name"
    )
    suspend fun technologiesForDishType(dishType: String): List<String>

    @Query("select exists(select 1 from dish_type where name = :name)")
    suspend fun dishTypeExists(name: String): Boolean

    @Query("select exists(select 1 from cooking_technology where name = :name)")
    suspend fun technologyExists(name: String): Boolean

    @Query(
        "select exists(select 1 from dish_type dt " +
                "inner join dish_type_technology dtt on dtt.idDishType = dt.id " +
                "inner join cooking_technology ct on ct.id = dtt.idTechnology " +
                "where dt.name = :dishType and ct.name = :technology)"
    )
    suspend fun isTechnologyAllowed(dishType: String, technology: String): Boolean
}
