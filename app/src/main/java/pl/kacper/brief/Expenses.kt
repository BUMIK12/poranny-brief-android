package pl.kacper.brief

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/* ---------- Kategorie ---------- */
object Cats {
    val list = listOf(
        "Jedzenie i zakupy", "Na mieście", "Transport i paliwo", "Gry i aplikacje",
        "Ubrania i sklepy", "Zdrowie i drogeria", "Rozrywka", "Rachunki i subskrypcje", "Inne"
    )
    val colors = mapOf(
        "Jedzenie i zakupy" to 0xFF4BA38AL, "Na mieście" to 0xFFE58A3AL, "Transport i paliwo" to 0xFF6C7BD9L,
        "Gry i aplikacje" to 0xFFA3304FL, "Ubrania i sklepy" to 0xFFC2577AL, "Zdrowie i drogeria" to 0xFF2E8B8BL,
        "Rozrywka" to 0xFFD9A441L, "Rachunki i subskrypcje" to 0xFF8C7A80L, "Inne" to 0xFFB9A3A8L
    )
    private val rules = listOf(
        "Jedzenie i zakupy" to listOf("żabka", "zabka", "biedronka", "lidl", "kaufland", "auchan", "carrefour", "netto", "dino", "stokrotka", "lewiatan", "aldi", "intermarche", "polomarket", "spar", "delikatesy", "piekarnia", "market"),
        "Na mieście" to listOf("mcdonald", "kfc", "burger", "pizza", "kebab", "subway", "starbucks", "costa", "cafe", "kawiarnia", "restauracja", "bistro", "pyszne", "glovo", "wolt", "uber eats", "bar "),
        "Transport i paliwo" to listOf("orlen", "bp ", "shell", "circle k", "moya", "amic", "lotos", "pkp", "koleje", "intercity", "polregio", "flixbus", "bolt", "uber", "free now", "jakdojade", "mpk", "parking", "autostrad"),
        "Gry i aplikacje" to listOf("steam", "roblox", "google play", "playstation", "xbox", "epic games", "nintendo", "app store", "riot"),
        "Rachunki i subskrypcje" to listOf("netflix", "spotify", "youtube", "disney", "hbo", "max ", "prime", "play ", "orange", "t-mobile", "plus ", "heyah", "claude", "openai", "anthropic", "icloud", "google one", "canva"),
        "Ubrania i sklepy" to listOf("zalando", "allegro", "amazon", "temu", "aliexpress", "shein", "h&m", "zara", "reserved", "cropp", "house", "sinsay", "pepco", "action", "ikea", "media expert", "rtv euro", "x-kom", "decathlon", "empik", "smyk", "lpp", "ccc", "4f", "sportisimo", "martes"),
        "Zdrowie i drogeria" to listOf("rossmann", "hebe", "apteka", "super-pharm", "dm ", "natura", "douglas", "sephora", "siłownia", "silownia", "fitness", "gym", "zdrofit", "calypso", "fabryka formy"),
        "Rozrywka" to listOf("kino", "cinema", "multikino", "helios", "eventim", "ebilet", "bilety", "teatr", "bowling", "escape")
    )
    val emojis = mapOf(
        "Jedzenie i zakupy" to "🛒", "Na mieście" to "🍔", "Transport i paliwo" to "⛽", "Gry i aplikacje" to "🎮",
        "Ubrania i sklepy" to "👕", "Zdrowie i drogeria" to "💊", "Rozrywka" to "🎬", "Rachunki i subskrypcje" to "📄", "Inne" to "•"
    )
    val short = mapOf(
        "Jedzenie i zakupy" to "Jedzenie", "Na mieście" to "Na mieście", "Transport i paliwo" to "Transport", "Gry i aplikacje" to "Gry",
        "Ubrania i sklepy" to "Sklepy", "Zdrowie i drogeria" to "Drogeria", "Rozrywka" to "Rozrywka", "Rachunki i subskrypcje" to "Rachunki", "Inne" to "Inne"
    )
    fun emoji(c: String) = emojis[c] ?: "•"
    fun guess(merchant: String): String {
        val m = " " + merchant.lowercase() + " "
        for ((c, keys) in rules) if (keys.any { m.contains(it) }) return c
        return "Inne"
    }
}

/* ---------- Magazyn wydatków + synchronizacja z Supabase ---------- */
class Expense(val id: String, val ts: Long, val amount: Double, val currency: String, val merchant: String, val category: String, val source: String) {
    val date: LocalDate get() = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
}

