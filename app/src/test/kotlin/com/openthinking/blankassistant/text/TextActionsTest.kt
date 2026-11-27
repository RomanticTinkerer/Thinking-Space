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

    @Test fun businessCardGivesContactAndWhatsApp() {
        val card = """
            Rahul Mehta
            Senior Manager
            Acme Technologies Pvt Ltd
            +91 98765 43210
            rahul@acme.in
        """.trimIndent()
        val actions = TextActions.parse(card)
        val contact = actions.first()
        assertEquals(Kind.CONTACT, contact.kind)
        assertEquals("Rahul Mehta", contact.value)
        assertEquals("Rahul Mehta", contact.extras["name"])
        assertEquals("+91 98765 43210", contact.extras["phone"])
        assertEquals("rahul@acme.in", contact.extras["email"])
        assertEquals("Acme Technologies Pvt Ltd", contact.extras["company"])
        assertEquals("Save Rahul Mehta", contact.label)

        val wa = actions.first { it.kind == Kind.WHATSAPP }
        assertEquals("wa.me/919876543210", wa.value)
        assertEquals("WhatsApp", wa.label)
    }

    @Test fun ordinaryPhoneGivesNoContactAndNoWhatsApp() {
        val actions = TextActions.parse("Call +91 98765 43210")
        assertTrue(actions.none { it.kind == Kind.CONTACT })
        assertTrue(actions.none { it.kind == Kind.WHATSAPP })
        assertEquals(listOf(Kind.PHONE to "+91 98765 43210"), kinds("Call +91 98765 43210"))
    }

    @Test fun mentionsWhatsAppGivesWhatsAppChip() {
        val actions = TextActions.parse("WhatsApp me at 9876543210")
        val wa = actions.firstOrNull { it.kind == Kind.WHATSAPP }
        assertEquals("wa.me/919876543210", wa?.value)
        assertTrue(actions.none { it.kind == Kind.CONTACT })
    }

    @Test fun waMeLinkKeepsLinkWithoutDuplicateWhatsApp() {
        val actions = TextActions.parse("Visit wa.me/919876543210 or call +91 98765 43210")
        assertEquals(1, actions.count { it.kind == Kind.WHATSAPP })
        assertTrue(actions.any { it.kind == Kind.LINK })
    }

    @Test fun actionEqualityAndDistinct() {
        val a1 = TextAction(Kind.CONTACT, "Rahul Mehta", mapOf("name" to "Rahul Mehta"))
        val a2 = TextAction(Kind.CONTACT, "Rahul Mehta", mapOf("name" to "Rahul Mehta"))
        assertEquals(a1, a2)
        assertEquals(1, listOf(a1, a2).distinct().size)
    }
}
