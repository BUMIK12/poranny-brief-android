package pl.kacper.brief

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/* ---------- Supabase ---------- */
object Supa {
    const val URL = "https://zqssyvyrjnvpjdnepeay.supabase.co"
    const val KEY = "sb_publishable_ZMb1tA-sQEp2K1NeX0TLXA_Zd1cB4zM"
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val JSONT = "application/json; charset=utf-8".toMediaType()

    class AuthException(msg: String) : Exception(msg)

    private fun call(req: Request): Pair<Int, String> {
        http.newCall(req).execute().use { r -> return r.code to (r.body?.string() ?: "") }
    }

    fun login(email: String, password: String): JSONObject {
        val body = JSONObject().put("email", email).put("password", password).toString().toRequestBody(JSONT)
        val (code, text) = call(
            Request.Builder().url("$URL/auth/v1/token?grant_type=password")
                .header("apikey", KEY).post(body).build()
        )
        if (code != 200) {
            val msg = runCatching { JSONObject(text).optString("error_description", JSONObject(text).optString("msg")) }.getOrNull()
            throw AuthException(if (msg.isNullOrBlank()) "Błąd logowania ($code)" else msg)
        }
        return JSONObject(text)
    }

    fun refresh(refreshToken: String): JSONObject {
        val body = JSONObject().put("refresh_token", refreshToken).toString().toRequestBody(JSONT)
        val (code, text) = call(
            Request.Builder().url("$URL/auth/v1/token?grant_type=refresh_token")
                .header("apikey", KEY).post(body).build()
        )
        if (code != 200) throw AuthException("Sesja wygasła, zaloguj się ponownie")
        return JSONObject(text)
    }

    fun get(token: String, pathAndQuery: String): String {
        val (code, text) = call(
            Request.Builder().url("$URL/rest/v1/$pathAndQuery")
                .header("apikey", KEY).header("Authorization", "Bearer $token").get().build()
        )
        if (code == 401) throw AuthException("401")
        if (code !in 200..299) throw IOException("HTTP $code: $text")
        return text
    }

    fun upsertGym(token: String, rows: JSONArray) {
        val (code, text) = call(
            Request.Builder().url("$URL/rest/v1/brief_gym_log?on_conflict=user_id,kind,day,exercise")
                .header("apikey", KEY).header("Authorization", "Bearer $token")
                .header("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(rows.toString().toRequestBody(JSONT)).build()
        )
        if (code == 401) throw AuthException("401")
        if (code !in 200..299) throw IOException("HTTP $code: $text")
    }

    fun deleteGym(token: String, kind: String, day: String, exercise: String) {
        val url = "$URL/rest/v1/brief_gym_log".toHttpUrl().newBuilder()
            .addQueryParameter("kind", "eq.$kind")
            .addQueryParameter("day", "eq.$day")
            .addQueryParameter("exercise", "eq.$exercise")
            .build()
        val (code, text) = call(
            Request.Builder().url(url).header("apikey", KEY).header("Authorization", "Bearer $token")
                .header("Prefer", "return=minimal").delete().build()
        )
        if (code == 401) throw AuthException("401")
        if (code !in 200..299) throw IOException("HTTP $code: $text")
    }
}

/* ---------- Lokalny magazyn ---------- */
class Store(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("brief", Context.MODE_PRIVATE)

    var accessToken: String?
        get() = p.getString("at", null)
        set(v) { p.edit().putString("at", v).apply() }
    var refreshToken: String?
        get() = p.getString("rt", null)
        set(v) { p.edit().putString("rt", v).apply() }
    var expiresAt: Long
        get() = p.getLong("exp", 0)
        set(v) { p.edit().putLong("exp", v).apply() }
    var email: String
        get() = p.getString("email", "kacperox257@gmail.com")!!
        set(v) { p.edit().putString("email", v).apply() }
    var briefJson: String?
        get() = p.getString("brief", null)
        set(v) { p.edit().putString("brief", v).apply() }
    var briefDay: String?
        get() = p.getString("briefDay", null)
        set(v) { p.edit().putString("briefDay", v).apply() }
    var lastSync: Long
        get() = p.getLong("sync", 0)
        set(v) { p.edit().putLong("sync", v).apply() }
    var lastError: String?
        get() = p.getString("err", null)
        set(v) { p.edit().putString("err", v).apply() }

    /** "auto", "light" albo "dark" */
    var theme: String
        get() = p.getString("theme", "auto")!!
        set(v) { p.edit().putString("theme", v).apply() }

    val loggedIn get() = refreshToken != null

    fun saveSession(j: JSONObject) {
        accessToken = j.getString("access_token")
        refreshToken = j.getString("refresh_token")
        expiresAt = System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600)
    }

