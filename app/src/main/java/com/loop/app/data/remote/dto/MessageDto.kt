package com.loop.app.data.remote.dto

import com.loop.app.domain.model.MarketplaceMessage
import com.loop.app.domain.model.MessageThread
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

/**
 * Data Transfer Object for a chat message stored in Supabase `messages` table.
 */
@Serializable
data class MessageDto(
    val id: String,

    @SerialName("product_id")
    val productId: String,

    @SerialName("sender_id")
    val senderId: String,

    @SerialName("sender_name")
    val senderName: String = "",

    val text: String = "",

    @SerialName("image_url")
    val imageUrl: String? = null,

    @SerialName("created_at")
    val createdAt: String? = null
) {
    /**
     * Map DTO to domain [MarketplaceMessage].
     * [currentUserId] is used to determine whether the message was sent by the local user.
     */
    fun toDomain(currentUserId: String?): MarketplaceMessage = MarketplaceMessage(
        id = id,
        text = text,
        imageUri = imageUrl,
        timestampEpochMillis = parseTimestamp(createdAt),
        isSentByMe = senderId == currentUserId
    )

    private fun parseTimestamp(iso: String?): Long {
        if (iso.isNullOrBlank()) return System.currentTimeMillis()
        return runCatching {
            Instant.parse(iso).toEpochMilli()
        }.getOrDefault(System.currentTimeMillis())
    }
}

/** Group a list of [MessageDto]s by productId into [MessageThread]s. */
fun List<MessageDto>.toThreads(currentUserId: String?): List<MessageThread> {
    return groupBy { it.productId }
        .map { (productId, messages) ->
            val sorted = messages.sortedBy { it.createdAt }
            MessageThread(
                productId = productId,
                messages = sorted.map { it.toDomain(currentUserId) },
                updatedAtEpochMillis = sorted.lastOrNull()
                    ?.let { runCatching { Instant.parse(it.createdAt).toEpochMilli() }.getOrDefault(0L) }
                    ?: 0L
            )
        }
        .sortedByDescending { it.updatedAtEpochMillis }
}
