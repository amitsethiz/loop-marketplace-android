package com.loop.app.domain.usecase

import com.loop.app.domain.model.ListingDraft
import com.loop.app.domain.model.DistanceUnit
import com.loop.app.domain.model.MessageThread
import com.loop.app.domain.model.Product
import com.loop.app.domain.model.UserProfile
import com.loop.app.domain.repository.AuthRepository
import com.loop.app.domain.repository.MarketplaceRepository
import com.loop.app.domain.repository.PhoneVerificationRepository
import com.loop.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveProductsUseCase @Inject constructor(
    private val repository: MarketplaceRepository
) {
    operator fun invoke(): Flow<List<Product>> = repository.observeProducts()
}

class ObserveMessageThreadsUseCase @Inject constructor(
    private val repository: MarketplaceRepository
) {
    operator fun invoke(): Flow<List<MessageThread>> = repository.observeMessageThreads()
}

class ObserveDistanceUnitUseCase @Inject constructor(
    private val repository: SettingsRepository
) {
    operator fun invoke(): Flow<DistanceUnit> = repository.distanceUnit
}

class SetDistanceUnitUseCase @Inject constructor(
    private val repository: SettingsRepository
) {
    suspend operator fun invoke(unit: DistanceUnit) = repository.setDistanceUnit(unit)
}

class ValidateListingUseCase @Inject constructor() {
    operator fun invoke(draft: ListingDraft): String? {
        if (draft.imageUrls.isEmpty()) return "Add at least one photo."
        if (draft.imageUrls.size > 5) return "You can upload up to 5 photos."
        if (draft.title.isBlank()) return "Add a title."
        if (draft.description.isBlank()) return "Add a description."
        if (draft.description.length > 5000) return "Description must be 5000 characters or less."
        if (draft.price <= 0.0) return "Price must be greater than zero."
        if (!draft.deliveryOptions.pickup && !draft.deliveryOptions.doorstepFree && draft.deliveryOptions.doorstepFeeAmount == null) {
            return "Select at least one delivery option."
        }
        if (draft.deliveryOptions.doorstepFeeAmount != null && draft.deliveryOptions.doorstepFeeAmount <= 0) {
            return "Doorstep fee must be a positive whole number."
        }
        return null
    }
}

class CreateListingUseCase @Inject constructor(
    private val repository: MarketplaceRepository,
    private val validateListingUseCase: ValidateListingUseCase
) {
    suspend operator fun invoke(draft: ListingDraft): Result<Product> {
        val validationError = validateListingUseCase(draft)
        return if (validationError == null) {
            Result.success(repository.createListing(draft))
        } else {
            Result.failure(IllegalArgumentException(validationError))
        }
    }
}

class EnsureMessageThreadUseCase @Inject constructor(
    private val repository: MarketplaceRepository
) {
    suspend operator fun invoke(productId: String) = repository.ensureMessageThread(productId)
}

class SendMessageUseCase @Inject constructor(
    private val repository: MarketplaceRepository
) {
    suspend operator fun invoke(productId: String, text: String = "", imageUri: String? = null) {
        repository.sendMessage(productId = productId, text = text, imageUri = imageUri)
    }
}

class ObserveCurrentUserProfileUseCase @Inject constructor(
    private val repository: AuthRepository
) {
    operator fun invoke(): Flow<UserProfile?> = repository.observeCurrentUserProfile()
}

class RequestPhoneOtpUseCase @Inject constructor(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(phoneNumber: String) = repository.requestPhoneOtp(phoneNumber)
}

class VerifyPhoneOtpUseCase @Inject constructor(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(phoneNumber: String, token: String) = repository.verifyPhoneOtp(phoneNumber, token)
}

class SignOutUseCase @Inject constructor(
    private val repository: AuthRepository
) {
    suspend operator fun invoke() = repository.signOut()
}

class IsAuthConfiguredUseCase @Inject constructor(
    private val repository: AuthRepository
) {
    operator fun invoke(): Boolean = repository.isConfigured()
}

class CanRegisterPhoneNumberUseCase @Inject constructor(
    private val repository: PhoneVerificationRepository
) {
    suspend operator fun invoke(phoneNumber: String): Boolean = repository.canRegister(phoneNumber)
}

class RegisterVerifiedPhoneUseCase @Inject constructor(
    private val repository: PhoneVerificationRepository
) {
    suspend operator fun invoke(phoneNumber: String): Boolean = repository.registerVerifiedPhone(phoneNumber)
}

class HasVerifiedBadgeUseCase @Inject constructor(
    private val repository: PhoneVerificationRepository
) {
    suspend operator fun invoke(phoneNumber: String): Boolean = repository.hasVerifiedBadge(phoneNumber)
}