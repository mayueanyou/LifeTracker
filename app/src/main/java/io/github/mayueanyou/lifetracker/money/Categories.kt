package io.github.mayueanyou.lifetracker.money

import android.content.Context
import org.json.JSONObject
import java.util.Locale

/**
 * Five kinds of spending, coarse enough to tell apart at a glance. Colours
 * from the validated categorical palette, in ring order as the pie draws
 * them -- each touches only neighbours it was checked against, in light and
 * dark; Other is a neutral grey. Every slice also carries its name.
 */
enum class Category(val label: String, val icon: String, val light: Long, val dark: Long) {
    FOOD("Food", "🍽", 0xFFEB6834, 0xFFD95926),
    TRANSPORT("Transport", "🚗", 0xFF2A78D6, 0xFF3987E5),
    SHOPPING("Shopping", "🛍", 0xFF1BAF7A, 0xFF199E70),
    BILLS("Bills", "🧾", 0xFF4A3AA7, 0xFF9085E9),
    OTHER("Other", "•", 0xFF8B8F97, 0xFF6B7079);

    companion object {
        /** A stored name, including one from before a rename ("Getting around" is Transport now). */
        fun named(name: String?): Category? = when (name) {
            "GETTING_AROUND" -> TRANSPORT
            null -> null
            else -> entries.firstOrNull { it.name == name }
        }
    }
}

/**
 * What a purchase was for, worked out in this order:
 *
 * 1. your own choice for that shop -- one tap, and it sticks;
 * 2. Transport, when it was paid on a drive or a walk between places;
 * 3. the shop's name: a list of common ones -- Starbucks, Shell, Netflix;
 * 4. the place you were at: what OpenStreetMap says it is (a café, a fuel
 *    station), or failing that what its name says ("… Coffee", "… Market");
 * 5. otherwise Other, until you say.
 */
object Categories {
    private const val PREFS = "categories"
    private const val KEY = "chosen"

    // Order matters: "Uber Eats" is food before "Uber" is a ride; "Amazon Prime" a bill before "Amazon" shopping.
    private val BY_NAME: List<Pair<Regex, Category>> = listOf(
        Category.FOOD to "uber ?eats|doordash|grubhub|postmates|deliveroo|just ?eat|instacart|seamless|caviar",
        Category.BILLS to "netflix|spotify|hulu|disney ?(\\+|plus)|hbo|max\\.com|paramount|peacock|youtube premium|" +
            "amazon prime|prime video|audible|apple\\.com/bill|icloud|google (one|storage)|patreon|adobe|microsoft|" +
            "dropbox|openai|chatgpt|anthropic|verizon|at&t|att\\b|t-?mobile|mint mobile|comcast|xfinity|spectrum|" +
            "cox comm|internet|electric|energy|utilit|water dept|pg&e|con ?ed|duke energy|national grid|insurance|" +
            "geico|state farm|progressive|allstate|rent\\b|mortgage|planet fitness|gym|membership|subscription",
        Category.TRANSPORT to "shell|chevron|exxon|mobil|\\bbp\\b|arco|texaco|sunoco|citgo|valero|marathon|" +
            "speedway|circle k|76\\b|gas|fuel|petrol|parking|paybyphone|parkmobile|spothero|park ?whiz|garage|toll|" +
            "e-?z ?pass|fastrak|sunpass|\\buber\\b|lyft|taxi|\\bcab\\b|metro|transit|\\bmta\\b|bart|clipper|orca|" +
            "amtrak|greyhound|car ?wash|jiffy lube|autozone|supercharger|chargepoint|evgo",
        Category.FOOD to "starbucks|dunkin|peet'?s|blue bottle|tim hortons|coffee|caf[eé]|espresso|\\btea\\b|boba|" +
            "bakery|mcdonald|burger|wendy'?s|\\bkfc\\b|taco|chipotle|subway|panera|chick-?fil-?a|popeyes|domino|" +
            "pizza|papa john|five guys|shake shack|sweetgreen|panda express|restaurant|grill|kitchen|diner|bistro|" +
            "sushi|ramen|\\bpho\\b|noodle|\\bdeli\\b|trader joe|whole foods|safeway|kroger|\\bqfc\\b|wegmans|aldi|" +
            "lidl|publix|albertsons|h-?e-?b\\b|sprouts|food lion|stop ?& ?shop|grocer|supermarket|market|tesco|" +
            "sainsbury|carrefour|mercadona|7-?eleven",
        Category.SHOPPING to "amazon|amzn|target|walmart|costco|best ?buy|ikea|home depot|lowe'?s|macy|nordstrom|" +
            "tj ?maxx|marshalls|\\bross\\b|kohl'?s|uniqlo|h&m|zara|\\bgap\\b|old navy|nike|apple store|\\bcvs\\b|" +
            "walgreens|rite aid|pharmacy|ebay|etsy|temu|shein|wayfair|\\bstore\\b|\\bshop\\b|\\bmall\\b",
    ).map { (category, words) -> Regex("(?i)$words") to category }

