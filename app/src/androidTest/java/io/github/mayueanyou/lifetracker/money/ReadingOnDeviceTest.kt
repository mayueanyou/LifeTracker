package io.github.mayueanyou.lifetracker.money

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The reader on Android's own regex engine (ICU), which refuses some things
 * desktop Java accepts -- real bank texts, read the way the phone reads them.
 */
@RunWith(AndroidJUnit4::class)
class ReadingOnDeviceTest {
    @Test fun bofaTexts() {
        val coffee = "BofA: Credit card charge \$12.40, credit card -1234, BLUE DOOR COFFEE, 01/02/27. STOP to end account texts"
        val market = "BofA: Credit card charge \$31.15, credit card -1234, FRESH MARKETS #101, 01/03/27. STOP to end account texts"
        assertEquals(12.40, Reading.purchase("55555", coffee)!!.value, 0.001)
        assertEquals("Blue Door Coffee", Reading.merchant("Messages", "55555", coffee, useTitle = false))
        assertEquals("Fresh Markets", Reading.merchant("Messages", "55555", market, useTitle = false))
        assertEquals(Category.FOOD, Categories.byName("Blue Door Coffee"))
        assertEquals(Category.FOOD, Categories.byName("Fresh Markets"))
        // Wordings no rule was written for: by their capitals, and by a sender's template.
        assertEquals("Corner Bakery Cafe", Reading.capsSegment("Alert: \$42.10 - CORNER BAKERY CAFE - 01/05 9:41AM. Reply STOP to opt out"))
        assertEquals("City Hardware", Reading.merchantByTemplate(
            "TD: Purchase approved. Amount: 7.25 USD. Merchant: City Hardware. Card *1234.",
            listOf("TD: Purchase approved. Amount: 18.50 USD. Merchant: Green Leaf Grocery. Card *1234.")))
        // Every field, on the phone's own regex engine.
        val chase = "Chase: A \$6.10 transaction with STARBUCKS SEATTLE WA on 01/05 with card ending in 4321"
        val t = Reading.transaction("Messages", "55555", chase, Reading.merchant("Messages", "55555", chase, useTitle = false))
        assertEquals("Starbucks", t.merchant)
        assertEquals("Seattle, WA", t.location)
        assertEquals("4321", t.card)
        assertEquals("Chase", t.bank)
        // The notification form BofA's app sends still reads.
        assertEquals("KFC", Reading.merchant("BofA", "Credit card charge", "\$16.19 Credit card 1234 KFC G135340"))
    }
}
