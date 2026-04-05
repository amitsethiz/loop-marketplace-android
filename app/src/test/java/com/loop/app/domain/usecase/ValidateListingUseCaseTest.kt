package com.loop.app.domain.usecase

import com.loop.app.domain.model.Condition
import com.loop.app.domain.model.Currency
import com.loop.app.domain.model.DeliveryOptions
import com.loop.app.domain.model.ListingDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidateListingUseCaseTest {

    private val useCase = ValidateListingUseCase()

    @Test
    fun `returns error when no photo is provided`() {
        val result = useCase(baseDraft(imageUrls = emptyList()))

        assertEquals("Add at least one photo.", result)
    }

    @Test
    fun `returns error when description is too long`() {
        val result = useCase(baseDraft(description = "a".repeat(5001)))

        assertEquals("Description must be 5000 characters or less.", result)
    }

    @Test
    fun `returns error when no delivery option is selected`() {
        val result = useCase(
            baseDraft(deliveryOptions = DeliveryOptions(pickup = false, doorstepFree = false, doorstepFeeAmount = null))
        )

        assertEquals("Select at least one delivery option.", result)
    }

    @Test
    fun `returns null for a valid listing`() {
        val result = useCase(baseDraft())

        assertNull(result)
    }

    private fun baseDraft(
        imageUrls: List<String> = listOf("https://example.com/photo.jpg"),
        description: String = "Solid wood desk in good condition.",
        deliveryOptions: DeliveryOptions = DeliveryOptions(pickup = true)
    ) = ListingDraft(
        title = "Standing desk",
        description = description,
        price = 120.0,
        currency = Currency.CAD,
        condition = Condition.USED,
        imageUrls = imageUrls,
        deliveryOptions = deliveryOptions
    )
}