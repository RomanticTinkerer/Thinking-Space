package com.openthinking.blankassistant.text

import com.openthinking.blankassistant.text.TextAction.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextActionsTest {
    private fun kinds(text: String) = TextActions.parse(text).map { it.kind to it.value }

    @Test fun linksAndEmailsDoNotOverlap() {
        assertEquals(
            listOf(Kind.EMAIL to "help@shop.in", Kind.LINK to "https://shop.in/orders/42", Kind.LINK to "example.com"),
            kinds("Mail help@shop.in or see https://shop.in/orders/42. Also example.com"),
        )
    }

    @Test fun upiIsNotAnEmailOrAPhone() {
        assertEquals(listOf(Kind.UPI to "9876543210@ybl"), kinds("Pay to 9876543210@ybl"))
    }

    @Test fun indianAndInternationalPhones() {
        assertEquals(
            listOf(Kind.PHONE to "+91 98765 43210", Kind.PHONE to "+1 415 555 0132"),
            kinds("Call +91 98765 43210 or +1 415 555 0132"),
        )
    }

    @Test fun oneTimeCodeIsNotAPhone() {
        assertEquals(listOf(Kind.CODE to "482913"), kinds("Your OTP is 482913. Do not share it."))
        assertEquals(listOf(Kind.CODE to "5521"), kinds("5521 is your verification code"))
    }

    @Test fun trackingNeedsDigits() {
        assertEquals(listOf(Kind.TRACKING to "AWB12345678"), kinds("Tracking ID: AWB12345678"))
        assertTrue(kinds("Shipment delivered yesterday").isEmpty())
    }

    @Test fun timesDatesAndPricesAreLeftAlone() {
        assertTrue(kinds("Meet at 7:30 PM on 14/11/2026, tickets ₹450").isEmpty())
    }
}
