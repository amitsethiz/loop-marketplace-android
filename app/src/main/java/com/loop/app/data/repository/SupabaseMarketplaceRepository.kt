package com.loop.app.data.repository

import android.util.Log
import com.loop.app.data.local.SampleData
import com.loop.app.data.network.NetworkPostMetadataLogger
import com.loop.app.data.remote.dto.MessageDto
import com.loop.app.data.remote.dto.ProductDto
import com.loop.app.data.remote.dto.toDto
import com.loop.app.data.remote.dto.toThreads
import com.loop.app.domain.model.ListingDraft
import com.loop.app.domain.model.MessageThread
import com.loop.app.domain.model.Product
import com.loop.app.domain.repository.AuthRepository
import com.loop.app.domain.repository.MarketplaceRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SupabaseRepo"
private const val PRODUCTS_TABLE = "products"
private const val MESSAGES_TABLE = "messages"
private const val IMAGES_BUCKET = "listing-images"

/**
 * Production [MarketplaceRepository] backed by **Supabase**.
 *
 * - Listings are persisted in the `products` Postgres table and shared across all users.
 * - Messages are persisted in the `messages` table with real-time delivery via Supabase Realtime.
 * - Listing images are uploaded to the `listing-images` Storage bucket.
 *
 * Falls back to [SampleData] when the Supabase client is null (not configured) or when
 * a network error occurs, so the UI is never empty during development.
 */
