package com.loop.app.data.remote.dto

import com.loop.app.domain.model.Condition
import com.loop.app.domain.model.Currency
import com.loop.app.domain.model.DeliveryOptions
import com.loop.app.domain.model.GeoPoint
import com.loop.app.domain.model.Product
import com.loop.app.domain.model.UserProfile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Data Transfer Object for a product listing stored in Supabase `products` table.
 *
 * We intentionally flatten the nested domain objects (seller, deliveryOptions, location)
 * into individual columns so the Supabase Postgrest client can read/write them
 * without needing a custom JSON converter.
 */
@Serializable
data class ProductDto(
    val id: String,
    val title: String,
    val description: String,
    val price: Double,
    val currency: String = "CAD",
    val condition: String = "USED",

    @SerialName("distance_miles")
    val distanceMiles: Double = 0.0,

    val latitude: Double? = null,
    val longitude: Double? = null,

    @SerialName("image_urls")
    val imageUrls: List<String> = emptyList(),

    // Seller snapshot — denormalised so queries stay simple without joins
    @SerialName("seller_id")
    val sellerId: String,

    @SerialName("seller_name")
    val sellerName: String = "",

    @SerialName("seller_rating")
    val sellerRating: Double = 5.0,

    @SerialName("seller_review_count")
    val sellerReviewCount: Int = 0,

    @SerialName("seller_avatar_url")
    val sellerAvatarUrl: String = "",

    @SerialName("seller_phone")
    val sellerPhone: String = "",

    @SerialName("seller_member_since")
    val sellerMemberSince: String = "Member on Loop",

    // Delivery options
    @SerialName("delivery_pickup")
    val deliveryPickup: Boolean = true,

    @SerialName("delivery_doorstep_free")
    val deliveryDoorstepFree: Boolean = false,

    @SerialName("delivery_doorstep_fee")
    val deliveryDoorstepFee: Int? = null,

    @SerialName("created_at")
    val createdAt: String? = null
) {
    /** Map the flat DTO back to the rich domain [Product] model. */
    fun toDomain(): Product = Product(
        id = id,
        title = title,
        description = description,
        price = price,
        currency = runCatching { Currency.valueOf(currency) }.getOrDefault(Currency.CAD),
        condition = runCatching { Condition.valueOf(condition) }.getOrDefault(Condition.USED),
        distanceMiles = distanceMiles,
        location = if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null,
        imageUrls = imageUrls,
        seller = UserProfile(
            id = sellerId,
            name = sellerName,
            memberSince = sellerMemberSince,
            rating = sellerRating,
            reviewCount = sellerReviewCount,
            bio = "",
            avatarUrl = sellerAvatarUrl,
            phoneNumber = sellerPhone,
            isSmsVerified = true
        ),
        deliveryOptions = DeliveryOptions(
            pickup = deliveryPickup,
            doorstepFree = deliveryDoorstepFree,
            doorstepFeeAmount = deliveryDoorstepFee
        )
    )
}

/** Map a domain [Product] to a flat [ProductDto] ready for insertion. */
fun Product.toDto(): ProductDto = ProductDto(
    id = id,
    title = title,
    description = description,
    price = price,
    currency = currency.name,
    condition = condition.name,
    distanceMiles = distanceMiles,
    latitude = location?.latitude,
    longitude = location?.longitude,
    imageUrls = imageUrls,
    sellerId = seller.id,
    sellerName = seller.name,
    sellerRating = seller.rating,
    sellerReviewCount = seller.reviewCount,
    sellerAvatarUrl = seller.avatarUrl,
    sellerPhone = seller.phoneNumber,
    sellerMemberSince = seller.memberSince,
    deliveryPickup = deliveryOptions.pickup,
    deliveryDoorstepFree = deliveryOptions.doorstepFree,
    deliveryDoorstepFee = deliveryOptions.doorstepFeeAmount
)
