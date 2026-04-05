package com.loop.app.domain.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class DistanceUnit(val label: String, val shortLabel: String) {
    MILES("Miles", "mi"),
    KILOMETERS("Kilometers", "km");

    fun fromMiles(miles: Double): Double = if (this == MILES) miles else miles * 1.60934

    fun displayRadiusToMiles(radius: Int): Double = if (this == MILES) {
        radius.toDouble()
    } else {
        radius / 1.60934
    }
}

enum class DeliveryFilter(val label: String) {
    ALL("All"),
    PICKUP("Pickup"),
    FREE_DELIVERY("Free Delivery")
}

enum class Condition(val label: String) {
    NEW("New"),
    USED("Used")
}

enum class Currency(val symbol: String) {
    CAD("C$"),
    USD("$"),
    EUR("€")
}

data class DeliveryOptions(
    val pickup: Boolean = true,
    val doorstepFree: Boolean = false,
    val doorstepFeeAmount: Int? = null
) {
    fun matches(filter: DeliveryFilter): Boolean = when (filter) {
        DeliveryFilter.ALL -> true
        DeliveryFilter.PICKUP -> pickup
        DeliveryFilter.FREE_DELIVERY -> doorstepFree
    }

    fun tags(): List<String> = buildList {
        if (pickup) add("Pickup")
        if (doorstepFree) add("Free Delivery")
        doorstepFeeAmount?.let { add("Delivery (\$$it)") }
    }
}

data class UserProfile(
    val id: String,
    val name: String,
    val memberSince: String,
    val rating: Double,
    val reviewCount: Int,
    val bio: String,
    val avatarUrl: String,
    val phoneNumber: String,
    val isSmsVerified: Boolean,
    val activeNow: Boolean = true
)

data class PostMetadata(
    val ipAddress: String,
    val createdAtEpochMillis: Long,
    val requestSource: String
)

data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

data class Product(
    val id: String,
    val title: String,
    val description: String,
    val price: Double,
    val currency: Currency,
    val condition: Condition,
    val distanceMiles: Double,
    val location: GeoPoint? = null,
    val imageUrls: List<String>,
    val seller: UserProfile,
    val deliveryOptions: DeliveryOptions,
    val metadata: PostMetadata? = null
)

fun calculateDistanceMiles(from: GeoPoint, to: GeoPoint): Double {
    val latitudeDelta = Math.toRadians(to.latitude - from.latitude)
    val longitudeDelta = Math.toRadians(to.longitude - from.longitude)
    val startLatitude = Math.toRadians(from.latitude)
    val endLatitude = Math.toRadians(to.latitude)
    val haversine = sin(latitudeDelta / 2).pow(2.0) +
        cos(startLatitude) * cos(endLatitude) * sin(longitudeDelta / 2).pow(2.0)
    return 2 * EARTH_RADIUS_MILES * asin(sqrt(haversine.coerceIn(0.0, 1.0)))
}

fun Product.resolvedDistanceMiles(userLocation: GeoPoint?): Double {
    return if (userLocation != null && location != null) {
        calculateDistanceMiles(userLocation, location)
    } else {
        distanceMiles
    }
}

data class MarketplaceMessage(
    val id: String,
    val text: String = "",
    val imageUri: String? = null,
    val timestampEpochMillis: Long,
    val isSentByMe: Boolean
)

data class MessageThread(
    val productId: String,
    val messages: List<MarketplaceMessage> = emptyList(),
    val updatedAtEpochMillis: Long = 0L
)

data class ListingDraft(
    val title: String,
    val description: String,
    val price: Double,
    val currency: Currency,
    val condition: Condition,
    val imageUrls: List<String>,
    val deliveryOptions: DeliveryOptions,
    val location: GeoPoint? = null,
    val distanceMiles: Double = 4.0
)

private const val EARTH_RADIUS_MILES = 3958.7613