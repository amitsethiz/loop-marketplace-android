package com.loop.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loop.app.BuildConfig
import com.loop.app.domain.model.Condition
import com.loop.app.domain.model.Currency
import com.loop.app.domain.model.DeliveryFilter
import com.loop.app.domain.model.DeliveryOptions
import com.loop.app.domain.model.DistanceUnit
import com.loop.app.domain.model.GeoPoint
import com.loop.app.domain.model.ListingDraft
import com.loop.app.domain.model.MessageThread
import com.loop.app.domain.model.Product
import com.loop.app.domain.model.UserProfile
import com.loop.app.domain.model.resolvedDistanceMiles
import com.loop.app.domain.usecase.CreateListingUseCase
import com.loop.app.domain.usecase.EnsureMessageThreadUseCase
import com.loop.app.domain.usecase.IsAuthConfiguredUseCase
import com.loop.app.domain.usecase.ObserveDistanceUnitUseCase
import com.loop.app.domain.usecase.ObserveCurrentUserProfileUseCase
import com.loop.app.domain.usecase.ObserveMessageThreadsUseCase
import com.loop.app.domain.usecase.ObserveProductsUseCase
import com.loop.app.domain.usecase.RequestPhoneOtpUseCase
import com.loop.app.domain.usecase.SendMessageUseCase
import com.loop.app.domain.usecase.SetDistanceUnitUseCase
import com.loop.app.domain.usecase.SignOutUseCase
import com.loop.app.domain.usecase.VerifyPhoneOtpUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

enum class LoopTab { HOME, POST, MESSAGES, PROFILE, DETAILS }

data class HomeFilters(
    val query: String = "",
    val radius: Int = 25,
    val condition: String = "All",
    val minPrice: String = "",
    val maxPrice: String = "",
    val delivery: DeliveryFilter = DeliveryFilter.ALL,
    val showFilters: Boolean = false
) {
    val activeFilterCount: Int
        get() = listOf(
            condition != "All",
            minPrice.isNotBlank() || maxPrice.isNotBlank(),
            delivery != DeliveryFilter.ALL
        ).count { it }
}

data class PostFormState(
    val photos: List<String> = emptyList(),
    val currency: Currency = Currency.CAD,
    val price: String = "",
    val condition: Condition = Condition.USED,
    val title: String = "",
    val description: String = "",
    val pickup: Boolean = true,
    val doorstepFree: Boolean = false,
    val doorstepWithFee: Boolean = false,
    val feeAmount: String = "",
    val error: String? = null,
    val successMessage: String? = null
)

data class AuthFormState(
    val phoneNumber: String = "",
    val otpCode: String = "",
    val isRequestingOtp: Boolean = false,
    val isVerifyingOtp: Boolean = false,
    val isAwaitingOtp: Boolean = false,
    val infoMessage: String? = null,
    val errorMessage: String? = null
) {
    val isBusy: Boolean
        get() = isRequestingOtp || isVerifyingOtp
}

data class ChatMessage(
    val id: String,
    val text: String,
    val imageUri: String? = null,
    val timestamp: String,
    val isSentByMe: Boolean
)

data class LoopUiState(
    val activeTab: LoopTab = LoopTab.HOME,
    val searchFocusToken: Int = 0,
    val distanceUnit: DistanceUnit = DistanceUnit.MILES,
    val isUsingLiveLocation: Boolean = false,
    val isAuthConfigured: Boolean = false,
    val currentUserProfile: UserProfile? = null,
    val homeFilters: HomeFilters = HomeFilters(),
    val products: List<Product> = emptyList(),
    val filteredProducts: List<Product> = emptyList(),
    val selectedProductId: String? = null,
    val activeConversationProductId: String? = null,
    val activeProfile: UserProfile? = null,
    val authForm: AuthFormState = AuthFormState(),
    val postForm: PostFormState = PostFormState(),
    val messageThreads: List<MessageThread> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val draftMessage: String = "",
    val pendingMessageImageUri: String? = null
) {
    val selectedProduct: Product?
        get() = products.firstOrNull { it.id == selectedProductId }

    val activeConversationProduct: Product?
        get() = products.firstOrNull { it.id == activeConversationProductId }
}

private data class MarketplaceSnapshot(
    val distanceUnit: DistanceUnit,
    val filters: HomeFilters,
    val products: List<Product>,
    val messageThreads: List<MessageThread>,
    val selectedProductId: String?,
    val currentLocation: GeoPoint?
)

