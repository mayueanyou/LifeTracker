package io.github.mayueanyou.lifetracker.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Wordings no rule was written for -- made-up, in the forms banks use -- read
 * by how a shop is set out, or learned from the sender's other messages.
 */
class NewWordingTest {
    @Test fun aShopInCapitalsBetweenSeparators() {
        assertEquals("Corner Bakery Cafe",
            Reading.merchant("Messages", "77777", "Alert: \$42.10 - CORNER BAKERY CAFE - 01/05 9:41AM. Reply STOP to opt out", useTitle = false))
        assertEquals("Harbor Fresh Market",
            Reading.merchant("Messages", "77777", "Card *1234 used, \$8.75, HARBOR FRESH MARKET #88, 01/06. Msg&data rates may apply", useTitle = false))
    }

    @Test fun aBanksOwnCapitalsAreNotAShop() {
        assertNull(Reading.capsSegment("PURCHASE ALERT: \$5.00 on card 1234"))
        assertNull(Reading.capsSegment("Your card was charged \$5.00. Reply HELP for help"))
    }

    @Test fun aShopLearnedFromTheSendersOtherMessages() {
        val one = "TD: Purchase approved. Amount: 18.50 USD. Merchant: Green Leaf Grocery. Card *1234."
        val two = "TD: Purchase approved. Amount: 7.25 USD. Merchant: City Hardware. Card *1234."
        val three = "TD: Purchase approved. Amount: 3.10 USD. Merchant: Green Leaf Grocery. Card *1234."
        assertEquals("Green Leaf Grocery", Reading.merchantByTemplate(one, listOf(three, two)))
        assertEquals("City Hardware", Reading.merchantByTemplate(two, listOf(one)))
        // The same shop twice tells nothing; a lone message has nothing to compare with.
        assertNull(Reading.merchantByTemplate(one, listOf(three)))
        assertNull(Reading.merchantByTemplate(one, emptyList()))
    }

    @Test fun aLearnedShopIsFiledByItsName() {
        assertEquals(Category.FOOD, Categories.byName("Green Leaf Grocery"))
        assertEquals(Category.FOOD, Categories.byName("Corner Bakery Cafe"))
        assertEquals(Category.SHOPPING, Categories.byName("City Hardware"))
    }
}

/** Every purchase read into the same fields, whatever its wording -- all made-up. */
class TransactionFieldsTest {
    private fun read(text: String, app: String = "Messages", appIsBank: Boolean = false) =
        Reading.transaction(app, "55555", text, Reading.merchant(app, "55555", text, useTitle = false), appIsBank = appIsBank)

    @Test fun aBofaStyleText() {
        val t = read("BofA: Credit card charge \$12.40, credit card -1234, BLUE DOOR COFFEE, 01/02/27. STOP to end account texts")
        assertEquals(12.40, t.amount!!.value, 0.001)
        assertEquals("Blue Door Coffee", t.merchant)
        assertEquals("1234", t.card)
        assertEquals("BofA", t.bank)
        assertEquals(null, t.location)
        assertEquals(false, t.online)
    }

    @Test fun aCityAndStateAreSplitFromTheShop() {
        val t = read("Chase: A \$6.10 transaction with STARBUCKS SEATTLE WA on 01/05 with card ending in 4321")
        assertEquals("Starbucks", t.merchant)
        assertEquals("Seattle, WA", t.location)
        assertEquals("4321", t.card)
        val two = read("Card *9876 used, \$20.00, SHELL OIL SAN JOSE CA, 01/06")
        assertEquals("Shell Oil", two.merchant)
        assertEquals("San Jose, CA", two.location)
    }

    @Test fun onlineAndABanksOwnApp() {
        val t = read("You spent \$15.99 at NETFLIX.COM", app = "Capital One", appIsBank = true)
        assertEquals(true, t.online)
        assertEquals("Capital One", t.bank)
        // "Alert:" is not a bank's name.
        assertEquals(null, read("Alert: \$42.10 - CORNER BAKERY CAFE - 01/05").bank)
    }
}
