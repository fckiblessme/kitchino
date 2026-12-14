package com.kitchino.app.employee.domain

import com.kitchino.app.employee.data.AuditLogEntity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AuditChainTest {

    private fun log(
        id: Long,
        prev: AuditLogEntity?,
        actorId: Long,
        action: String,
        payload: String,
        timestamp: Long
    ): AuditLogEntity {
        val prevHash = prev?.hash ?: ""
        return AuditLogEntity(
            id = id,
            timestamp = timestamp,
            actorId = actorId,
            action = action,
            payload = payload,
            prevHash = prevHash,
            hash = AuditChain.computeHash(prevHash, actorId, action, payload, timestamp)
        )
    }

    private fun validChain(): List<AuditLogEntity> {
        val first = log(1, null, 1, "LOGIN", "вход", 1_000)
        val second = log(2, first, 1, "MAKE_DISH", "борщ", 2_000)
        val third = log(3, second, 2, "LOGOUT", "выход", 3_000)
        return listOf(first, second, third)
    }

    @Test
    fun chainOfThreeIsValid() {
        assertNull(AuditChain.verifyChain(validChain()))
    }

    @Test
    fun appendLinksToPreviousHash() {
        val first = log(1, null, 1, "LOGIN", "вход", 1_000)
        val appended = AuditChain.append(first, actorId = 1, action = "MAKE_DISH", payload = "борщ", timestamp = 2_000)
        assertEquals(first.hash, appended.prevHash)
        assertEquals(AuditChain.computeHash(first.hash, 1, "MAKE_DISH", "борщ", 2_000), appended.hash)
    }

    @Test
    fun tamperedPayloadWithOldHashIsDetected() {
        val chain = validChain()
        // правим только payload, хеш остаётся прежним — так выглядит правка строки в БД
        val tampered = chain[1].copy(payload = "подмена")
        assertEquals(2L, AuditChain.verifyChain(listOf(chain[0], tampered, chain[2])))
    }

    @Test
    fun recomputedHashBreaksNextLink() {
        val chain = validChain()
        // payload и хеш пересчитаны согласованно — ломается ссылка у следующей записи
        val rewritten = log(2, chain[0], 1, "MAKE_DISH", "подмена", 2_000)
        assertEquals(3L, AuditChain.verifyChain(listOf(chain[0], rewritten, chain[2])))
    }

    @Test
    fun brokenPrevHashIsDetected() {
        val chain = validChain()
        val broken = log(3, chain[0], 2, "LOGOUT", "выход", 3_000)
        assertEquals(3L, AuditChain.verifyChain(listOf(chain[0], chain[1], broken)))
    }

    @Test
    fun emptyChainIsValid() {
        assertNull(AuditChain.verifyChain(emptyList()))
    }
}