package com.loop.app.data.local

import com.loop.app.domain.model.Condition
import com.loop.app.domain.model.Currency
import com.loop.app.domain.model.DeliveryOptions
import com.loop.app.domain.model.GeoPoint
import com.loop.app.domain.model.MarketplaceMessage
import com.loop.app.domain.model.MessageThread
import com.loop.app.domain.model.Product
import com.loop.app.domain.model.UserProfile

object SampleData {
    val currentUser = UserProfile(
        id = "seller-001",
        name = "Sarah M.",
        memberSince = "Member since 2021",
        rating = 4.9,
        reviewCount = 128,
        bio = "Curating quality furniture, decor, and home office finds across Toronto.",
        avatarUrl = "https://images.unsplash.com/photo-1494790108377-be9c29b29330?auto=format&fit=crop&w=400&q=80",
        phoneNumber = "+14165550111",
        isSmsVerified = true
    )

    private val secondSeller = UserProfile(
        id = "seller-002",
        name = "Marcus P.",
        memberSince = "Member since 2020",
        rating = 4.7,
        reviewCount = 82,
        bio = "Tech and gaming listings with quick same-day pickup.",
        avatarUrl = "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=400&q=80",
        phoneNumber = "+14165550112",
        isSmsVerified = true,
        activeNow = false
    )

    val products = listOf(
        Product(
            id = "item-1001",
            title = "Mid-Century Accent Chair",
            description = "Walnut frame, olive upholstery, and freshly cleaned cushions. Minor wear on the legs.",
            price = 85.0,
            currency = Currency.CAD,
            condition = Condition.USED,
            distanceMiles = 3.0,
            location = GeoPoint(latitude = 43.6629, longitude = -79.3957),
            imageUrls = listOf(
                "https://images.unsplash.com/photo-1505693416388-ac5ce068fe85?auto=format&fit=crop&w=900&q=80"
            ),
            seller = currentUser,
            deliveryOptions = DeliveryOptions(pickup = true, doorstepFree = true)
        ),
        Product(
            id = "item-1002",
            title = "Standing Desk with Cable Tray",
            description = "Electric sit-stand desk with memory presets, oak top, and hidden cable tray.",
            price = 240.0,
            currency = Currency.CAD,
            condition = Condition.USED,
            distanceMiles = 8.5,
            location = GeoPoint(latitude = 43.6454, longitude = -79.4016),
            imageUrls = listOf(
                "https://images.unsplash.com/photo-1518455027359-f3f8164ba6bd?auto=format&fit=crop&w=900&q=80"
            ),
            seller = secondSeller,
            deliveryOptions = DeliveryOptions(pickup = true, doorstepFeeAmount = 15)
        ),
        Product(
            id = "item-1003",
            title = "Mirrorless Camera Kit",
            description = "Camera body, prime lens, extra battery, and camera sling. Excellent for creators.",
            price = 640.0,
            currency = Currency.CAD,
            condition = Condition.USED,
            distanceMiles = 15.0,
            location = GeoPoint(latitude = 43.7008, longitude = -79.4163),
            imageUrls = listOf(
                "https://images.unsplash.com/photo-1516035069371-29a1b244cc32?auto=format&fit=crop&w=900&q=80"
            ),
            seller = secondSeller,
            deliveryOptions = DeliveryOptions(pickup = true)
        ),
        Product(
            id = "item-1004",
            title = "Handmade Ceramic Vase Set",
            description = "Set of three neutral-toned handmade vases. Great as a centerpiece or shelf styling piece.",
            price = 36.0,
            currency = Currency.CAD,
            condition = Condition.NEW,
            distanceMiles = 5.5,
            location = GeoPoint(latitude = 43.6487, longitude = -79.3725),
            imageUrls = listOf(
                "https://images.unsplash.com/photo-1616627453015-45f25d7b3a0d?auto=format&fit=crop&w=900&q=80"
            ),
            seller = currentUser,
            deliveryOptions = DeliveryOptions(pickup = true, doorstepFree = true)
        )
    )

    val messageThreads = listOf(
        MessageThread(
            productId = "item-1002",
            messages = listOf(
                MarketplaceMessage(
                    id = "msg-1002-1",
                    text = "Hi! Is this standing desk still available?",
                    timestampEpochMillis = 1_710_000_000_000,
                    isSentByMe = true
                ),
                MarketplaceMessage(
                    id = "msg-1002-2",
                    text = "Yes, it is. I can do pickup this evening.",
                    timestampEpochMillis = 1_710_000_120_000,
                    isSentByMe = false
                )
            ),
            updatedAtEpochMillis = 1_710_000_120_000
        )
    )
}