    fun logout() { p.edit().remove("at").remove("rt").remove("exp").apply() }

    fun brief(): JSONObject? = briefJson?.let { runCatching { JSONObject(it) }.getOrNull() }

    /* dziennik siłowni: klucz "kind|day|exercise" -> {v, del, dirty} */
    fun gymLog(): JSONObject = runCatching { JSONObject(p.getString("gym", "{}")!!) }.getOrDefault(JSONObject())
    fun saveGymLog(o: JSONObject) { p.edit().putString("gym", o.toString()).apply() }
}

/* ---------- Plan siłowni ---------- */
class Exercise(val n: String, val s: Int, val r: String, val rest: String, val alt: String?)
class Workout(val id: String, val name: String, val focus: String, val time: String, val ex: List<Exercise>)

class GymPlan(o: JSONObject) {
    val start: LocalDate = LocalDate.parse(o.getString("start"))
    val from: LocalDate = LocalDate.parse(o.getString("from"))
    val weight0: Double = o.optDouble("weight0", 50.0)
    val height: Int = o.optInt("height", 0)
    private val schedule = HashMap<LocalDate, String>()
    private val days = ArrayList<Int>()
    private val rotation = ArrayList<List<String>>()
    val notes = HashMap<LocalDate, String>()
    val workouts = LinkedHashMap<String, Workout>()
    val tips = ArrayList<String>()

    init {
        o.optJSONArray("schedule")?.let { a -> for (i in 0 until a.length()) { val x = a.getJSONObject(i); schedule[LocalDate.parse(x.getString("date"))] = x.getString("w") } }
        o.optJSONArray("days")?.let { a -> for (i in 0 until a.length()) days.add(a.getInt(i)) }
        o.optJSONArray("rotation")?.let { a -> for (i in 0 until a.length()) { val r = a.getJSONArray(i); rotation.add((0 until r.length()).map { r.getString(it) }) } }
        o.optJSONObject("notes")?.let { n -> n.keys().forEach { k -> notes[LocalDate.parse(k)] = n.getString(k) } }
        o.getJSONObject("workouts").let { w ->
            w.keys().forEach { k ->
                val x = w.getJSONObject(k); val ea = x.getJSONArray("ex")
                val ex = (0 until ea.length()).map { i -> val e = ea.getJSONObject(i); Exercise(e.getString("n"), e.getInt("s"), e.getString("r"), e.getString("rest"), e.optString("alt").ifBlank { null }) }
                workouts[k] = Workout(k, x.getString("name"), x.getString("focus"), x.getString("time"), ex)
            }
        }
        o.optJSONArray("tips")?.let { a -> for (i in 0 until a.length()) tips.add(a.getString(i)) }
    }

    fun workoutFor(d: LocalDate): Workout? {
        if (d.isBefore(start)) return null
        schedule[d]?.let { return workouts[it] }
        if (d.isBefore(from)) return null
        val js = d.dayOfWeek.value % 7 // 0 = niedziela, jak w JS
        val i = days.indexOf(js); if (i < 0 || rotation.isEmpty()) return null
        val mon = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val wk = Math.floorDiv(ChronoUnit.DAYS.between(from, mon), 7L)
        val rot = rotation[Math.floorMod(wk, rotation.size.toLong()).toInt()]
        return workouts[rot.getOrNull(i) ?: return null]
    }

    fun next(after: LocalDate): Pair<LocalDate, Workout>? {
        var d = after
        repeat(21) { workoutFor(d)?.let { return d to it }; d = d.plusDays(1) }
        return null
    }