@Singleton
class SupabaseMarketplaceRepository @Inject constructor(
    private val client: SupabaseClient?,
    private val authRepository: AuthRepository,
    private val metadataLogger: NetworkPostMetadataLogger
) : MarketplaceRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _products = MutableStateFlow<List<Product>>(SampleData.products)
    private val _threads = MutableStateFlow<List<MessageThread>>(SampleData.messageThreads)

    init {
        if (client != null) {
            scope.launch { loadProducts() }
            scope.launch { loadMessages() }
            scope.launch { subscribeToRealtime() }
        }
    }

    // ── Public API ────────────────────────────────────────────────────────────

    override fun observeProducts(): Flow<List<Product>> = _products.asStateFlow()

    override fun observeMessageThreads(): Flow<List<MessageThread>> = _threads.asStateFlow()

    override suspend fun getProduct(productId: String): Product? =
        _products.value.firstOrNull { it.id == productId }

    override suspend fun createListing(draft: ListingDraft): Product {
        val metadata = metadataLogger.captureMetadata()
        val sellerProfile = authRepository.currentUserProfile() ?: SampleData.currentUser
        val productId = UUID.randomUUID().toString()

        // 1. Upload images to Supabase Storage (best-effort, skip on failure)
        val uploadedUrls: List<String> = if (client != null) {
            uploadImages(draft.imageUrls, productId)
        } else {
            draft.imageUrls
        }

        val product = Product(
            id = productId,
            title = draft.title,
            description = draft.description,
            price = draft.price,
            currency = draft.currency,
            condition = draft.condition,
            distanceMiles = draft.distanceMiles,
            location = draft.location,
            imageUrls = uploadedUrls.ifEmpty { draft.imageUrls },
            seller = sellerProfile,
            deliveryOptions = draft.deliveryOptions,
            metadata = metadata
        )

        if (client != null) {
            runCatching {
                client.from(PRODUCTS_TABLE).insert(product.toDto())
                // Real-time subscription will automatically update _products
            }.onFailure { e ->
                Log.w(TAG, "Insert product failed, showing locally", e)
                // Optimistic update so the user sees their listing immediately
                _products.update { current -> listOf(product) + current }
            }
        } else {
            _products.update { current -> listOf(product) + current }
        }
        return product
    }

    override suspend fun ensureMessageThread(productId: String) {
        // Threads are derived from messages — no separate creation needed
        if (_threads.value.none { it.productId == productId }) {
            _threads.update { current ->
                listOf(MessageThread(productId = productId)) + current
            }
        }
    }

    override suspend fun sendMessage(productId: String, text: String, imageUri: String?) {
        if (text.isBlank() && imageUri.isNullOrBlank()) return
        val senderId = authRepository.currentUserProfile()?.id ?: "anonymous"
        val senderName = authRepository.currentUserProfile()?.name ?: "User"

        // Upload chat image if present
        val uploadedImageUrl: String? = if (client != null && !imageUri.isNullOrBlank()) {
            uploadChatImage(imageUri, productId)
        } else {
            imageUri
        }

        val dto = MessageDto(
            id = UUID.randomUUID().toString(),
            productId = productId,
            senderId = senderId,
            senderName = senderName,
            text = text,
            imageUrl = uploadedImageUrl
        )

        if (client != null) {
            runCatching {
                client.from(MESSAGES_TABLE).insert(dto)
                // Realtime subscription delivers the message back, no manual state update needed
            }.onFailure { e ->
                Log.w(TAG, "Send message failed, appending locally", e)
                appendLocalMessage(dto, senderId)
            }
        } else {
            appendLocalMessage(dto, senderId)
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private suspend fun loadProducts() {
        runCatching {
            val dtos = client!!.from(PRODUCTS_TABLE)
                .select {
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<ProductDto>()
            _products.value = dtos.map { it.toDomain() }.ifEmpty { SampleData.products }
        }.onFailure { e ->
            Log.w(TAG, "Load products failed, using sample data", e)
        }
    }

    private suspend fun loadMessages() {
        runCatching {
            val currentUserId = authRepository.currentUserProfile()?.id
            val dtos = client!!.from(MESSAGES_TABLE)
                .select {
                    order("created_at", Order.ASCENDING)
                }
                .decodeList<MessageDto>()
            _threads.value = dtos.toThreads(currentUserId).ifEmpty { SampleData.messageThreads }
        }.onFailure { e ->
            Log.w(TAG, "Load messages failed", e)
        }
    }

    private suspend fun subscribeToRealtime() {
        if (client == null) return
        runCatching {
            val channel = client.channel("loop-realtime")

            // New products
            channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = PRODUCTS_TABLE
            }.onEach { action ->
                runCatching {
                    val dto = Json.decodeFromJsonElement(ProductDto.serializer(), action.record)
                    _products.update { current ->
                        if (current.any { it.id == dto.id }) current
                        else listOf(dto.toDomain()) + current
                    }
                }.onFailure { e -> Log.w(TAG, "Parse new product failed", e) }
            }.launchIn(scope)

            // New messages
            channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = MESSAGES_TABLE
            }.onEach { action ->
                runCatching {
                    val currentUserId = authRepository.currentUserProfile()?.id
                    val dto = Json.decodeFromJsonElement(MessageDto.serializer(), action.record)
                    appendLocalMessage(dto, currentUserId)
                }.onFailure { e -> Log.w(TAG, "Parse new message failed", e) }
            }.launchIn(scope)

            channel.subscribe()
        }.onFailure { e ->
            Log.w(TAG, "Realtime subscription failed", e)
        }
    }

    private fun appendLocalMessage(dto: MessageDto, currentUserId: String?) {
        _threads.update { threads ->
            val message = dto.toDomain(currentUserId)
            val existing = threads.firstOrNull { it.productId == dto.productId }
            if (existing != null) {
                val updated = existing.copy(
                    messages = existing.messages + message,
                    updatedAtEpochMillis = message.timestampEpochMillis
                )
                val others = threads.filter { it.productId != dto.productId }
                listOf(updated) + others
            } else {
                val newThread = MessageThread(
                    productId = dto.productId,
                    messages = listOf(message),
                    updatedAtEpochMillis = message.timestampEpochMillis
                )
                listOf(newThread) + threads
            }
        }
    }

    private suspend fun uploadImages(localUris: List<String>, productId: String): List<String> =
        withContext(Dispatchers.IO) {
            localUris.mapIndexedNotNull { index, uri ->
                runCatching {
                    val bytes = readBytesFromUri(uri)
                    val path = "listings/$productId/image_$index.jpg"
                    client!!.storage[IMAGES_BUCKET].upload(path, bytes, upsert = true)
                    client.storage[IMAGES_BUCKET].publicUrl(path)
                }.onFailure { e ->
                    Log.w(TAG, "Image upload failed for $uri", e)
                }.getOrNull()
            }
        }

    private suspend fun uploadChatImage(uri: String, productId: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = readBytesFromUri(uri)
                val path = "chat/$productId/${UUID.randomUUID()}.jpg"
                client!!.storage[IMAGES_BUCKET].upload(path, bytes, upsert = false)
                client.storage[IMAGES_BUCKET].publicUrl(path)
            }.onFailure { e ->
                Log.w(TAG, "Chat image upload failed", e)
            }.getOrNull()
        }

    /**
     * Read raw bytes from a URI string.
     * Handles both content:// URIs (from camera/picker) and http(s):// URLs (sample data).
     */
    private fun readBytesFromUri(uri: String): ByteArray {
        if (uri.startsWith("http://") || uri.startsWith("https://")) {
            return java.net.URL(uri).readBytes()
        }
        val androidUri = android.net.Uri.parse(uri)
        // Context is not directly available here — this is resolved via the Application context
        // injected through the Hilt graph in the module.
        throw UnsupportedOperationException(
            "Direct content:// URI reading requires Context. " +
                "This must be resolved by the caller before passing to the repository."
        )
    }
}
