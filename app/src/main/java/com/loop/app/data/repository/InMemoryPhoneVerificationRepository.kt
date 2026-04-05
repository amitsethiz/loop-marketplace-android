package com.loop.app.data.repository

import com.loop.app.domain.repository.PhoneVerificationRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InMemoryPhoneVerificationRepository @Inject constructor() : PhoneVerificationRepository {

    private val verifiedAccountCounts = mutableMapOf<String, Int>()

    override suspend fun canRegister(phoneNumber: String): Boolean {
        return (verifiedAccountCounts[phoneNumber] ?: 0) < MAX_ACCOUNTS_PER_PHONE
    }

    override suspend fun registerVerifiedPhone(phoneNumber: String): Boolean {
        if (!canRegister(phoneNumber)) return false
        verifiedAccountCounts[phoneNumber] = (verifiedAccountCounts[phoneNumber] ?: 0) + 1
        return true
    }

    override suspend fun hasVerifiedBadge(phoneNumber: String): Boolean {
        return (verifiedAccountCounts[phoneNumber] ?: 0) > 0
    }

    private companion object {
        const val MAX_ACCOUNTS_PER_PHONE = 5
    }
}