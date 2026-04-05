package com.loop.app.data.firebase

import com.loop.app.domain.model.ListingDraft

/**
 * Placeholder interfaces for the eventual Firebase-backed implementation.
 * Kept dependency-free so the project remains editable even before Firebase SDKs are added.
 */
interface FirebasePhoneAuthDataSource {
    suspend fun sendVerificationCode(phoneNumber: String)
    suspend fun verifyCode(verificationId: String, code: String): Boolean
}

interface FirestoreListingDataSource {
    suspend fun createListing(draft: ListingDraft, imageUrls: List<String>, metadata: Map<String, Any?>)
}

interface FirebaseStorageImageDataSource {
    suspend fun uploadListingImages(localUris: List<String>): List<String>
}