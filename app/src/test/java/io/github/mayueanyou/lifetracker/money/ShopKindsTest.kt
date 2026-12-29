package io.github.mayueanyou.lifetracker.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Filing shops nothing obvious names: more words, your own choices, and OpenStreetMap. All made-up. */
class ShopKindsTest {
    @Test fun whatIsServedSaysFood() {
        listOf("Davis Hot Chicken", "Rosa's Taqueria", "Golden Dumpling House", "Maple Creamery", "Old Mill Brewing Co",
            "Smokey Joe's BBQ", "Hattie's Wings").forEach { assertEquals(it, Category.FOOD, Categories.byName(it)) }
    }

    @Test fun learnedFromYourChoices() {
        val chosen = mapOf("blue heron outfitters" to Category.SHOPPING, "lakeside tutoring" to Category.OTHER)
        assertEquals(Category.SHOPPING to "outfitters", Categories.byWords(chosen, "Ridge Outfitters"))
        assertNull(Categories.byWords(chosen, "Ridge Bakery Supply"))
        // Words you filed two ways decide nothing.
        assertNull(Categories.byWords(mapOf("north star cafe" to Category.FOOD, "north star salon" to Category.OTHER), "Star Nails"))
    }

    private val results = """{"features":[
        {"geometry":{"coordinates":[-122.33,47.61]},"properties":{"name":"Corner Office Tower","osm_key":"building","osm_value":"office"}},
        {"geometry":{"coordinates":[-76.14,43.04]},"properties":{"name":"Quill & Ladle","osm_key":"amenity","osm_value":"restaurant"}},
        {"geometry":{"coordinates":[-122.34,47.62]},"properties":{"name":"Quill & Ladle","osm_key":"amenity","osm_value":"restaurant"}}]}"""

    @Test fun theShopItselfOnTheMap() {
        // The near one, by name; one 3,000 km away is someone else's.
        assertEquals("amenity=restaurant", ShopKinds.pick(results, "QUILL & LADLE", 47.61 to -122.33))
        assertNull(ShopKinds.pick(results.replace("-122.34,47.62", "-80.0,25.0"), "Quill & Ladle", 47.61 to -122.33))
        assertNull(ShopKinds.pick(results, "Ladle Supply Depot", 47.61 to -122.33))
        assertEquals(Category.FOOD,
            Categories.filed(emptyMap(), "quill & ladle", "Quill & Ladle", false, null, null, shopTag = "amenity=restaurant").category)
        assertEquals("from OpenStreetMap: restaurant",
            Categories.filed(emptyMap(), "quill & ladle", "Quill & Ladle", false, null, null, shopTag = "amenity=restaurant").why)
    }
}
