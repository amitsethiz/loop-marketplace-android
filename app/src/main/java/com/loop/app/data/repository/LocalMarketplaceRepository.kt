package com.loop.app.data.repository

import android.content.Context
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.loop.app.data.local.SampleData
import com.loop.app.data.network.NetworkPostMetadataLogger
import com.loop.app.domain.model.ListingDraft
import com.loop.app.domain.model.MarketplaceMessage
import com.loop.app.domain.model.MessageThread
import com.loop.app.domain.model.Product
import com.loop.app.domain.repository.AuthRepository
import com.loop.app.domain.repository.MarketplaceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.marketplaceDataStore by preferencesDataStore(name = "loop_marketplace")

@Singleton
class LocalMarketplaceRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val metadataLogger: NetworkPostMetadataLogger,
    private val authRepository: AuthRepository
) : MarketplaceRepository {

    private val gson = Gson()
    private val productListType = object : TypeToken<List<Product>>() {}.type
    private val threadListType = object : TypeToken<List<MessageThread>>() {}.type

    override fun observeProducts(): Flow<List<Product>> = context.marketplaceDataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { preferences -> decodeProducts(preferences[PRODUCTS_KEY]) }

    override fun observeMessageThreads(): Flow<List<MessageThread>> = context.marketplaceDataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { preferences -> decodeThreads(preferences[THREADS_KEY]) }

    override suspend fun getProduct(productId: String): Product? {
        return decodeProducts(context.marketplaceDataStore.data.first()[PRODUCTS_KEY])
            .firstOrNull { it.id == productId }
    }

    override suspend fun createListing(draft: ListingDraft): Product {
        val metadata = metadataLogger.captureMetadata()
        val sellerProfile = authRepository.currentUserProfile() ?: SampleData.currentUser
        val product = Product(
            id = UUID.randomUUID().toString(),
            title = draft.title,
            description = draft.description,
            price = draft.price,
            currency = draft.currency,
            condition = draft.condition,
            distanceMiles = draft.distanceMiles,
            location = draft.location,
            imageUrls = draft.imageUrls,
            seller = sellerProfile,
            deliveryOptions = draft.deliveryOptions,
            metadata = metadata
        )
        context.marketplaceDataStore.edit { preferences ->
            preferences[PRODUCTS_KEY] = gson.toJson(listOf(product) + decodeProducts(preferences[PRODUCTS_KEY]))
        }
        return product
    }

    override suspend fun ensureMessageThread(productId: String) {
        context.marketplaceDataStore.edit { preferences ->
            val threads = decodeThreads(preferences[THREADS_KEY]).toMutableList()
            if (threads.none { it.productId == productId }) {
                threads.add(0, MessageThread(productId = productId))
                preferences[THREADS_KEY] = gson.toJson(sortThreads(threads))
            }
        }
    }

    override suspend fun sendMessage(productId: String, text: String, imageUri: String?) {
        if (text.isBlank() && imageUri.isNullOrBlank()) return
        val timestamp = System.currentTimeMillis()
        val message = MarketplaceMessage(
            id = UUID.randomUUID().toString(),
            text = text,
            imageUri = imageUri,
            timestampEpochMillis = timestamp,
            isSentByMe = true
        )
        context.marketplaceDataStore.edit { preferences ->
            val threads = decodeThreads(preferences[THREADS_KEY]).toMutableList()
            val existingIndex = threads.indexOfFirst { it.productId == productId }
            val existingThread = if (existingIndex >= 0) threads.removeAt(existingIndex) else MessageThread(productId = productId)
            threads.add(
                0,
                existingThread.copy(
                    messages = existingThread.messages + message,
                    updatedAtEpochMillis = timestamp
                )
            )
            preferences[THREADS_KEY] = gson.toJson(sortThreads(threads))
        }
    }

    private fun decodeProducts(json: String?): List<Product> = runCatching {
        if (json.isNullOrBlank()) SampleData.products else gson.fromJson(json, productListType) ?: SampleData.products
    }.getOrDefault(SampleData.products)

    private fun decodeThreads(json: String?): List<MessageThread> = sortThreads(runCatching {
        if (json.isNullOrBlank()) SampleData.messageThreads else gson.fromJson(json, threadListType) ?: SampleData.messageThreads
    }.getOrDefault(SampleData.messageThreads))

    private fun sortThreads(threads: List<MessageThread>): List<MessageThread> {
        return threads.sortedByDescending { thread ->
            thread.messages.lastOrNull()?.timestampEpochMillis ?: thread.updatedAtEpochMillis
        }
    }

    private companion object {
        val PRODUCTS_KEY = stringPreferencesKey("products_json")
        val THREADS_KEY = stringPreferencesKey("threads_json")
    }
}