    companion object {
        @Volatile private var cached: GymPlan? = null
        fun get(ctx: Context): GymPlan = cached ?: GymPlan(JSONObject(ctx.assets.open("gym.json").bufferedReader().use { it.readText() })).also { cached = it }
    }
}

/* ---------- Repozytorium: logika i synchronizacja ---------- */
object Repo {
    private val lock = Mutex()

    private fun token(s: Store): String {
        val now = System.currentTimeMillis() / 1000
        val at = s.accessToken
        if (at != null && s.expiresAt - 60 > now) return at
        val rt = s.refreshToken ?: throw Supa.AuthException("Zaloguj się")
        s.saveSession(Supa.refresh(rt))
        return s.accessToken!!
    }

    /** Ważny token dostępu (odświeża go w razie potrzeby). Wywoływać poza wątkiem UI. */
    fun accessToken(ctx: Context): String = token(Store(ctx))

    private fun <T> withToken(s: Store, f: (String) -> T): T = try { f(token(s)) } catch (e: Supa.AuthException) {
        if (e.message == "401") { s.expiresAt = 0; f(token(s)) } else throw e
    }

    suspend fun login(ctx: Context, email: String, password: String) = withContext(Dispatchers.IO) {
        val s = Store(ctx)
        s.saveSession(Supa.login(email.trim(), password))
        s.email = email.trim()
    }

    /** Pobiera brief i synchronizuje siłownię. Zwraca komunikat błędu albo null. */
    suspend fun refresh(ctx: Context): String? = withContext(Dispatchers.IO) {
        lock.withLock {
            val s = Store(ctx)
            if (!s.loggedIn) return@withLock "Zaloguj się"
            try {
                syncGymLocked(s)
                val txt = withToken(s) { Supa.get(it, "brief_daily?select=day,data&order=day.desc&limit=1") }
                val arr = JSONArray(txt)
                if (arr.length() > 0) {
                    val row = arr.getJSONObject(0)
                    s.briefJson = row.getJSONObject("data").toString()
                    s.briefDay = row.getString("day")
                }
                s.lastSync = System.currentTimeMillis()
                s.lastError = null
                null
            } catch (e: Supa.AuthException) {
                if (e.message != "401") s.logout()
                s.lastError = e.message; e.message
            } catch (e: Exception) {
                s.lastError = "Brak połączenia"; "Brak połączenia – pokazuję zapisane dane"
            }
        }
    }

    suspend fun syncGym(ctx: Context) = withContext(Dispatchers.IO) {
        lock.withLock { runCatching { syncGymLocked(Store(ctx)) } }
    }