    /** By the shop's own name, or a typed item's ("lunch", "coffee"). */
    fun byName(name: String?): Category? {
        if (name.isNullOrBlank()) return null
        if (Regex("(?i)\\b(lunch|dinner|breakfast|brunch|snack|groceries)\\b").containsMatchIn(name)) return Category.FOOD
        return BY_NAME.firstOrNull { it.first.containsMatchIn(name) }?.second
    }

    private val FOOD_TAGS = setOf("restaurant", "cafe", "fast_food", "bar", "pub", "food_court", "ice_cream", "biergarten",
        "supermarket", "convenience", "greengrocer", "bakery", "butcher", "deli", "coffee", "tea", "alcohol",
        "beverages", "confectionery", "seafood", "cheese", "pastry", "wine")
    private val AROUND_TAGS = setOf("fuel", "parking", "parking_space", "car_wash", "charging_station", "bus_station",
        "taxi", "ferry_terminal", "car_rental", "car", "car_repair", "car_parts", "tyres", "station", "platform")

    /** By what OpenStreetMap says a place is: "amenity=cafe", "shop=supermarket". */
    fun byTag(tag: String?): Category? {
        if (tag.isNullOrBlank()) return null
        val key = tag.substringBefore('=')
        val value = tag.substringAfter('=', "")
        return when {
            value in FOOD_TAGS -> Category.FOOD
            value in AROUND_TAGS || key == "public_transport" || key == "railway" -> Category.TRANSPORT
            key == "shop" || value == "pharmacy" || value == "marketplace" || value == "mall" -> Category.SHOPPING
            else -> null
        }
    }

    /** The category to file a purchase under -- see the order above. [key] is what your choice is kept by. */
    fun of(chosen: Map<String, Category>, key: String?, name: String?, onTrip: Boolean, placeTag: String?, placeName: String?): Category =
        key?.let { chosen[it] }
            ?: (if (onTrip) Category.TRANSPORT else null)
            ?: byName(name)
            ?: byTag(placeTag)
            ?: byName(placeName)
            ?: Category.OTHER

