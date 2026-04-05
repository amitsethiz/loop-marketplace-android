package com.loop.app.data.repository

import com.loop.app.data.local.SampleData
import com.loop.app.data.network.IpAddressService
import com.loop.app.data.network.IpifyResponse
import com.loop.app.data.network.NetworkPostMetadataLogger
import com.loop.app.domain.model.Condition
import com.loop.app.domain.model.Currency
import com.loop.app.domain.model.DeliveryOptions
import com.loop.app.domain.model.GeoPoint
import com.loop.app.domain.model.ListingDraft
import com.loop.app.domain.model.UserProfile
import com.loop.app.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeMarketplaceRepositoryTest {

    private val authenticatedProfile = UserProfile(
        id = "auth-user-1",
        name = "Loop User •0001",
        memberSince = "Member on Loop",
        rating = 5.0,
        reviewCount = 0,
        bio = "Verified through test auth.",
        avatarUrl = "",
        phoneNumber = "+14165550001",
        isSmsVerified = true
    )

    private val repository = FakeMarketplaceRepository(
        metadataLogger = NetworkPostMetadataLogger(
            ipAddressService = object : IpAddressService {
                override suspend fun getIp(format: String): IpifyResponse = IpifyResponse(ip = "127.0.0.1")
            }
        ),
        authRepository = object : AuthRepository {
            override fun observeCurrentUserProfile(): Flow<UserProfile?> = flowOf(authenticatedProfile)
            override suspend fun currentUserProfile(): UserProfile? = authenticatedProfile
            override suspend fun requestPhoneOtp(phoneNumber: String) = Unit
            override suspend fun verifyPhoneOtp(phoneNumber: String, token: String) = Unit
            override suspend fun signOut() = Unit
            override fun isConfigured(): Boolean = true
        }
    )

    @Test
    fun createListing_addsNewProductToFront() = runTest {
        val draft = ListingDraft(
            title = "Desk Lamp",
            description = "Warm light with dimmer.",
            price = 25.0,
            currency = Currency.CAD,
            condition = Condition.USED,
            imageUrls = listOf("content://lamp"),
            deliveryOptions = DeliveryOptions(pickup = true),
            location = GeoPoint(latitude = 43.6532, longitude = -79.3832)
        )

        val product = repository.createListing(draft)
        val products = repository.observeProducts().first()

        assertEquals(product.id, products.first().id)
        assertEquals(draft.location, product.location)
        assertEquals(authenticatedProfile.id, product.seller.id)
        assertNotNull(product.metadata)
    }

    @Test
    fun sendMessage_createsThreadAndAppendsMessage() = runTest {
        val productId = "item-1001"

        repository.ensureMessageThread(productId)
        repository.sendMessage(productId = productId, text = "Still available?", imageUri = null)

        val thread = repository.observeMessageThreads().first().first { it.productId == productId }

        assertTrue(thread.messages.isNotEmpty())
        assertEquals("Still available?", thread.messages.last().text)
        assertTrue(thread.messages.last().isSentByMe)
    }

    @Test
    fun seededThreads_areAvailableByDefault() = runTest {
        val threads = repository.observeMessageThreads().first()

        assertTrue(threads.any { it.productId == SampleData.messageThreads.first().productId })
    }
}