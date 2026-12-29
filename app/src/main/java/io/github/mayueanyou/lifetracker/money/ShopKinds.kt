package io.github.mayueanyou.lifetracker.money

import android.content.Context
import io.github.mayueanyou.lifetracker.engine.Geo
import io.github.mayueanyou.lifetracker.places.Lookups
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * What kind of place a shop is, asked of OpenStreetMap once per shop when
 * nothing on the phone can tell: its name, searched near where it was paid
 * -- "Davis Hot Chicken" -> amenity=fast_food. Only the shop's name and a
 * position rounded to about a kilometre are sent; no amount, card or time.
 * Off with "Look up place names online". Answers, and "nothing found", are
 * kept on the phone, so a shop is asked about once.
 */
object ShopKinds {
    private const val PREFS = "shop_kinds"
    private const val RETRY_MS = 30L * 24 * 3600_000     // nothing found: ask again a month on

    /** Shop key -> OpenStreetMap tag, for every shop asked about with an answer. */
    fun all(context: Context): Map<String, String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
            (v as? String)?.substringBefore('|')?.takeIf { it.isNotEmpty() }?.let { k to it }
        }.toMap()

    private fun asked(context: Context, key: String): Boolean {
        val v = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null) ?: return false
        val (tag, at) = v.substringBefore('|') to (v.substringAfter('|').toLongOrNull() ?: 0L)
        return tag.isNotEmpty() || System.currentTimeMillis() - at < RETRY_MS
    }

    /** Asks about each shop not yet asked about; returns how many answered. A second between asks, as OpenStreetMap asks. */
    suspend fun fill(context: Context, shops: List<Pair<String, Pair<Double, Double>?>>): Int {
        if (!Lookups.allowed(context)) return 0
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var answered = 0
        for ((name, near) in shops.distinctBy { Categories.key(it.first) }.take(8)) {
            val key = Categories.key(name) ?: continue
            if (asked(context, key)) continue
            val bias = near?.let { (lat, lon) -> String.format(Locale.ROOT, "&lat=%.2f&lon=%.2f", lat, lon) }.orEmpty()
            val text = Lookups.http("https://photon.komoot.io/api/?q=" + URLEncoder.encode(name, "UTF-8") + bias +
                "&limit=8&lang=en", null, 10_000) ?: continue      // no answer: ask again another time
            val tag = runCatching { pick(text, name, near) }.getOrNull()
            prefs.edit().putString(key, (tag ?: "") + "|" + System.currentTimeMillis()).apply()
            if (tag != null) answered++
            delay(1100)
        }
        if (answered > 0) MoneyApps.changed(context)
        return answered
    }

    /**
     * The kind of place among search results that is this shop: a name that
     * shares most of its telling words, a kind that says what is sold, and --
     * given where it was paid -- within 50 km of there.
     */
    fun pick(json: String, name: String, near: Pair<Double, Double>?): String? {
        fun words(s: String) = s.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }.toSet()
        val mine = words(name).ifEmpty { return null }
        val features = JSONObject(json).optJSONArray("features") ?: return null
        for (i in 0 until features.length()) {
            val f = features.getJSONObject(i)
            val p = f.optJSONObject("properties") ?: continue
            val theirs = words(p.optString("name"))
            if (theirs.isEmpty()) continue
            val shared = mine.intersect(theirs).size.toDouble()
            if (shared / mine.size < 0.6 || shared / theirs.size < 0.5) continue
            if (near != null) {
                val c = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                if (Geo.metres(near.first, near.second, c.getDouble(1), c.getDouble(0)) > 50_000) continue
            }
            val tag = "${p.optString("osm_key")}=${p.optString("osm_value")}"
            if (Categories.byTag(tag) != null) return tag
        }
        return null
    }
}
