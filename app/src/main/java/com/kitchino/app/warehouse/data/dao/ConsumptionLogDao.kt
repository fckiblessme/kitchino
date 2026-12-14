package com.kitchino.app.warehouse.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.kitchino.app.warehouse.data.entity.ConsumptionLogEntity
import kotlinx.coroutines.flow.Flow

data class DailyConsumption(
    val dayStartMillis: Long,
    val totalAmount: Double
)

data class HistoryRow(
    val kind: Int,
    val rowId: Long,
    val timestamp: Long,
    val ingredientName: String,
    val unit: String,
    val category: String,
    val subcategory: String,
    val signedAmount: Double,
    val reason: String,
    val employeeName: String?,
    val dishName: String?
)

@Dao
interface ConsumptionLogDao {
    @Insert
    suspend fun insertNewLog(log: ConsumptionLogEntity)

    @Insert
    suspend fun insertAllLogs(logs: List<ConsumptionLogEntity>)

    @Query("select * from consumption_log order by timestamp desc")
    fun getAllLogs(): Flow<List<ConsumptionLogEntity>>

    @Query("""
        select 1 as kind,
               cl.idConsumptionLog as rowId,
               cl.timestamp as timestamp,
               i.name as ingredientName,
               i.unit as unit,
               i.category as category,
               i.subcategory as subcategory,
               (-1.0 * cl.amount) as signedAmount,
               cl.reason as reason,
               e.name as employeeName,
               r.dishName as dishName
        from consumption_log cl
        join ingredient i on i.idIngredient = cl.idIngredient
        left join employees e on e.id = cl.idEmployee
        left join recipe r on r.idRecipe = cl.idRecipe
        union all
        select 0 as kind,
               b.idBatch as rowId,
               b.receivedAt as timestamp,
               i.name as ingredientName,
               i.unit as unit,
               i.category as category,
               i.subcategory as subcategory,
               b.initialVolume as signedAmount,
               'supply' as reason,
               null as employeeName,
               null as dishName
        from ingredient_batch b
        join ingredient i on i.idIngredient = b.idIngredient
        order by timestamp desc
    """)
    fun observeHistory(): Flow<List<HistoryRow>>

    @Query("""
        select (timestamp / 86400000) * 86400000 as dayStartMillis,
               SUM(amount) as totalAmount
        from consumption_log
        where idIngredient = :ingredientId
        group by dayStartMillis
        order by dayStartMillis
    """)
    suspend fun getDailyConsumption(ingredientId: Long): List<DailyConsumption>

    @Query("""
        select (timestamp / 86400000) * 86400000 as dayStartMillis,
               SUM(amount) as totalAmount
        from consumption_log
        where idIngredient = :ingredientId and timestamp >= :sinceMillis
        group by dayStartMillis
        order by dayStartMillis
    """)
    suspend fun getDailyConsumptionSince(
        ingredientId: Long,
        sinceMillis: Long
    ): List<DailyConsumption>

    @Query("""
        select MIN((timestamp / 86400000) * 86400000)
        from consumption_log
        where idIngredient = :ingredientId
    """)
    suspend fun getFirstConsumptionDay(ingredientId: Long): Long?

    @Query("delete from consumption_log where idIngredient = :ingredientId")
    suspend fun deleteLogsForIngredient(ingredientId: Long)

}