package com.loop.app.domain.repository

import com.loop.app.domain.model.DistanceUnit
import com.loop.app.domain.model.ListingDraft
import com.loop.app.domain.model.MessageThread
import com.loop.app.domain.model.Product
import kotlinx.coroutines.flow.Flow

interface MarketplaceRepository {
    fun observeProducts(): Flow<List<Product>>
    fun observeMessageThreads(): Flow<List<MessageThread>>
    suspend fun getProduct(productId: String): Product?
    suspend fun createListing(draft: ListingDraft): Product
    suspend fun ensureMessageThread(productId: String)
    suspend fun sendMessage(productId: String, text: String = "", imageUri: String? = null)
}

interface SettingsRepository {
    val distanceUnit: Flow<DistanceUnit>
    suspend fun setDistanceUnit(unit: DistanceUnit)
}

interface AuthRepository {
    fun observeCurrentUserProfile(): Flow<com.loop.app.domain.model.UserProfile?>
    suspend fun currentUserProfile(): com.loop.app.domain.model.UserProfile?
    suspend fun requestPhoneOtp(phoneNumber: String)
    suspend fun verifyPhoneOtp(phoneNumber: String, token: String)
    suspend fun signOut()
    fun isConfigured(): Boolean
}

interface PhoneVerificationRepository {
    suspend fun canRegister(phoneNumber: String): Boolean
    suspend fun registerVerifiedPhone(phoneNumber: String): Boolean
    suspend fun hasVerifiedBadge(phoneNumber: String): Boolean
}