package com.kitchino.app.dishbatch.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.data.AppDatabase
import com.kitchino.app.employee.domain.AuditApiImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Только отдельная база в памяти, без доступа к сохранённым партиям приложения. */
@RunWith(AndroidJUnit4::class)
class BatchDecisionStoreTest {
    private lateinit var database: AppDatabase
    private lateinit var audit: AuditApi
    private lateinit var store: BatchDecisionStore
    private var batchId = 0L

    @Before
    fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java
        ).build()
        audit = AuditApiImpl(database.returnAuditLogDao())
        store = BatchDecisionStore(database, audit)
        val now = System.currentTimeMillis()
        batchId = database.returnDishBatchDao().insertNewBatch(DishBatchEntity(
            idDish = 1, idEmployee = 1, quantity = 10,
            madeAt = now, expiresAt = now + 3_600_000,
            status = Status.ACTIVE, basePriceKopecks = 12345
        ))
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun decision(type: DecisionType = DecisionType.DISCOUNT) = DiscountDecisionEntity(
        idBatch = batchId, decisionType = type,
        discountPercent = if (type == DecisionType.DISCOUNT) 20.0 else null,
        decidedAt = System.currentTimeMillis(), decidedBy = "test", reason = "test"
    )

    @Test
    fun discountPreservesFreshQuantityAndPrice() = runBlocking {
        val dao = database.returnDishBatchDao()
        dao.updateExistingBatch(dao.getBatchById(batchId)!!.copy(quantity = 7))
        store.save(decision(), 1, "test")
        val saved = dao.getBatchById(batchId)!!
        assertEquals(7, saved.quantity)
        assertEquals(12345L, saved.basePriceKopecks)
        assertEquals(Status.WITH_SALE, saved.status)
        assertEquals(1, database.returnDiscountDecisionDao().getDecisionByBatch(batchId).size)
        assertEquals("DISCOUNT", database.returnAuditLogDao().getLastLog()!!.action)
    }

    @Test
    fun writeOffAndAuditAreSavedTogether() = runBlocking {
        store.save(decision(DecisionType.WRITE_OFF), 1, "manual")
        assertEquals(Status.WRITTEN_OFF, database.returnDishBatchDao().getBatchById(batchId)!!.status)
        assertEquals(1, database.returnDiscountDecisionDao().getDecisionByBatch(batchId).size)
        assertEquals("WRITE_OFF", database.returnAuditLogDao().getLastLog()!!.action)
    }

    @Test
    fun failureAfterAuditInsertRollsBackAllThreeWrites() = runBlocking {
        val failingAudit = object : AuditApi {
            override suspend fun logAction(actorId: Long, action: String, payload: String) {
                audit.logAction(actorId, action, payload)
                throw java.io.IOException("Injected failure after all writes")
            }
        }
        for (type in listOf(DecisionType.DISCOUNT, DecisionType.WRITE_OFF)) {
            try {
                BatchDecisionStore(database, failingAudit).save(decision(type), 1, "test")
                fail("Expected failure")
            } catch (_: java.io.IOException) {
                // Реальная Room-транзакция должна откатить даже уже вставленный аудит.
            }
            assertEquals(Status.ACTIVE, database.returnDishBatchDao().getBatchById(batchId)!!.status)
            assertTrue(database.returnDiscountDecisionDao().getDecisionByBatch(batchId).isEmpty())
            assertTrue(database.returnAuditLogDao().getAllLogs().isEmpty())
        }
    }

    @Test
    fun expiredDiscountAndTerminalBatchesAreRejectedWithoutWrites() = runBlocking {
        val dao = database.returnDishBatchDao()
        val original = dao.getBatchById(batchId)!!
        for (batch in listOf(
            original.copy(expiresAt = 0),
            original.copy(status = Status.SOLD_OUT),
            original.copy(status = Status.WRITTEN_OFF)
        )) {
            dao.updateExistingBatch(batch)
            try {
                store.save(decision(), 1, "test")
                fail("Expected rejection")
            } catch (_: IllegalArgumentException) {
                // Отказ не должен создавать историю или аудит.
            }
            assertEquals(batch, dao.getBatchById(batchId))
            assertTrue(database.returnDiscountDecisionDao().getDecisionByBatch(batchId).isEmpty())
            assertTrue(database.returnAuditLogDao().getAllLogs().isEmpty())
        }
    }
}
