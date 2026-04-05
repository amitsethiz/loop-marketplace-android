package com.loop.app.data.repository

import com.loop.app.domain.model.UserProfile
import com.loop.app.domain.repository.AuthRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.providers.builtin.OTP
import io.github.jan.supabase.gotrue.user.UserInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class SupabaseAuthRepository(
    private val client: SupabaseClient?,
    private val authTestMode: Boolean
) : AuthRepository {

    private val testUserProfile = MutableStateFlow<UserProfile?>(null)

    override fun observeCurrentUserProfile(): Flow<UserProfile?> {
        if (authTestMode) return testUserProfile
        val supabaseClient = client ?: return flowOf(null)
        return supabaseClient.auth.sessionStatus.map {
            supabaseClient.auth.currentUserOrNull()?.toUserProfile()
        }
    }

    override suspend fun currentUserProfile(): UserProfile? {
        if (authTestMode) return testUserProfile.value
        val user = client?.auth?.currentUserOrNull() ?: return null
        return user.toUserProfile()
    }

    override suspend fun requestPhoneOtp(phoneNumber: String) {
        if (authTestMode) return
        val supabaseClient = requireConfiguredClient()
        supabaseClient.auth.signInWith(OTP) {
            phone = phoneNumber
        }
    }

    override suspend fun verifyPhoneOtp(phoneNumber: String, token: String) {
        if (authTestMode) {
            testUserProfile.value = createTestUserProfile(phoneNumber)
            return
        }
        val supabaseClient = requireConfiguredClient()
        supabaseClient.auth.verifyPhoneOtp(
            type = io.github.jan.supabase.gotrue.OtpType.Phone.SMS,
            phone = phoneNumber,
            token = token,
            captchaToken = null
        )
    }

    override suspend fun signOut() {
        if (authTestMode) {
            testUserProfile.value = null
        }
        client?.auth?.signOut()
    }

    override fun isConfigured(): Boolean = authTestMode || client != null

    private fun requireConfiguredClient(): SupabaseClient {
        return requireNotNull(client) {
            "Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties."
        }
    }

    private fun createTestUserProfile(phoneNumber: String): UserProfile {
        val normalizedPhone = phoneNumber.trim()
        val suffix = normalizedPhone.takeLast(4).ifBlank { "TEST" }
        val stableId = normalizedPhone.filter { it.isLetterOrDigit() }.ifBlank { "guest" }
        return UserProfile(
            id = "test-$stableId",
            name = "Loop Test User •$suffix",
            memberSince = "Testing mode",
            rating = 5.0,
            reviewCount = 0,
            bio = "Authenticated locally while Loop auth testing mode is enabled.",
            avatarUrl = "",
            phoneNumber = normalizedPhone,
            isSmsVerified = true,
            activeNow = true
        )
    }

    private fun UserInfo.toUserProfile(): UserProfile {
        val safePhone = phone.orEmpty()
        val suffix = safePhone.takeLast(4).ifBlank { id.take(4) }
        return UserProfile(
            id = id,
            name = "Loop User •$suffix",
            memberSince = "Member on Loop",
            rating = 5.0,
            reviewCount = 0,
            bio = "Verified through Supabase phone authentication.",
            avatarUrl = "",
            phoneNumber = safePhone,
            isSmsVerified = true,
            activeNow = true
        )
    }
}