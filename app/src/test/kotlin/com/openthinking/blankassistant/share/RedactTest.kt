package com.openthinking.blankassistant.share

import org.junit.Assert.assertEquals
import org.junit.Test

class RedactTest {
    private val boxA = Redact.Box(10, 20, 200, 50)
    private val boxB = Redact.Box(10, 60, 200, 90)

    @Test fun picksOtpLine() {
        assertEquals(listOf(boxA), Redact.pick(listOf("OTP: 482913" to boxA)))
        assertEquals(listOf(boxA), Redact.pick(listOf("482913" to boxA)))
    }

    @Test fun picksVerificationCodeSentence() {
        assertEquals(listOf(boxA), Redact.pick(listOf("Your code is 482913" to boxA)))
    }

    @Test fun picksPhoneNumber() {
        assertEquals(listOf(boxA), Redact.pick(listOf("Call +91 98765 43210 for delivery" to boxA)))
    }

    @Test fun picksEmailAddress() {
        assertEquals(listOf(boxA), Redact.pick(listOf("Mail help@shop.in for support" to boxA)))
    }

    @Test fun picksUpiId() {
        assertEquals(listOf(boxA), Redact.pick(listOf("Pay to 9876543210@ybl" to boxA)))
        assertEquals(listOf(boxA), Redact.pick(listOf("UPI: alice@okicici" to boxA)))
    }

    @Test fun picksLuhnValidCardAndIgnoresInvalidCard() {
        assertEquals(
            listOf(boxA),
            Redact.pick(
                listOf(
                    "Card 4532 0151 1283 0366" to boxA,
                    "Ref 4532 0151 1283 0367" to boxB,
                ),
            ),
        )
    }

    @Test fun ignoresDateAndTime() {
        assertEquals(
            emptyList<Redact.Box>(),
            Redact.pick(
                listOf(
                    "12/05/2026" to boxA,
                    "10:30" to boxB,
                ),
            ),
        )
    }

    @Test fun ignoresAmount() {
        assertEquals(emptyList<Redact.Box>(), Redact.pick(listOf("₹1,250" to boxA)))
    }

    @Test fun picksIfscAndAadhaar() {
        assertEquals(
            listOf(boxA, boxB),
            Redact.pick(
                listOf(
                    "IFSC: SBIN0001234" to boxA,
                    "Aadhaar 1234 5678 9012" to boxB,
                ),
            ),
        )
    }
}
