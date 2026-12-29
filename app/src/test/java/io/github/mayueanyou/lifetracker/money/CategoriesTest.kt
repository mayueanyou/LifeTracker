package io.github.mayueanyou.lifetracker.money

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoriesTest {
    private fun of(name: String?, onTrip: Boolean = false, tag: String? = null, place: String? = null,
                   chosen: Map<String, Category> = emptyMap(), exact: Boolean = true) =
        Categories.of(chosen, Categories.key(name), name, onTrip, tag, place, exact)

    @Test fun shopsByName() {
        assertEquals(Category.FOOD, of("Starbucks"))
        assertEquals(Category.FOOD, of("Trader Joes"))
        assertEquals(Category.FOOD, of("Uber Eats"))
        assertEquals(Category.TRANSPORT, of("Shell Oil"))
        assertEquals(Category.TRANSPORT, of("Uber Trip"))
        assertEquals(Category.TRANSPORT, of("PayByPhone Parking"))
        assertEquals(Category.BILLS, of("Netflix.com"))
        assertEquals(Category.BILLS, of("Amazon Prime"))
        assertEquals(Category.SHOPPING, of("Amazon Mktpl"))
        assertEquals(Category.SHOPPING, of("Target"))
        assertEquals(Category.FOOD, of("lunch with Sam"))
        assertEquals(Category.FOOD, of("Blue Door Coffee"))
        assertEquals(Category.FOOD, of("Fresh Markets"))
    }

    @Test fun placesWhenTheNameSaysNothing() {
        // "SQ *BK 4417" names no kind of shop; the café you were in does.
        assertEquals(Category.FOOD, of("Sq Bk", tag = "amenity=cafe"))
        assertEquals(Category.FOOD, of(null, tag = "shop=supermarket"))
        assertEquals(Category.TRANSPORT, of(null, tag = "amenity=fuel"))
        assertEquals(Category.SHOPPING, of(null, tag = "shop=clothes"))
        assertEquals(Category.FOOD, of(null, place = "Pike Street Coffee"))
        assertEquals(Category.OTHER, of(null, tag = "building=university", place = "Science and Technology"))
    }

    @Test fun aTripAndYourChoiceWin() {
        assertEquals(Category.TRANSPORT, of("Some Shop", onTrip = true))
        // Your word beats every guess, the trip included.
        assertEquals(Category.SHOPPING, of("Shell Oil", onTrip = true, chosen = mapOf("shell oil" to Category.SHOPPING)))
        assertEquals(Category.OTHER, of("Unknown Merchant 42"))
    }

    @Test fun aShopNearbyDoesNotMakeItShopping() {
        // Home named after the nearest shop on the map: that shop is not where you paid.
        assertEquals(Category.OTHER, of(null, tag = "shop=mobile_phone", place = "Phone Repair Hub", exact = false))
        assertEquals(Category.SHOPPING, of(null, tag = "shop=mobile_phone", place = "Phone Repair Hub", exact = true))
        // A café or a fuel station says it plainly, inside or beside.
        assertEquals(Category.FOOD, of(null, tag = "amenity=cafe", exact = false))
        assertEquals("from the place: Café Vita",
            Categories.filed(emptyMap(), null, null, false, "amenity=cafe", "Café Vita").why)
    }

    @Test fun aTextWithNoShopIsKeptByItself() {
        val p = io.github.mayueanyou.lifetracker.data.PaymentRow(id = 7, time = 0, pkg = "com.google.android.apps.messaging",
            app = "Messages", title = "Bank", text = "Bank: A charge of \$5.00 was made.", amount = 5.0, currency = "USD", merchant = null)
        assertEquals("pay:7", Categories.keyFor(p))
    }

    @Test fun aChoiceSavedBeforeTheRenameStillReads() {
        assertEquals(Category.TRANSPORT, Category.named("GETTING_AROUND"))
        assertEquals(Category.BILLS, Category.named("BILLS"))
        assertEquals(null, Category.named("NOT_A_CATEGORY"))
    }
}
