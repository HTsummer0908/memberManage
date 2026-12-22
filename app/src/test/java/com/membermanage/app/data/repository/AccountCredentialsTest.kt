package com.membermanage.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountCredentialsTest {

    @Test
    fun `empty password creates passwordless credentials and clears hint`() {
        val (hash, salt) = PasswordCodec.createCredentials("")
        assertEquals("", hash)
        assertEquals("", salt)
        assertEquals("", PasswordCodec.resolveHint("", "任何提示"))
        assertTrue(PasswordCodec.verify("", hash, salt))
    }

    @Test
    fun `short or custom passwords are allowed with no minimum length restriction`() {
        listOf("1", "ab", "8888", "MyStore@2026").forEach { pwd ->
            val (hash, salt) = PasswordCodec.createCredentials(pwd)
            assertTrue(hash.isNotBlank())
            assertTrue(salt.isNotBlank())
            assertTrue(PasswordCodec.verify(pwd, hash, salt))
            assertFalse(PasswordCodec.verify("", hash, salt))
            assertFalse(PasswordCodec.verify("${pwd}x", hash, salt))
        }
        assertEquals("门店常用后四位", PasswordCodec.resolveHint("1", "  门店常用后四位  "))
    }

    @Test
    fun `salts are distinct per credential generation`() {
        val first = PasswordCodec.createCredentials("same")
        val second = PasswordCodec.createCredentials("same")
        assertNotEquals(first.second, second.second)
        assertNotEquals(first.first, second.first)
    }

    @Test
    fun `suggestUniqueUsername avoids collisions with local accounts`() {
        assertEquals("shop1", suggestUniqueUsername("shop1", emptyList()))
        assertEquals("shop1_2", suggestUniqueUsername("shop1", listOf("shop1")))
        assertEquals("shop1_3", suggestUniqueUsername("shop1", listOf("shop1", "shop1_2")))
        assertEquals("imported_ledger", suggestUniqueUsername("a", listOf("other")))
    }
}
