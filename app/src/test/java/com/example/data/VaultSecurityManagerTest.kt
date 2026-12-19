package com.example.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class VaultSecurityManagerTest {

    @Test
    fun deriveHashIsDeterministicForSamePinAndSalt() {
        val salt = ByteArray(16) { it.toByte() }
        val hashA = VaultSecurityManager.deriveHash("4821", salt)
        val hashB = VaultSecurityManager.deriveHash("4821", salt)
        assertArrayEquals(hashA, hashB)
    }

    @Test
    fun deriveHashDiffersForDifferentPinOrSalt() {
        val saltA = ByteArray(16) { it.toByte() }
        val saltB = ByteArray(16) { (it + 1).toByte() }

        val hash1 = VaultSecurityManager.deriveHash("1234", saltA)
        val hash2 = VaultSecurityManager.deriveHash("5678", saltA)
        val hash3 = VaultSecurityManager.deriveHash("1234", saltB)

        assertFalse(hash1.contentEquals(hash2))
        assertFalse(hash1.contentEquals(hash3))
    }
}
