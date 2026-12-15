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

/* ---------- Odczyt powiadomień Portfela Google ---------- */
object WalletParser {
    private val sym = "(zł|zl|PLN|EUR|€|USD|\\$|GBP|£|CZK|Kč)"
    private val num = "(\\d{1,3}(?:[ \\u00A0.]\\d{3})*(?:[,.]\\d{1,2})?|\\d+(?:[,.]\\d{1,2})?)"
    private val after = Regex("$num\\s*$sym", RegexOption.IGNORE_CASE)
    private val before = Regex("$sym\\s*$num", RegexOption.IGNORE_CASE)
    private val cardDigits = Regex("[•*·.]{1,4}\\s*\\d{2,4}")

    data class Parsed(val amount: Double, val currency: String, val merchant: String)

    fun clean(s: String) = cardDigits.replace(s, "").replace(Regex("\\s+"), " ").trim()

    private fun toNum(s: String): Double? {
        var t = s.replace(" ", "").replace(" ", "")
        if (t.contains(',') && t.contains('.')) t = t.replace(".", "").replace(',', '.')
        else if (t.contains(',')) t = t.replace(',', '.')
        else if (Regex("\\.\\d{3}$").containsMatchIn(t)) t = t.replace(".", "")
        return t.toDoubleOrNull()
    }

    private fun cur(s: String) = when (s.lowercase()) { "zł", "zl", "pln" -> "PLN"; "€", "eur" -> "EUR"; "$", "usd" -> "USD"; "£", "gbp" -> "GBP"; "kč", "czk" -> "CZK"; else -> s.uppercase() }

    fun parse(title: String, text: String): Parsed? {
        val all = "$title\n$text"
        // pomiń zwroty, odrzucone i informacyjne
        val low = all.lowercase()
        if (listOf("odrzucon", "declined", "nie udało", "failed", "zwrot", "refund").any { low.contains(it) }) return null
        val m1 = after.find(all); val m2 = before.find(all)
        val (amountStr, curStr, hit) = when {
            m1 != null -> Triple(m1.groupValues[1], m1.groupValues[2], m1)
            m2 != null -> Triple(m2.groupValues[2], m2.groupValues[1], m2)
            else -> return null
        }
        val amount = toNum(amountStr) ?: return null
        if (amount <= 0 || amount > 100000) return null
        // sprzedawca: tytuł, chyba że to nazwa aplikacji albo sama kwota
        var merchant = clean(title)
        if (merchant.isBlank() || merchant.contains(hit.value) || merchant.lowercase().contains("google") || merchant.lowercase().contains("wallet") || merchant.lowercase().contains("portfel")) {
            val t = clean(text).replace(hit.value, "").replace(Regex("(?i)(zapłacono|zapłaciłeś|płatność|payment|paid|w |at |kartą|with|card|visa|mastercard)"), " ")
            merchant = t.replace(Regex("\\s+"), " ").trim(' ', '-', '·', ',', '.')
        }
        if (merchant.isBlank()) merchant = "Płatność telefonem"
        return Parsed(amount, cur(curStr), merchant.take(60))
    }
}

class WalletListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName !in WALLET_PACKAGES) return
        val ex = sbn.notification?.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        val ctx = applicationContext
        Exp.logRaw(ctx, WalletParser.clean(title), WalletParser.clean(text))
        val p = WalletParser.parse(title, text) ?: return
        val whenMs = sbn.notification.`when`.takeIf { it > 0 } ?: sbn.postTime
        val id = "w-" + sha1(sbn.key + "|" + whenMs).take(20)
        Exp.add(ctx, id, whenMs, p.amount, p.currency, p.merchant, Cats.guess(p.merchant), "wallet")
        scope.launch { Exp.sync(ctx) }
    }

    companion object {
        val WALLET_PACKAGES = setOf("com.google.android.apps.walletnfcrel", "com.google.android.apps.nbu.paisa.user")
        fun enabled(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(ctx, WalletListener::class.java).flattenToString()
            return flat.split(":").any { it == me }
        }
        fun sha1(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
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

    fun logRaw(ctx: Context, title: String, text: String) {
        val p = prefs(ctx); val a = runCatching { JSONArray(p.getString("expRaw", "[]")) }.getOrDefault(JSONArray())
        val n = JSONArray(); n.put(JSONObject().put("t", title.take(80)).put("x", text.take(160)).put("at", System.currentTimeMillis()))
        for (i in 0 until minOf(4, a.length())) n.put(a.get(i))
        p.edit().putString("expRaw", n.toString()).apply()
    }

    fun raw(ctx: Context): List<Triple<String, String, Long>> {
        val a = runCatching { JSONArray(prefs(ctx).getString("expRaw", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { val o = a.getJSONObject(it); Triple(o.optString("t"), o.optString("x"), o.optLong("at")) }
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
