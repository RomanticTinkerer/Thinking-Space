package com.openthinking.blankassistant.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test fun payRequestVariants() {
        assertEquals(listOf(Money.Item("Pay Sam ₹500", Money.Kind.PAY)), Money.find("Sam requested ₹500"))
        assertEquals(listOf(Money.Item("Pay Sam ₹500", Money.Kind.PAY)), Money.find("Sam requested ₹500 from you"))
        assertEquals(listOf(Money.Item("Pay Sam $20", Money.Kind.PAY)), Money.find("Sam has requested $20"))
        assertEquals(listOf(Money.Item("Pay Sam ₹500", Money.Kind.PAY)), Money.find("Pay Sam ₹500"))
        assertEquals(listOf(Money.Item("Pay Sam $12.50", Money.Kind.PAY)), Money.find("You owe Sam $12.50"))
    }

    @Test fun waitingRequestVariants() {
        assertEquals(
            listOf(Money.Item("Sam to pay $20", Money.Kind.WAITING, label = "Sam")),
            Money.find("You requested $20 from Sam"),
        )
        assertEquals(
            listOf(Money.Item("Sam to pay $20", Money.Kind.WAITING, label = "Sam")),
            Money.find("Sam owes you $20"),
        )
        assertEquals(
            listOf(Money.Item("Sam to pay ₹300", Money.Kind.WAITING, label = "Sam")),
            Money.find("Requested ₹300 from Sam"),
        )
    }

    @Test fun gpayPhonePePaytmVenmoWording() {
        val text = """
            GPay: Sam has requested ₹500 on PhonePe
            Pay ₹1,200 to Asha Devi
            Payment request of ₹500 from Rohan Sharma
            Sam charged you $20 for dinner
            You charged Priya $15 for coffee
        """.trimIndent()
        assertEquals(
            listOf(
                Money.Item("Pay Sam ₹500", Money.Kind.PAY),
                Money.Item("Pay Asha Devi ₹1,200", Money.Kind.PAY),
                Money.Item("Pay Rohan Sharma ₹500", Money.Kind.PAY),
                Money.Item("Pay Sam $20", Money.Kind.PAY),
                Money.Item("Priya to pay $15", Money.Kind.WAITING, label = "Priya"),
            ),
            Money.find(text),
        )
    }

    @Test fun rsAndInrAndOtherCurrenciesWithCommasAndDecimals() {
        val text = """
            Sam requested Rs 500
            Sam requested Rs. 1,500.50
            Pay Sam INR 1,00,000
            You owe Sam USD 42.75
            Sam requested €19.99
            Sam requested £30
        """.trimIndent()
        assertEquals(
            listOf(
                Money.Item("Pay Sam Rs 500", Money.Kind.PAY),
                Money.Item("Pay Sam Rs. 1,500.50", Money.Kind.PAY),
                Money.Item("Pay Sam INR 1,00,000", Money.Kind.PAY),
                Money.Item("Pay Sam USD 42.75", Money.Kind.PAY),
                Money.Item("Pay Sam €19.99", Money.Kind.PAY),
                Money.Item("Pay Sam £30", Money.Kind.PAY),
            ),
            Money.find(text),
        )
    }

    @Test fun multiWordNamesUpToThreeWords() {
        assertEquals(
            listOf(Money.Item("Pay Sam K Patel ₹750", Money.Kind.PAY)),
            Money.find("Sam K Patel requested ₹750"),
        )
    }

    @Test fun plainPricesAndCompletedPaymentsDoNotMatch() {
        val text = """
            Total ₹500
            ₹500 off
            Price: $20
            Balance INR 1,500
            You paid Sam ₹500
            Sam paid you $20
            Received ₹300 from Sam
            Sam requested ₹500 from Alex
        """.trimIndent()
        assertTrue(Money.find(text).isEmpty())
    }

    @Test fun questionsIgnoredAndDuplicatesCollapsed() {
        val text = """
            Did Sam request ₹500?
            Sam requested ₹500
            Sam has requested ₹500 from you
        """.trimIndent()
        assertEquals(listOf(Money.Item("Pay Sam ₹500", Money.Kind.PAY)), Money.find(text))
    }

    @Test fun bulletsAndTrailingPunctuation() {
        val text = """
            - Pay Sam ₹500.
            1. You owe Asha $12.50!
        """.trimIndent()
        assertEquals(
            listOf(
                Money.Item("Pay Sam ₹500", Money.Kind.PAY),
                Money.Item("Pay Asha $12.50", Money.Kind.PAY),
            ),
            Money.find(text),
        )
    }
}
