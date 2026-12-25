package io.github.mayueanyou.lifetracker.money

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoriesTest {
    private fun of(name: String?, onTrip: Boolean = false, tag: String? = null, place: String? = null,
                   chosen: Map<String, Category> = emptyMap()) =
        Categories.of(chosen, Categories.key(name), name, onTrip, tag, place)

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

    @Test fun aChoiceSavedBeforeTheRenameStillReads() {
        assertEquals(Category.TRANSPORT, Category.named("GETTING_AROUND"))
        assertEquals(Category.BILLS, Category.named("BILLS"))
        assertEquals(null, Category.named("NOT_A_CATEGORY"))
    }
}