private data class ScreenSnapshot(
    val activeTab: LoopTab,
    val searchFocusToken: Int,
    val authForm: AuthFormState,
    val postForm: PostFormState,
    val draftMessage: String,
    val pendingMessageImageUri: String?
)

private data class AuthSnapshot(
    val currentUserProfile: UserProfile?
)

private data class NavigationSnapshot(
    val activeConversationProductId: String?,
    val activeProfileId: String?
)

@HiltViewModel
class LoopViewModel @Inject constructor(
    observeProductsUseCase: ObserveProductsUseCase,
    observeMessageThreadsUseCase: ObserveMessageThreadsUseCase,
    observeDistanceUnitUseCase: ObserveDistanceUnitUseCase,
    observeCurrentUserProfileUseCase: ObserveCurrentUserProfileUseCase,
    private val isAuthConfiguredUseCase: IsAuthConfiguredUseCase,
    private val setDistanceUnitUseCase: SetDistanceUnitUseCase,
    private val createListingUseCase: CreateListingUseCase,
    private val ensureMessageThreadUseCase: EnsureMessageThreadUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    private val requestPhoneOtpUseCase: RequestPhoneOtpUseCase,
    private val verifyPhoneOtpUseCase: VerifyPhoneOtpUseCase,
    private val signOutUseCase: SignOutUseCase
) : ViewModel() {

    private val activeTab = MutableStateFlow(LoopTab.HOME)
    private val searchFocusToken = MutableStateFlow(0)
    private val filters = MutableStateFlow(HomeFilters())
    private val selectedProductId = MutableStateFlow<String?>(null)
    private val activeConversationProductId = MutableStateFlow<String?>(null)
    private val activeProfileId = MutableStateFlow<String?>(null)
    private val authForm = MutableStateFlow(AuthFormState())
    private val postForm = MutableStateFlow(PostFormState())
    private val draftMessage = MutableStateFlow("")
    private val pendingMessageImageUri = MutableStateFlow<String?>(null)
    private val currentLocation = MutableStateFlow<GeoPoint?>(null)
    private val isAuthTestMode = BuildConfig.AUTH_TEST_MODE
    private val isAuthConfigured = isAuthConfiguredUseCase()
    private val selectionSnapshot = combine(selectedProductId, currentLocation) { selectedId, userLocation ->
        selectedId to userLocation
    }

    private val marketplaceSnapshot = combine(
        observeDistanceUnitUseCase(),
        filters,
        observeProductsUseCase(),
        observeMessageThreadsUseCase(),
        selectionSnapshot
    ) { unit, filterState, products, messageThreads, selection ->
        MarketplaceSnapshot(
            distanceUnit = unit,
            filters = filterState,
            products = products,
            messageThreads = messageThreads,
            selectedProductId = selection.first,
            currentLocation = selection.second
        )
    }

    private val screenSnapshot = combine(
        activeTab,
        searchFocusToken,
        authForm,
        postForm,
        draftMessage,
        pendingMessageImageUri
    ) { values ->
        ScreenSnapshot(
            activeTab = values[0] as LoopTab,
            searchFocusToken = values[1] as Int,
            authForm = values[2] as AuthFormState,
            postForm = values[3] as PostFormState,
            draftMessage = values[4] as String,
            pendingMessageImageUri = values[5] as String?
        )
    }

    private val authSnapshot = observeCurrentUserProfileUseCase().mapToAuthSnapshot()

    private val navigationSnapshot = combine(
        activeConversationProductId,
        activeProfileId
    ) { conversationProductId, profileId ->
        NavigationSnapshot(
            activeConversationProductId = conversationProductId,
            activeProfileId = profileId
        )
    }

    val uiState: StateFlow<LoopUiState> = combine(
        marketplaceSnapshot,
        screenSnapshot,
        navigationSnapshot,
        authSnapshot
    ) { marketplace, screen, navigation, auth ->
        val resolvedProducts = marketplace.products.map { product ->
            product.copy(distanceMiles = product.resolvedDistanceMiles(marketplace.currentLocation))
        }
        val resolvedConversationProductId = navigation.activeConversationProductId
            ?: marketplace.selectedProductId
            ?: marketplace.messageThreads.firstOrNull()?.productId
        val activeThread = marketplace.messageThreads.firstOrNull { it.productId == resolvedConversationProductId }
        LoopUiState(
            activeTab = screen.activeTab,
            searchFocusToken = screen.searchFocusToken,
            distanceUnit = marketplace.distanceUnit,
            isUsingLiveLocation = marketplace.currentLocation != null,
            isAuthConfigured = isAuthConfigured,
            currentUserProfile = auth.currentUserProfile,
            homeFilters = marketplace.filters,
            products = resolvedProducts,
            filteredProducts = applyFilters(resolvedProducts, marketplace.filters, marketplace.distanceUnit),
            selectedProductId = marketplace.selectedProductId,
            activeConversationProductId = resolvedConversationProductId,
            activeProfile = resolveActiveProfile(
                products = resolvedProducts,
                currentUserProfile = auth.currentUserProfile,
                activeProfileId = navigation.activeProfileId
            ),
            authForm = screen.authForm,
            postForm = screen.postForm,
            messageThreads = marketplace.messageThreads,
            chatMessages = formatMessages(activeThread),
            draftMessage = screen.draftMessage,
            pendingMessageImageUri = screen.pendingMessageImageUri
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoopUiState())

    fun onTabSelected(tab: LoopTab) {
        activeTab.value = tab
    }

    fun openMessagesInbox() {
        activeConversationProductId.value = uiState.value.activeConversationProduct?.id
        activeTab.value = LoopTab.MESSAGES
    }

    fun openOwnProfile() {
        activeProfileId.value = uiState.value.currentUserProfile?.id
        activeTab.value = LoopTab.PROFILE
    }

    fun openProfileForSeller(sellerId: String) {
        activeProfileId.value = sellerId
        activeTab.value = LoopTab.PROFILE
    }

    fun focusHomeSearch() {
        activeTab.value = LoopTab.HOME
        searchFocusToken.update { it + 1 }
    }

    fun openDetails(productId: String) {
        selectedProductId.value = productId
        activeTab.value = LoopTab.DETAILS
    }

    fun onBackFromDetails() {
        activeTab.value = LoopTab.HOME
    }

    fun onSearchChanged(query: String) {
        filters.update { it.copy(query = query) }
    }

    fun onRadiusSelected(radius: Int) {
        filters.update { it.copy(radius = radius) }
    }

    fun onConditionSelected(condition: String) {
        filters.update { it.copy(condition = condition) }
    }

    fun onPriceRangeChanged(minPrice: String? = null, maxPrice: String? = null) {
        filters.update {
            it.copy(
                minPrice = minPrice ?: it.minPrice,
                maxPrice = maxPrice ?: it.maxPrice
            )
        }
    }

    fun onDeliveryFilterSelected(filter: DeliveryFilter) {
        filters.update { it.copy(delivery = filter) }
    }

    fun showFilters(show: Boolean) {
        filters.update { it.copy(showFilters = show) }
    }

    fun resetFilters() {
        filters.value = HomeFilters(query = filters.value.query)
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        viewModelScope.launch {
            setDistanceUnitUseCase(unit)
        }
    }

    fun updateCurrentLocation(latitude: Double, longitude: Double) {
        currentLocation.value = GeoPoint(latitude = latitude, longitude = longitude)
    }

    fun clearCurrentLocation() {
        currentLocation.value = null
    }

    fun updateAuthPhoneNumber(value: String) {
        authForm.update {
            it.copy(phoneNumber = value, errorMessage = null, infoMessage = null)
        }
    }

    fun updateAuthOtpCode(value: String) {
        authForm.update {
            it.copy(
                otpCode = if (isAuthTestMode) value else value.take(6),
                errorMessage = null,
                infoMessage = null
            )
        }
    }

    fun requestPhoneOtp() {
        val phoneNumber = authForm.value.phoneNumber.trim()
        if (!isAuthConfigured) {
            authForm.update {
                it.copy(errorMessage = "Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties.")
            }
            return
        }
        if (phoneNumber.isBlank()) {
            authForm.update {
                it.copy(errorMessage = "Enter a phone number to continue.")
            }
            return
        }
        if (!isAuthTestMode && !phoneNumber.startsWith("+")) {
            authForm.update {
                it.copy(errorMessage = "Use your phone number in international format, for example +14165550123.")
            }
            return
        }
        viewModelScope.launch {
            authForm.update {
                it.copy(isRequestingOtp = true, errorMessage = null, infoMessage = null)
            }
            runCatching {
                requestPhoneOtpUseCase(phoneNumber)
            }.onSuccess {
                authForm.update {
                    it.copy(
                        isRequestingOtp = false,
                        isAwaitingOtp = true,
                        infoMessage = if (isAuthTestMode) {
                            "Testing mode is on. Enter any OTP to sign in."
                        } else {
                            "Verification code sent. Enter the SMS code to sign in."
                        },
                        errorMessage = null
                    )
                }
            }.onFailure { error ->
                authForm.update {
                    it.copy(
                        isRequestingOtp = false,
                        errorMessage = error.message ?: "Unable to send verification code.",
                        infoMessage = null
                    )
                }
            }
        }
    }

    fun verifyPhoneOtp() {
        val phoneNumber = authForm.value.phoneNumber.trim()
        val otpCode = authForm.value.otpCode.trim()
        val isInvalidInput = if (isAuthTestMode) {
            phoneNumber.isBlank() || otpCode.isBlank()
        } else {
            phoneNumber.isBlank() || otpCode.length < 6
        }
        if (isInvalidInput) {
            authForm.update {
                it.copy(
                    errorMessage = if (isAuthTestMode) {
                        "Enter any phone number and any OTP to continue in testing mode."
                    } else {
                        "Enter the same phone number and the 6-digit OTP code."
                    }
                )
            }
            return
        }
        viewModelScope.launch {
            authForm.update {
                it.copy(isVerifyingOtp = true, errorMessage = null, infoMessage = null)
            }
            runCatching {
                verifyPhoneOtpUseCase(phoneNumber, otpCode)
            }.onSuccess {
                activeProfileId.value = null
                activeTab.value = LoopTab.PROFILE
                authForm.update {
                    it.copy(
                        otpCode = "",
                        isVerifyingOtp = false,
                        isAwaitingOtp = false,
                        infoMessage = if (isAuthTestMode) {
                            "Signed in with testing mode."
                        } else {
                            "Phone verified successfully."
                        },
                        errorMessage = null
                    )
                }
            }.onFailure { error ->
                authForm.update {
                    it.copy(
                        isVerifyingOtp = false,
                        errorMessage = error.message ?: "Unable to verify OTP.",
                        infoMessage = null
                    )
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching { signOutUseCase() }
            activeProfileId.value = null
            authForm.value = AuthFormState(infoMessage = "Signed out.")
            activeTab.value = LoopTab.PROFILE
        }
    }

    fun updatePostTitle(value: String) {
        postForm.update { it.copy(title = value, error = null, successMessage = null) }
    }

    fun updatePostDescription(value: String) {
        postForm.update { it.copy(description = value.take(5000), error = null, successMessage = null) }
    }

    fun updatePostPrice(value: String) {
        postForm.update { it.copy(price = value, error = null, successMessage = null) }
    }

    fun updatePostCurrency(currency: Currency) {
        postForm.update { it.copy(currency = currency) }
    }

    fun updatePostCondition(condition: Condition) {
        postForm.update { it.copy(condition = condition) }
    }

    fun togglePickup() {
        postForm.update { it.copy(pickup = !it.pickup, error = null) }
    }

    fun toggleDoorstepFree() {
        postForm.update { current ->
            val newValue = !current.doorstepFree
            current.copy(
                doorstepFree = newValue,
                doorstepWithFee = if (newValue) false else current.doorstepWithFee,
                feeAmount = if (newValue) "" else current.feeAmount,
                error = null
            )
        }
    }

    fun toggleDoorstepWithFee() {
        postForm.update { current ->
            val newValue = !current.doorstepWithFee
            current.copy(
                doorstepWithFee = newValue,
                doorstepFree = if (newValue) false else current.doorstepFree,
                feeAmount = if (newValue) current.feeAmount else "",
                error = null
            )
        }
    }

    fun updateFeeAmount(value: String) {
        postForm.update { it.copy(feeAmount = value, error = null) }
    }

    fun addPostPhoto(uri: String) {
        postForm.update { current ->
            if (current.photos.size >= 5) {
                current.copy(error = "You can upload up to 5 photos.")
            } else {
                current.copy(
                    photos = current.photos + uri,
                    error = null,
                    successMessage = null
                )
            }
        }
    }

    fun removePhoto(index: Int) {
        postForm.update { current ->
            current.copy(
                photos = current.photos.filterIndexed { idx, _ -> idx != index },
                error = null,
                successMessage = null
            )
        }
    }

    fun submitPost() {
        if (uiState.value.currentUserProfile == null) {
            postForm.update {
                it.copy(error = "Sign in with your phone number in Profile before posting.")
            }
            activeTab.value = LoopTab.POST
            return
        }
        viewModelScope.launch {
            val form = postForm.value
            val listingLocation = currentLocation.value
            val draft = ListingDraft(
                title = form.title,
                description = form.description,
                price = form.price.toDoubleOrNull() ?: 0.0,
                currency = form.currency,
                condition = form.condition,
                imageUrls = form.photos,
                deliveryOptions = DeliveryOptions(
                    pickup = form.pickup,
                    doorstepFree = form.doorstepFree,
                    doorstepFeeAmount = if (form.doorstepWithFee) form.feeAmount.toIntOrNull() else null
                ),
                location = listingLocation,
                distanceMiles = if (listingLocation != null) 0.0 else DEFAULT_POST_DISTANCE_MILES
            )
            createListingUseCase(draft)
                .onSuccess { product ->
                    postForm.value = PostFormState(successMessage = "${product.title} posted successfully.")
                    selectedProductId.value = product.id
                    activeTab.value = LoopTab.DETAILS
                }
                .onFailure { error ->
                    postForm.update { it.copy(error = error.message ?: "Unable to create listing.") }
                }
        }
    }

    fun updateDraftMessage(value: String) {
        draftMessage.value = value
    }

    fun attachMessageImage(uri: String) {
        if (uiState.value.activeConversationProduct == null) return
        pendingMessageImageUri.value = uri
    }

    fun clearPendingMessageImage() {
        pendingMessageImageUri.value = null
    }

    fun sendMessage() {
        val productId = uiState.value.activeConversationProduct?.id ?: return
        val trimmed = draftMessage.value.trim()
        val imageUri = pendingMessageImageUri.value
        if (trimmed.isEmpty() && imageUri.isNullOrBlank()) return
        viewModelScope.launch {
            ensureMessageThreadUseCase(productId)
            sendMessageUseCase(productId = productId, text = trimmed, imageUri = imageUri)
            draftMessage.value = ""
            pendingMessageImageUri.value = null
        }
    }

    fun selectConversation(productId: String) {
        activeConversationProductId.value = productId
        activeTab.value = LoopTab.MESSAGES
        viewModelScope.launch {
            ensureMessageThreadUseCase(productId)
        }
    }

    fun openMessagesForSelectedProduct() {
        selectedProductId.value?.let(::selectConversation)
    }

    private fun resolveActiveProfile(
        products: List<Product>,
        currentUserProfile: UserProfile?,
        activeProfileId: String?
    ): UserProfile? {
        return when {
            activeProfileId == null -> currentUserProfile
            currentUserProfile?.id == activeProfileId -> currentUserProfile
            else -> products.firstOrNull { it.seller.id == activeProfileId }?.seller ?: currentUserProfile
        }
    }

    private fun kotlinx.coroutines.flow.Flow<UserProfile?>.mapToAuthSnapshot() =
        map { AuthSnapshot(currentUserProfile = it) }

    private fun formatMessages(thread: MessageThread?): List<ChatMessage> {
        return thread?.messages?.map { message ->
            ChatMessage(
                id = message.id,
                text = message.text,
                imageUri = message.imageUri,
                timestamp = formatMessageTimestamp(message.timestampEpochMillis),
                isSentByMe = message.isSentByMe
            )
        } ?: emptyList()
    }

    private fun formatMessageTimestamp(timestampEpochMillis: Long): String {
        return MESSAGE_TIME_FORMATTER.format(
            Instant.ofEpochMilli(timestampEpochMillis).atZone(ZoneId.systemDefault())
        )
    }

    private fun applyFilters(
        products: List<Product>,
        filters: HomeFilters,
        unit: DistanceUnit
    ): List<Product> {
        val radiusInMiles = unit.displayRadiusToMiles(filters.radius)
        return products.filter { product ->
            val query = filters.query.trim().lowercase()
            val matchesQuery = query.isBlank() ||
                product.title.lowercase().contains(query) ||
                product.description.lowercase().contains(query)
            val matchesDistance = product.distanceMiles <= radiusInMiles
            val matchesCondition = filters.condition == "All" || product.condition.label == filters.condition
            val minPrice = filters.minPrice.toDoubleOrNull()
            val maxPrice = filters.maxPrice.toDoubleOrNull()
            val matchesPrice = (minPrice == null || product.price >= minPrice) &&
                (maxPrice == null || product.price <= maxPrice)
            val matchesDelivery = product.deliveryOptions.matches(filters.delivery)
            matchesQuery && matchesDistance && matchesCondition && matchesPrice && matchesDelivery
        }
    }

    companion object {
        private const val DEFAULT_POST_DISTANCE_MILES = 4.0
        private val MESSAGE_TIME_FORMATTER = DateTimeFormatter.ofPattern("MMM d, h:mm a")
    }
}