    /** What a choice is kept by: the shop, or a typed item's words -- the same next time, whatever the case or spacing. */
    fun key(name: String?): String? =
        name?.lowercase(Locale.ROOT)?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }?.joinToString(" ")?.ifEmpty { null }

    // --- your choices, kept on the phone and in the Drive backup ---

    fun chosen(context: Context): Map<String, Category> {
        val json = runCatching { JSONObject(prefs(context).getString(KEY, "{}")!!) }.getOrNull() ?: return emptyMap()
        return json.keys().asSequence().mapNotNull { k ->
            Category.named(json.optString(k))?.let { k to it }
        }.toMap()
    }

    fun choose(context: Context, key: String, category: Category) {
        val all = chosen(context).toMutableMap().apply { put(key, category) }
        save(context, all)
        MoneyApps.changed(context)
    }

    /** From a backup: added where this phone has no choice of its own. Returns how many. */
    fun merge(context: Context, json: JSONObject?): Int {
        if (json == null) return 0
        val mine = chosen(context).toMutableMap()
        var added = 0
        json.keys().forEach { k ->
            if (k in mine) return@forEach
            Category.named(json.optString(k))?.let { mine[k] = it; added++ }
        }
        if (added > 0) save(context, mine)
        return added
    }

    fun toJson(context: Context) = JSONObject().apply { chosen(context).forEach { (k, v) -> put(k, v.name) } }

    private fun save(context: Context, all: Map<String, Category>) {
        prefs(context).edit().putString(KEY, JSONObject().apply { all.forEach { (k, v) -> put(k, v.name) } }.toString()).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The shop a charge names -- read again with today's rules when it was stored without one. */
    fun shop(p: io.github.mayueanyou.lifetracker.data.PaymentRow): String? =
        p.merchant ?: Reading.merchant(p.app, p.title, p.text, useTitle = KnownApps.role(p.pkg) !in setOf(Role.MESSAGES, Role.EMAIL))

    /** What a choice for a charge is kept by: its shop, or -- with none -- the shape of its message. */
    fun keyFor(p: io.github.mayueanyou.lifetracker.data.PaymentRow): String =
        key(shop(p)) ?: ("msg:" + Reading.pattern(p.title, p.text))

    /** What a choice for a typed item is kept by: its words -- or, with none, the item itself. */
    fun keyFor(item: io.github.mayueanyou.lifetracker.data.CostItemRow): String = key(item.what) ?: "item:${item.id}"

    /**
     * A day's money with every counted amount filed: charges by their shop, or
     * the stay or trip they were paid in; typed items by their words, or the
     * charge they stand for. What was counted -- by the rules [Pricing] totals
     * by -- is added up per category, so the categories make the day's total.
     */
    fun file(money: DayMoney, entries: List<io.github.mayueanyou.lifetracker.engine.Entry>, chosen: Map<String, Category>): DayMoney {
        if (money.total == null && money.perEntry.isEmpty() && money.unplaced.isEmpty()) return money
        val cats = HashMap<String, Category>()
        val sums = HashMap<Category, Double>()
        fun add(c: Category, amount: Double) { sums[c] = (sums[c] ?: 0.0) + amount }
        fun place(e: io.github.mayueanyou.lifetracker.engine.Entry?) =
            (e as? io.github.mayueanyou.lifetracker.engine.Entry.StayEntry)?.stay
        fun chargeCat(c: Charge, e: io.github.mayueanyou.lifetracker.engine.Entry?) = of(chosen, keyFor(c.payment), shop(c.payment),
            e is io.github.mayueanyou.lifetracker.engine.Entry.JourneyEntry, place(e)?.tag, place(e)?.place)
        money.perEntry.forEach { (i, m) ->
            val e = entries.getOrNull(i)
            m.charges.forEach { c ->
                val cat = chargeCat(c, e)
                cats["p${c.payment.id}"] = cat
                if (!m.cleared && !c.sameAsItem) add(cat, c.payment.amount)
            }
            m.items.forEach { item ->
                val twin = m.charges.firstOrNull { it.sameAsItem && kotlin.math.abs(it.payment.amount - item.amount) < 0.005 }
                val cat = when {
                    chosen[keyFor(item)] != null -> chosen[keyFor(item)]!!
                    item.what != null -> of(chosen, keyFor(item), item.what,
                        e is io.github.mayueanyou.lifetracker.engine.Entry.JourneyEntry, place(e)?.tag, place(e)?.place)
                    twin != null -> cats["p${twin.payment.id}"] ?: chargeCat(twin, e)
                    else -> of(chosen, null, null, e is io.github.mayueanyou.lifetracker.engine.Entry.JourneyEntry, place(e)?.tag, place(e)?.place)
                }
                cats["i${item.id}"] = cat
                add(cat, item.amount)
            }
        }
        money.unplaced.forEach { c ->
            val cat = chargeCat(c, null)
            cats["p${c.payment.id}"] = cat
            if (!c.sameAsItem) add(cat, c.payment.amount)
        }
        // Anything the total holds that no entry does -- a typed item whose stay has gone -- is Other.
        val rest = (money.total ?: 0.0) - sums.values.sum()
        if (rest > 0.005) add(Category.OTHER, rest)
        return money.copy(categories = cats, byCategory = sums.mapValues { Math.round(it.value * 100) / 100.0 }.filterValues { it > 0 })
    }
}
