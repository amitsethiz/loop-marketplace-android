package com.loop.app.data.repository

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryPhoneVerificationRepositoryTest {

    private val repository = InMemoryPhoneVerificationRepository()

    @Test
    fun `verified badge is false before registration`() = runTest {
        assertFalse(repository.hasVerifiedBadge("+14165550000"))
    }

    @Test
    fun `phone number can only back five verified accounts`() = runTest {
        repeat(5) {
            assertTrue(repository.registerVerifiedPhone("+14165550001"))
        }

        assertFalse(repository.canRegister("+14165550001"))
        assertFalse(repository.registerVerifiedPhone("+14165550001"))
    }

    @Test
    fun `verified badge becomes true after registration`() = runTest {
        repository.registerVerifiedPhone("+14165550002")

        assertTrue(repository.hasVerifiedBadge("+14165550002"))
    }
}