    private fun syncGymLocked(s: Store) {
        if (!s.loggedIn) return
        val log = s.gymLog()
        // 1) wyślij lokalne zmiany
        val up = JSONArray()
        val keys = log.keys().asSequence().toList()
        for (k in keys) {
            val e = log.getJSONObject(k); if (!e.optBoolean("dirty")) continue
            val (kind, day, ex) = k.split("|", limit = 3).let { Triple(it[0], it[1], it.getOrElse(2) { "" }) }
            if (e.optBoolean("del")) {
                withToken(s) { Supa.deleteGym(it, kind, day, ex) }
                log.remove(k)
            } else {
                up.put(JSONObject().put("kind", kind).put("day", day).put("exercise", ex)
                    .put("value", if (e.isNull("v")) JSONObject.NULL else e.getDouble("v"))
                    .put("updated_at", Instant.now().toString()))
            }
        }
        if (up.length() > 0) withToken(s) { Supa.upsertGym(it, up) }
        // 2) pobierz stan z serwera
        val txt = withToken(s) { Supa.get(it, "brief_gym_log?select=kind,day,exercise,value&order=day.asc&limit=5000") }
        val arr = JSONArray(txt)
        val fresh = JSONObject()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val k = r.getString("kind") + "|" + r.getString("day") + "|" + r.optString("exercise", "")
            fresh.put(k, JSONObject().put("v", if (r.isNull("value")) JSONObject.NULL else r.getDouble("value")))
        }
        s.saveGymLog(fresh)
    }

    /* --- operacje lokalne (zapis natychmiast, synchronizacja w tle) --- */
    private fun key(kind: String, day: LocalDate, ex: String = "") = "$kind|$day|$ex"

    fun isDone(ctx: Context, day: LocalDate): Boolean {
        val e = Store(ctx).gymLog().optJSONObject(key("done", day)) ?: return false
        return !e.optBoolean("del")
    }

    fun setDone(ctx: Context, day: LocalDate, done: Boolean) = put(ctx, key("done", day), if (done) 1.0 else null, !done)

    fun doneDays(ctx: Context): Set<LocalDate> {
        val log = Store(ctx).gymLog(); val out = HashSet<LocalDate>()
        log.keys().forEach { k -> if (k.startsWith("done|") && !log.getJSONObject(k).optBoolean("del")) runCatching { out.add(LocalDate.parse(k.split("|")[1])) } }
        return out
    }

    fun kg(ctx: Context, day: LocalDate, ex: String): Double? {
        val e = Store(ctx).gymLog().optJSONObject(key("kg", day, ex)) ?: return null
        return if (e.optBoolean("del") || e.isNull("v")) null else e.getDouble("v")
    }

    fun lastKgBefore(ctx: Context, day: LocalDate, ex: String): Double? {
        val log = Store(ctx).gymLog(); var best: Pair<LocalDate, Double>? = null
        log.keys().forEach { k ->
            val parts = k.split("|", limit = 3)
            if (parts.size == 3 && parts[0] == "kg" && parts[2] == ex) {
                val d = runCatching { LocalDate.parse(parts[1]) }.getOrNull() ?: return@forEach
                val e = log.getJSONObject(k)
                if (d.isBefore(day) && !e.optBoolean("del") && !e.isNull("v") && (best == null || d.isAfter(best!!.first))) best = d to e.getDouble("v")
            }
        }
        return best?.second
    }

    fun setKg(ctx: Context, day: LocalDate, ex: String, v: Double?) = put(ctx, key("kg", day, ex), v, v == null)

    fun weights(ctx: Context): List<Pair<LocalDate, Double>> {
        val log = Store(ctx).gymLog(); val out = ArrayList<Pair<LocalDate, Double>>()
        log.keys().forEach { k ->
            if (k.startsWith("weight|")) { val e = log.getJSONObject(k); if (!e.optBoolean("del") && !e.isNull("v")) runCatching { out.add(LocalDate.parse(k.split("|")[1]) to e.getDouble("v")) } }
        }
        return out.sortedBy { it.first }
    }

    fun setWeight(ctx: Context, day: LocalDate, v: Double) = put(ctx, key("weight", day), v, false)

    /* historia ciężarów: ćwiczenie -> lista (dzień, kg) od najstarszego */
    fun kgHistory(ctx: Context): Map<String, List<Pair<LocalDate, Double>>> {
        val log = Store(ctx).gymLog(); val out = HashMap<String, ArrayList<Pair<LocalDate, Double>>>()
        log.keys().forEach { k ->
            val parts = k.split("|", limit = 3)
            if (parts.size == 3 && parts[0] == "kg") {
                val e = log.getJSONObject(k)
                if (!e.optBoolean("del") && !e.isNull("v")) runCatching { out.getOrPut(parts[2]) { ArrayList() }.add(LocalDate.parse(parts[1]) to e.getDouble("v")) }
            }
        }
        return out.mapValues { it.value.sortedBy { p -> p.first } }
    }

    /* odhaczanie pojedynczych ćwiczeń */
    fun isExDone(ctx: Context, day: LocalDate, ex: String): Boolean {
        val e = Store(ctx).gymLog().optJSONObject(key("ex", day, ex)) ?: return false
        return !e.optBoolean("del")
    }
    fun setExDone(ctx: Context, day: LocalDate, ex: String, on: Boolean) = put(ctx, key("ex", day, ex), if (on) 1.0 else null, !on)

    private fun put(ctx: Context, k: String, v: Double?, del: Boolean) {
        val s = Store(ctx); val log = s.gymLog()
        log.put(k, JSONObject().put("v", v ?: JSONObject.NULL).put("del", del).put("dirty", true))
        s.saveGymLog(log)
    }
}
