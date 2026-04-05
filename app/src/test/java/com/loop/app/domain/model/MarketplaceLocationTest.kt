package com.loop.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketplaceLocationTest {

    @Test
    fun `calculateDistanceMiles returns zero for same point`() {
        val point = GeoPoint(latitude = 43.6532, longitude = -79.3832)

        val distance = calculateDistanceMiles(point, point)

        assertEquals(0.0, distance, 0.01)
    }

    @Test
    fun `resolvedDistanceMiles prefers live coordinates when available`() {
        val product = Product(
            id = "item-1",
            title = "Desk",
            description = "Solid wood desk",
            price = 120.0,
            currency = Currency.CAD,
            condition = Condition.USED,
            distanceMiles = 12.0,
            location = GeoPoint(latitude = 43.7008, longitude = -79.4163),
            imageUrls = listOf("content://desk"),
            seller = UserProfile(
                id = "seller-1",
                name = "Sarah",
                memberSince = "Member since 2021",
                rating = 4.9,
                reviewCount = 12,
                bio = "Bio",
                avatarUrl = "",
                phoneNumber = "+14165550000",
                isSmsVerified = true
            ),
            deliveryOptions = DeliveryOptions(pickup = true)
        )

        val distance = product.resolvedDistanceMiles(GeoPoint(latitude = 43.6532, longitude = -79.3832))

        assertTrue(distance < 12.0)
        assertTrue(distance > 0.0)
    }
}