object Exp {
    private val lock = Mutex()
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("brief", Context.MODE_PRIVATE)
    private fun load(ctx: Context): JSONObject = runCatching { JSONObject(prefs(ctx).getString("exp", "{}")!!) }.getOrDefault(JSONObject())
    private fun save(ctx: Context, o: JSONObject) { prefs(ctx).edit().putString("exp", o.toString()).apply() }

    fun all(ctx: Context): List<Expense> {
        val o = load(ctx); val out = ArrayList<Expense>()
        o.keys().forEach { k ->
            val e = o.getJSONObject(k)
            if (!e.optBoolean("del")) out.add(Expense(k, e.getLong("ts"), e.getDouble("a"), e.optString("c", "PLN"), e.optString("m"), e.optString("cat", "Inne"), e.optString("src", "wallet")))
        }
        return out.sortedByDescending { it.ts }
    }

    @Synchronized
    fun add(ctx: Context, id: String, ts: Long, amount: Double, currency: String, merchant: String, cat: String, src: String) {
        val o = load(ctx)
        val prev = o.optJSONObject(id)
        val category = prev?.optString("cat")?.takeIf { prev.optBoolean("catSet") } ?: cat
        o.put(id, JSONObject().put("ts", ts).put("a", amount).put("c", currency).put("m", merchant).put("cat", category)
            .put("catSet", prev?.optBoolean("catSet") ?: false).put("src", src).put("dirty", true))
        save(ctx, o)
    }

    @Synchronized
    fun setCategory(ctx: Context, id: String, cat: String) {
        val o = load(ctx); val e = o.optJSONObject(id) ?: return
        e.put("cat", cat).put("catSet", true).put("dirty", true); save(ctx, o)
    }

    @Synchronized
    fun delete(ctx: Context, id: String) {
        val o = load(ctx); val e = o.optJSONObject(id) ?: return
        e.put("del", true).put("dirty", true); save(ctx, o)
    }

    private val JSONT = "application/json; charset=utf-8".toMediaType()

    fun parseTs(v: String): Long = runCatching { java.time.OffsetDateTime.parse(v.replace(" ", "T")).toInstant().toEpochMilli() }
        .recoverCatching { java.time.LocalDateTime.parse(v.replace(" ", "T").take(19)).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }
        .getOrDefault(System.currentTimeMillis())

    /** Wysyła lokalne zmiany i pobiera wydatki z ostatnich 400 dni. */
    suspend fun sync(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val s = Store(ctx)
            if (!s.loggedIn) return@withLock false
            try {
                val tok = Repo.accessToken(ctx)
                val o = load(ctx)
                val rows = JSONArray()
                o.keys().forEach { k ->
                    val e = o.getJSONObject(k); if (!e.optBoolean("dirty")) return@forEach
                    rows.put(JSONObject().put("id", k).put("ts", Instant.ofEpochMilli(e.getLong("ts")).toString()).put("amount", e.getDouble("a"))
                        .put("currency", e.optString("c", "PLN")).put("merchant", e.optString("m")).put("category", e.optString("cat", "Inne"))
                        .put("source", e.optString("src", "wallet")).put("deleted", e.optBoolean("del")).put("updated_at", Instant.now().toString()))
                }
                if (rows.length() > 0) {
                    val req = Request.Builder().url(Supa.URL + "/rest/v1/brief_expenses?on_conflict=id")
                        .header("apikey", Supa.KEY).header("Authorization", "Bearer $tok")
                        .header("Prefer", "resolution=merge-duplicates,return=minimal")
                        .post(rows.toString().toRequestBody(JSONT)).build()
                    Supa.http.newCall(req).execute().use { r -> if (!r.isSuccessful) return@withLock false }
                }
                val since = Instant.now().minusSeconds(400L * 86400).toString()
                val txt = Supa.get(tok, "brief_expenses?select=id,ts,amount,currency,merchant,category,source,deleted&ts=gte.$since&order=ts.desc&limit=3000")
                val arr = JSONArray(txt); val fresh = JSONObject()
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    fresh.put(r.getString("id"), JSONObject().put("ts", parseTs(r.getString("ts")))
                        .put("a", r.getDouble("amount")).put("c", r.optString("currency", "PLN")).put("m", r.optString("merchant")).put("cat", r.optString("category", "Inne"))
                        .put("catSet", true).put("src", r.optString("source", "wallet")).put("del", r.optBoolean("deleted")))
                }
                save(ctx, fresh)
                true
            } catch (e: Exception) { false }
        }
    }
}
