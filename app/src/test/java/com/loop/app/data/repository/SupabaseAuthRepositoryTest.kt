package com.loop.app.data.repository

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SupabaseAuthRepositoryTest {

    private val repository = SupabaseAuthRepository(client = null, authTestMode = false)
    private val testModeRepository = SupabaseAuthRepository(client = null, authTestMode = true)

    @Test
    fun `unconfigured repository reports missing auth state safely`() = runTest {
        assertFalse(repository.isConfigured())
        assertNull(repository.observeCurrentUserProfile().first())
        assertNull(repository.currentUserProfile())

        repository.signOut()
    }

    @Test
    fun `requestPhoneOtp throws clear configuration error when client is missing`() = runTest {
        val error: IllegalArgumentException = try {
            repository.requestPhoneOtp("+14165550001")
            fail("Expected requestPhoneOtp to throw when Supabase is not configured.")
            throw AssertionError("Unreachable")
        } catch (exception: IllegalArgumentException) {
            exception
        }

        assertEquals(
            "Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties.",
            error.message
        )
    }

    @Test
    fun `verifyPhoneOtp throws clear configuration error when client is missing`() = runTest {
        val error: IllegalArgumentException = try {
            repository.verifyPhoneOtp(phoneNumber = "+14165550001", token = "123456")
            fail("Expected verifyPhoneOtp to throw when Supabase is not configured.")
            throw AssertionError("Unreachable")
        } catch (exception: IllegalArgumentException) {
            exception
        }

        assertEquals(
            "Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties.",
            error.message
        )
    }

    @Test
    fun `testing mode accepts any phone number and otp locally`() = runTest {
        assertTrue(testModeRepository.isConfigured())
        assertNull(testModeRepository.currentUserProfile())

        testModeRepository.requestPhoneOtp("not-a-real-phone")
        testModeRepository.verifyPhoneOtp(
            phoneNumber = "not-a-real-phone",
            token = "otp-can-be-anything"
        )

        val user = testModeRepository.currentUserProfile()

        assertNotNull(user)
        assertEquals("not-a-real-phone", user?.phoneNumber)
        assertTrue(user?.isSmsVerified == true)
        assertEquals(user, testModeRepository.observeCurrentUserProfile().first())

        testModeRepository.signOut()

        assertNull(testModeRepository.currentUserProfile())
        assertNull(testModeRepository.observeCurrentUserProfile().first())
    }
}