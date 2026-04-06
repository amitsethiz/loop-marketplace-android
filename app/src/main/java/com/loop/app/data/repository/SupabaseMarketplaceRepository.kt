package com.loop.app.data.repository

import android.content.Context
import android.net.Uri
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
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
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
 * - Messages are delivered in real-time via Supabase Realtime channels.
 * - Images are uploaded to the `listing-images` Storage bucket.
 *
 * Falls back to [SampleData] gracefully when the client is null or on any network error.
 */
@Singleton
class SupabaseMarketplaceRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabase: SupabaseClient?,
    private val authRepository: AuthRepository,
    private val metadataLogger: NetworkPostMetadataLogger
) : MarketplaceRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _products = MutableStateFlow<List<Product>>(SampleData.products)
    private val _threads  = MutableStateFlow<List<MessageThread>>(SampleData.messageThreads)

    /** Non-null convenience — returns null when Supabase is not configured. */
    private val db: SupabaseClient? get() = supabase

    init {
        supabase?.let { client ->
            scope.launch { loadProducts(client) }
            scope.launch { loadMessages(client) }
            scope.launch { subscribeToRealtime(client) }
        }
    }

    // ── Public API ────────────────────────────────────────────────────────────

    override fun observeProducts(): Flow<List<Product>> = _products.asStateFlow()
    override fun observeMessageThreads(): Flow<List<MessageThread>> = _threads.asStateFlow()

    override suspend fun getProduct(productId: String): Product? =
        _products.value.firstOrNull { it.id == productId }

    override suspend fun createListing(draft: ListingDraft): Product {
        val metadata      = metadataLogger.captureMetadata()
        val sellerProfile = authRepository.currentUserProfile() ?: SampleData.currentUser
        val productId     = UUID.randomUUID().toString()

        val uploadedUrls = supabase?.let { client ->
            uploadImages(client, draft.imageUrls, productId)
        } ?: draft.imageUrls

        val product = Product(
            id              = productId,
            title           = draft.title,
            description     = draft.description,
            price           = draft.price,
            currency        = draft.currency,
            condition       = draft.condition,
            distanceMiles   = draft.distanceMiles,
            location        = draft.location,
            imageUrls       = uploadedUrls.ifEmpty { draft.imageUrls },
            seller          = sellerProfile,
            deliveryOptions = draft.deliveryOptions,
            metadata        = metadata
        )

        supabase?.let { client ->
            runCatching {
                client.from(PRODUCTS_TABLE).insert(product.toDto())
                // Realtime subscription propagates the insert back automatically
            }.onFailure { e ->
                Log.w(TAG, "Insert product failed — showing optimistically", e)
                _products.update { listOf(product) + it }
            }
        } ?: run {
            _products.update { listOf(product) + it }
        }
        return product
    }

    override suspend fun ensureMessageThread(productId: String) {
        if (_threads.value.none { it.productId == productId }) {
            _threads.update { listOf(MessageThread(productId = productId)) + it }
        }
    }

    override suspend fun sendMessage(productId: String, text: String, imageUri: String?) {
        if (text.isBlank() && imageUri.isNullOrBlank()) return

        val profile    = authRepository.currentUserProfile()
        val senderId   = profile?.id   ?: "anonymous"
        val senderName = profile?.name ?: "User"

        val uploadedImageUrl = if (!imageUri.isNullOrBlank()) {
            supabase?.let { client -> uploadChatImage(client, imageUri, productId) } ?: imageUri
        } else null

        val dto = MessageDto(
            id         = UUID.randomUUID().toString(),
            productId  = productId,
            senderId   = senderId,
            senderName = senderName,
            text       = text,
            imageUrl   = uploadedImageUrl
        )

        supabase?.let { client ->
            runCatching {
                client.from(MESSAGES_TABLE).insert(dto)
            }.onFailure { e ->
                Log.w(TAG, "Send message failed — appending locally", e)
                appendLocalMessage(dto, senderId)
            }
        } ?: appendLocalMessage(dto, senderId)
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private suspend fun loadProducts(client: SupabaseClient) {
        runCatching {
            val dtos = client.from(PRODUCTS_TABLE)
                .select { order("created_at", Order.DESCENDING) }
                .decodeList<ProductDto>()
            _products.value = dtos.map { it.toDomain() }.ifEmpty { SampleData.products }
        }.onFailure { e -> Log.w(TAG, "Load products failed — using sample data", e) }
    }

    private suspend fun loadMessages(client: SupabaseClient) {
        runCatching {
            val currentUserId = authRepository.currentUserProfile()?.id
            val dtos = client.from(MESSAGES_TABLE)
                .select { order("created_at", Order.ASCENDING) }
                .decodeList<MessageDto>()
            _threads.value = dtos.toThreads(currentUserId).ifEmpty { SampleData.messageThreads }
        }.onFailure { e -> Log.w(TAG, "Load messages failed", e) }
    }

    private suspend fun subscribeToRealtime(client: SupabaseClient) {
        runCatching {
            val channel = client.channel("loop-main")

            channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = PRODUCTS_TABLE
            }.onEach { action ->
                runCatching {
                    val dto = Json.decodeFromJsonElement(ProductDto.serializer(), action.record)
                    _products.update { current ->
                        if (current.any { it.id == dto.id }) current
                        else listOf(dto.toDomain()) + current
                    }
                }.onFailure { e -> Log.w(TAG, "Parse realtime product failed", e) }
            }.launchIn(scope)

            channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = MESSAGES_TABLE
            }.onEach { action ->
                runCatching {
                    val currentUserId = authRepository.currentUserProfile()?.id
                    val dto = Json.decodeFromJsonElement(MessageDto.serializer(), action.record)
                    appendLocalMessage(dto, currentUserId)
                }.onFailure { e -> Log.w(TAG, "Parse realtime message failed", e) }
            }.launchIn(scope)

            channel.subscribe()
        }.onFailure { e -> Log.w(TAG, "Realtime subscription failed", e) }
    }

    private fun appendLocalMessage(dto: MessageDto, currentUserId: String?) {
        val message = dto.toDomain(currentUserId)
        _threads.update { threads ->
            val existing = threads.firstOrNull { it.productId == dto.productId }
            if (existing != null) {
                val updated = existing.copy(
                    messages             = existing.messages + message,
                    updatedAtEpochMillis = message.timestampEpochMillis
                )
                listOf(updated) + threads.filter { it.productId != dto.productId }
            } else {
                listOf(
                    MessageThread(
                        productId            = dto.productId,
                        messages             = listOf(message),
                        updatedAtEpochMillis = message.timestampEpochMillis
                    )
                ) + threads
            }
        }
    }

    private suspend fun uploadImages(
        client: SupabaseClient,
        uris: List<String>,
        productId: String
    ): List<String> = withContext(Dispatchers.IO) {
        uris.mapIndexedNotNull { index, uri ->
            runCatching {
                val bytes = readBytes(uri)
                val path  = "listings/$productId/image_$index.jpg"
                client.storage[IMAGES_BUCKET].upload(path, bytes, upsert = true)
                client.storage[IMAGES_BUCKET].publicUrl(path)
            }.onFailure { e -> Log.w(TAG, "Image upload failed: $uri", e) }
             .getOrNull()
        }
    }

    private suspend fun uploadChatImage(
        client: SupabaseClient,
        uri: String,
        productId: String
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = readBytes(uri)
            val path  = "chat/$productId/${UUID.randomUUID()}.jpg"
            client.storage[IMAGES_BUCKET].upload(path, bytes, upsert = false)
            client.storage[IMAGES_BUCKET].publicUrl(path)
        }.onFailure { e -> Log.w(TAG, "Chat image upload failed", e) }
         .getOrNull()
    }

    /**
     * Read raw bytes from a local Android content URI or a remote http(s) URL.
     * Camera captures and gallery picks arrive as content:// URIs that require
     * the application Context to open an InputStream.
     */
    private fun readBytes(uriString: String): ByteArray {
        return if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
            java.net.URL(uriString).readBytes()
        } else {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Could not open InputStream for URI: $uriString")
        }
    }
}
