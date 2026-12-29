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

/* ---------- Supabase (projekt „poranny-brief”, osobny od sklepu) ---------- */
object Supa {
    const val URL = "https://vfvwhskmpthvmzkdxqqb.supabase.co"
    const val KEY = "sb_publishable_EadKQeQC3_vghhxPwMp0og_pYQrKliQ"
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
    private val JSONT = "application/json; charset=utf-8".toMediaType()

    class AuthException(msg: String) : Exception(msg)

    private fun call(req: Request): Pair<Int, String> {
        http.newCall(req).execute().use { r -> return r.code to (r.body?.string() ?: "") }
    }

    private fun errMsg(text: String, fallback: String): String = runCatching {
        val o = JSONObject(text)
        listOf("error", "error_description", "msg", "message").map { o.optString(it) }.firstOrNull { it.isNotBlank() }
    }.getOrNull() ?: fallback

    fun login(email: String, password: String): JSONObject {
        val body = JSONObject().put("email", email).put("password", password).toString().toRequestBody(JSONT)
        val (code, text) = call(Request.Builder().url("$URL/auth/v1/token?grant_type=password").header("apikey", KEY).post(body).build())
        if (code != 200) {
            val m = errMsg(text, "Błąd logowania ($code)")
            throw AuthException(if (m.contains("Invalid login", true)) "Zły e-mail albo hasło" else m)
        }
        return JSONObject(text)
    }

    /** Rejestracja z kodem zaproszenia (funkcja „signup” na serwerze). */
    fun signup(email: String, password: String, code: String, name: String) {
        val body = JSONObject().put("email", email).put("password", password).put("code", code).put("name", name).toString().toRequestBody(JSONT)
        val (c, text) = call(Request.Builder().url("$URL/functions/v1/signup").header("apikey", KEY).post(body).build())
        if (c != 200) throw AuthException(errMsg(text, "Nie udało się założyć konta ($c)"))
    }

    /** Wywołanie funkcji serwera (edge function). */
    fun fn(name: String, body: JSONObject, token: String? = null): JSONObject {
        val b = Request.Builder().url("$URL/functions/v1/$name").header("apikey", KEY)
        if (token != null) b.header("Authorization", "Bearer $token")
        val (c, text) = call(b.post(body.toString().toRequestBody(JSONT)).build())
        if (c !in 200..299) throw IOException(errMsg(text, "Błąd serwera ($c)"))
        return runCatching { JSONObject(text) }.getOrDefault(JSONObject())
    }

    fun changePassword(token: String, password: String) {
        val (c, text) = call(Request.Builder().url("$URL/auth/v1/user").header("apikey", KEY).header("Authorization", "Bearer $token")
            .put(JSONObject().put("password", password).toString().toRequestBody(JSONT)).build())
        if (c == 401) throw AuthException("401")
        if (c !in 200..299) throw IOException(errMsg(text, "Nie udało się zmienić hasła ($c)").let { if (it.contains("different", true)) "Nowe hasło musi być inne niż obecne" else it })
    }

    fun refresh(refreshToken: String): JSONObject {
        val body = JSONObject().put("refresh_token", refreshToken).toString().toRequestBody(JSONT)
        val (code, text) = call(Request.Builder().url("$URL/auth/v1/token?grant_type=refresh_token").header("apikey", KEY).post(body).build())
        if (code != 200) throw AuthException("Sesja wygasła, zaloguj się ponownie")
        return JSONObject(text)
    }

    private fun check(code: Int, text: String) {
        if (code == 401) throw AuthException("401")
        if (code !in 200..299) throw IOException("HTTP $code: $text")
    }

    fun get(token: String, pathAndQuery: String): String {
        val (code, text) = call(Request.Builder().url("$URL/rest/v1/$pathAndQuery").header("apikey", KEY).header("Authorization", "Bearer $token").get().build())
        check(code, text); return text
    }

    fun upsert(token: String, table: String, onConflict: String, rows: JSONArray) {
        val (code, text) = call(
            Request.Builder().url("$URL/rest/v1/$table?on_conflict=$onConflict")
                .header("apikey", KEY).header("Authorization", "Bearer $token")
                .header("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(rows.toString().toRequestBody(JSONT)).build()
        )
        check(code, text)
    }

    fun patch(token: String, table: String, filter: String, body: JSONObject) {
        val (code, text) = call(
            Request.Builder().url("$URL/rest/v1/$table?$filter")
                .header("apikey", KEY).header("Authorization", "Bearer $token").header("Prefer", "return=minimal")
                .patch(body.toString().toRequestBody(JSONT)).build()
        )
        check(code, text)
    }

    /** Zdjęcie profilowe do Storage (avatars/<uid>/avatar.jpg, nadpisuje poprzednie). */
    fun uploadAvatar(token: String, uid: String, jpg: ByteArray) {
        val (code, text) = call(
            Request.Builder().url("$URL/storage/v1/object/avatars/$uid/avatar.jpg").header("apikey", KEY).header("Authorization", "Bearer $token")
                .header("x-upsert", "true").header("cache-control", "3600")
                .post(jpg.toRequestBody("image/jpeg".toMediaType())).build()
        )
        check(code, text)
    }

    fun rpc(token: String, fn: String, body: JSONObject = JSONObject()): String {
        val (code, text) = call(
            Request.Builder().url("$URL/rest/v1/rpc/$fn").header("apikey", KEY).header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(JSONT)).build()
        )
        check(code, text); return text
    }
}

/* ---------- Profil użytkownika: moduły, miasto, egzamin, plan siłowni ---------- */
class Profile(val o: JSONObject) {
    val name: String get() = o.optString("name")
    val city: String get() = o.optString("city").takeIf { it != "null" } ?: ""
    val lat: Double? get() = if (o.has("lat") && !o.isNull("lat")) o.optDouble("lat") else null
    val lon: Double? get() = if (o.has("lon") && !o.isNull("lon")) o.optDouble("lon") else null
    val modules: Set<String> get() = o.optJSONArray("modules")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
    fun has(m: String) = m in modules
    val exam: JSONObject? get() = o.optJSONObject("exam")
    val gym: JSONObject get() = o.optJSONObject("gym") ?: JSONObject()
    val weight: Double? get() = if (o.has("weight") && !o.isNull("weight")) o.optDouble("weight") else null
    val share: Boolean get() = o.optBoolean("share_gym")
    val onboarded: Boolean get() = o.optBoolean("onboarded")
    val avatar: String? get() = o.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }
    val code: String get() = o.optString("friend_code").takeIf { it != "null" } ?: ""
    val shareLifts: Boolean get() = o.optBoolean("share_lifts", true)
    val keyLifts: List<String> get() = gym.optJSONArray("key")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
}

/* ---------- Lokalny magazyn ---------- */
class Store(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("brief", Context.MODE_PRIVATE)

    init {
        // nowa baza = czyste dane lokalne (zostaje tylko motyw)
        if (p.getString("proj", null) != Supa.URL) {
            val theme = p.getString("theme", "auto")
            p.edit().clear().putString("theme", theme).putString("proj", Supa.URL).apply()
        }
    }

    var accessToken: String?
        get() = p.getString("at", null)
        set(v) { p.edit().putString("at", v).apply() }
    var refreshToken: String?
        get() = p.getString("rt", null)
        set(v) { p.edit().putString("rt", v).apply() }
    var expiresAt: Long
        get() = runCatching { p.getLong("tok_exp", 0) }.getOrDefault(0)
        set(v) { p.edit().putLong("tok_exp", v).apply() }
    var userId: String?
        get() = p.getString("uid", null)
        set(v) { p.edit().putString("uid", v).apply() }
    var email: String
        get() = p.getString("email", "")!!
        set(v) { p.edit().putString("email", v).apply() }
    var briefJson: String?
        get() = p.getString("brief", null)
        set(v) { p.edit().putString("brief", v).apply() }
    var briefDay: String?
        get() = p.getString("briefDay", null)
        set(v) { p.edit().putString("briefDay", v).apply() }
    var profileJson: String?
        get() = p.getString("profile", null)
        set(v) { p.edit().putString("profile", v).apply() }
    var remindOn: Boolean
        get() = runCatching { p.getBoolean("remindOn", false) }.getOrDefault(false)
        set(v) { p.edit().putBoolean("remindOn", v).apply() }
    var remindMin: Int
        get() = runCatching { p.getInt("remindMin", 17 * 60) }.getOrDefault(17 * 60)
        set(v) { p.edit().putInt("remindMin", v).apply() }
    /** Zapamiętany stan dla powiadomień (JSON): widziane zaproszenia, aktywność, miejsce w rankingu. */
    var notifState: JSONObject
        get() = runCatching { JSONObject(p.getString("notifState", "{}")!!) }.getOrDefault(JSONObject())
        set(v) { p.edit().putString("notifState", v.toString()).apply() }
    var profileSent: String?
        get() = p.getString("pubSent", null)
        set(v) { p.edit().putString("pubSent", v).apply() }
    var lastSync: Long
        get() = runCatching { p.getLong("sync", 0) }.getOrDefault(0)
        set(v) { p.edit().putLong("sync", v).apply() }
    var lastError: String?
        get() = p.getString("err", null)
        set(v) { p.edit().putString("err", v).apply() }
    var statsSent: String?
        get() = p.getString("statsSent", null)
        set(v) { p.edit().putString("statsSent", v).apply() }

    /** "auto", "light" albo "dark" */
    var theme: String
        get() = p.getString("theme", "auto")!!
        set(v) { p.edit().putString("theme", v).apply() }

    val loggedIn get() = refreshToken != null

    fun saveSession(j: JSONObject) {
        accessToken = j.getString("access_token")
        refreshToken = j.getString("refresh_token")
        expiresAt = System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600)
        j.optJSONObject("user")?.optString("id")?.takeIf { it.isNotBlank() }?.let { userId = it }
    }

    fun logout() {
        val theme = theme
        p.edit().clear().putString("theme", theme).putString("proj", Supa.URL).apply()
    }

    fun brief(): JSONObject? = briefJson?.let { runCatching { JSONObject(it) }.getOrNull() }
    fun profile(): Profile? = profileJson?.let { runCatching { Profile(JSONObject(it)) }.getOrNull() }

    /* dziennik siłowni: klucz "dzień|ćwiczenie" -> {d: dane, del, dirty} */
    fun gymLog(): JSONObject = runCatching { JSONObject(p.getString("gym2", "{}")!!) }.getOrDefault(JSONObject())
    fun saveGymLog(o: JSONObject) { p.edit().putString("gym2", o.toString()).apply() }
}

/* ---------- Plan siłowni (z profilu) ---------- */
class Exercise(val id: String, val n: String, val s: Int, val r: String, val rest: String, val alt: String?)
class Workout(val id: String, val name: String, val focus: String, val time: String, val ex: List<Exercise>)

class GymPlan(o: JSONObject, val weight0: Double = 0.0) {
    val start: LocalDate = runCatching { LocalDate.parse(o.getString("start")) }.getOrDefault(LocalDate.of(2000, 1, 1))
    val from: LocalDate = runCatching { LocalDate.parse(o.getString("from")) }.getOrDefault(start)
    private val schedule = HashMap<LocalDate, String>()
    private val days = ArrayList<Int>()
    private val rotation = ArrayList<List<String>>()
    val notes = HashMap<LocalDate, String>()
    val workouts = LinkedHashMap<String, Workout>()
    val tips = ArrayList<String>()
    val template: String = o.optString("template")
    val isEmpty get() = workouts.isEmpty()
    val daysPerWeek get() = days.size

    init {
        when (val sc = o.opt("schedule")) {
            is JSONArray -> for (i in 0 until sc.length()) { val x = sc.getJSONObject(i); runCatching { schedule[LocalDate.parse(x.getString("date"))] = x.getString("w") } }
            is JSONObject -> sc.keys().forEach { k -> runCatching { schedule[LocalDate.parse(k)] = sc.getString(k) } }
        }
        o.optJSONArray("days")?.let { a -> for (i in 0 until a.length()) days.add(a.getInt(i)) }
        o.optJSONArray("rotation")?.let { a -> for (i in 0 until a.length()) { val r = a.getJSONArray(i); rotation.add((0 until r.length()).map { r.getString(it) }) } }
        o.optJSONObject("notes")?.let { n -> n.keys().forEach { k -> runCatching { notes[LocalDate.parse(k)] = n.getString(k) } } }
        o.optJSONObject("workouts")?.let { w ->
            w.keys().forEach { k ->
                val x = w.getJSONObject(k); val ea = x.optJSONArray("ex") ?: JSONArray()
                val ex = (0 until ea.length()).map { i ->
                    val e = ea.getJSONObject(i)
                    val id = e.optString("id").ifBlank { Catalog.get(e.optString("n"))?.id ?: e.optString("n") }
                    Exercise(id, Catalog.get(id)?.name ?: e.optString("n", id), e.optInt("s", 3), e.optString("r", "8–12"), e.optString("rest", "90 s"), e.optString("alt").ifBlank { null })
                }
                workouts[k] = Workout(k, x.optString("name", k), x.optString("focus"), x.optString("time"), ex)
            }
        }
        o.optJSONArray("tips")?.let { a -> for (i in 0 until a.length()) tips.add(a.getString(i)) }
    }

    fun workoutFor(d: LocalDate): Workout? {
        if (d.isBefore(start)) return null
        schedule[d]?.let { return workouts[it] }
        if (d.isBefore(from)) return null
        val js = d.dayOfWeek.value % 7 // 0 = niedziela
        val i = days.indexOf(js); if (i < 0 || rotation.isEmpty()) return null
        val mon = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val wk = Math.floorDiv(ChronoUnit.DAYS.between(from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), mon), 7L)
        val rot = rotation[Math.floorMod(wk, rotation.size.toLong()).toInt()]
        return workouts[rot.getOrNull(i) ?: return null]
    }

    fun next(after: LocalDate): Pair<LocalDate, Workout>? {
        var d = after
        repeat(21) { workoutFor(d)?.let { return d to it }; d = d.plusDays(1) }
        return null
    }

    companion object {
        @Volatile private var cached: Pair<String, GymPlan>? = null
        fun get(ctx: Context): GymPlan {
            val pr = Store(ctx).profile()
            val src = pr?.gym?.toString() ?: "{}"
            cached?.let { if (it.first == src) return it.second }
            return GymPlan(JSONObject(src), pr?.weight ?: 0.0).also { cached = src to it }
        }
    }
}

/* ---------- Szablony planów ---------- */
object GymTemplates {
    fun all(ctx: Context): JSONObject = JSONObject(ctx.assets.open("gym_templates.json").bufferedReader().use { it.readText() })
    /** Gotowy plan z szablonu, startujący od najbliższego poniedziałku (albo dziś, jeśli jest poniedziałek). */
    fun build(ctx: Context, id: String, key: List<String>): JSONObject {
        val root = all(ctx); val t = root.getJSONObject("templates").getJSONObject(id)
        val today = LocalDate.now()
        val from = if (today.dayOfWeek == DayOfWeek.MONDAY) today else today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        return JSONObject().put("template", id).put("start", today.toString()).put("from", from.toString())
            .put("days", t.getJSONArray("days")).put("rotation", t.getJSONArray("rotation")).put("workouts", t.getJSONObject("workouts"))
            .put("tips", root.optJSONArray("tips") ?: JSONArray()).put("key", JSONArray(key))
    }
    fun defaultKey(ctx: Context, id: String): List<String> {
        val w = all(ctx).getJSONObject("templates").getJSONObject(id).getJSONObject("workouts")
        val out = LinkedHashSet<String>()
        w.keys().forEach { k -> val a = w.getJSONObject(k).getJSONArray("ex"); for (i in 0 until a.length()) { val e = a.getJSONObject(i).optString("id"); if (Catalog.get(e)?.kind == "w") out.add(e) } }
        return out.take(5)
    }
}

/* ---------- Seria ---------- */
class SetE(val kg: Double?, val r: Int?) {
    fun json(): JSONObject = JSONObject().put("kg", kg ?: JSONObject.NULL).put("r", r ?: JSONObject.NULL)
    companion object {
        fun of(o: JSONObject) = SetE(if (o.has("kg") && !o.isNull("kg")) o.optDouble("kg") else null, if (o.has("r") && !o.isNull("r")) o.optInt("r") else null)
    }
}

/* ---------- Repozytorium: logika i synchronizacja ---------- */
object Repo {
    private val lock = Mutex()
    /** Ostatni błąd połączenia (pokazywany w aplikacji, żeby było wiadomo, co nie działa). */
    @Volatile var lastNetError: String? = null
    fun errText(e: Throwable): String = when (e) {
        is java.net.UnknownHostException -> "Brak internetu albo serwer nieosiągalny (DNS)"
        is java.net.SocketTimeoutException -> "Serwer nie odpowiada (timeout)"
        is javax.net.ssl.SSLException -> "Błąd bezpiecznego połączenia: " + (e.message ?: "")
        is Supa.AuthException -> "Sesja: " + (e.message ?: "")
        else -> e.javaClass.simpleName + ": " + (e.message ?: "")
    }.take(160)
    private inline fun <T> net(f: () -> T): T? = try { f().also { lastNetError = null } } catch (e: Exception) { lastNetError = errText(e); null }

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
        s.saveSession(Supa.login(email.trim().lowercase(), password))
        s.email = email.trim().lowercase()
    }

    suspend fun signup(ctx: Context, email: String, password: String, code: String, name: String) = withContext(Dispatchers.IO) {
        Supa.signup(email.trim().lowercase(), password, code.trim().uppercase(), name.trim())
        login(ctx, email, password)
    }

    /** Pobiera profil, brief (wspólny + własny) i synchronizuje siłownię. Zwraca komunikat błędu albo null. */
    suspend fun refresh(ctx: Context): String? = withContext(Dispatchers.IO) {
        lock.withLock {
            val s = Store(ctx)
            if (!s.loggedIn) return@withLock "Zaloguj się"
            try {
                syncGymLocked(s)
                val pa = JSONArray(withToken(s) { Supa.get(it, "profiles?select=*") })
                if (pa.length() > 0) s.profileJson = pa.getJSONObject(0).toString()
                val shared = JSONArray(withToken(s) { Supa.get(it, "brief_shared?select=day,data&order=day.desc&limit=1") })
                val own = JSONArray(withToken(s) { Supa.get(it, "brief_daily?select=day,data&order=day.desc&limit=1") })
                val merged = JSONObject()
                var day: String? = null
                if (shared.length() > 0) { val r = shared.getJSONObject(0); val d = r.getJSONObject("data"); d.keys().forEach { k -> merged.put(k, d.get(k)) }; day = r.getString("day") }
                if (own.length() > 0) { val r = own.getJSONObject(0); val d = r.getJSONObject("data"); d.keys().forEach { k -> merged.put(k, d.get(k)) }; day = r.getString("day") }
                // dane z profilu mają pierwszeństwo (np. własny egzamin)
                s.profile()?.let { p ->
                    if (p.has("exam") && p.exam?.optString("date")?.isNotBlank() == true) merged.put("exam", p.exam)
                    else if (!p.has("exam")) merged.remove("exam") else Unit
                }
                if (merged.length() > 0) { s.briefJson = merged.toString(); s.briefDay = day }
                uploadStatsLocked(ctx, s)
                s.lastSync = System.currentTimeMillis()
                s.lastError = null
                null
            } catch (e: Supa.AuthException) {
                if (e.message != "401") s.logout()
                s.lastError = e.message; e.message
            } catch (e: Exception) {
                lastNetError = errText(e)
                s.lastError = lastNetError; "Brak połączenia – pokazuję zapisane dane (" + lastNetError + ")"
            }
        }
    }

    /** Zapisuje zmiany profilu (lokalnie od razu, na serwerze w tle). */
    suspend fun saveProfile(ctx: Context, changes: JSONObject): String? = withContext(Dispatchers.IO) {
        val s = Store(ctx)
        val cur = s.profile()?.o ?: JSONObject()
        changes.keys().forEach { k -> cur.put(k, changes.get(k)) }
        s.profileJson = cur.toString()
        // egzamin od razu w briefie
        s.brief()?.let { b ->
            val p = Profile(cur)
            if (p.has("exam") && p.exam != null) b.put("exam", p.exam) else b.remove("exam")
            s.briefJson = b.toString()
        }
        try {
            val uid = s.userId ?: JSONArray(withToken(s) { Supa.get(it, "profiles?select=user_id") }).getJSONObject(0).getString("user_id").also { s.userId = it }
            withToken(s) { Supa.patch(it, "profiles", "user_id=eq.$uid", changes.put("updated_at", Instant.now().toString())) }
            null
        } catch (e: Exception) { "Nie udało się zapisać na serwerze – spróbuj później" }
    }

    suspend fun friends(ctx: Context): JSONArray? = withContext(Dispatchers.IO) {
        net { JSONArray(withToken(Store(ctx)) { Supa.rpc(it, "my_friends") }) }
    }

    /** Osoby w aplikacji ze statusem znajomości: friend / sent / received / none. */
    suspend fun people(ctx: Context): JSONArray? = withContext(Dispatchers.IO) {
        net { JSONArray(withToken(Store(ctx)) { Supa.rpc(it, "people") }) }
    }

    suspend fun inviteFriend(ctx: Context, code: String): Boolean = withContext(Dispatchers.IO) {
        net { JSONObject(withToken(Store(ctx)) { Supa.rpc(it, "invite_friend", JSONObject().put("code", code)) }).optBoolean("ok") } ?: false
    }

    suspend fun answerFriend(ctx: Context, code: String, accept: Boolean): Boolean = withContext(Dispatchers.IO) {
        net { JSONObject(withToken(Store(ctx)) { Supa.rpc(it, "answer_friend", JSONObject().put("code", code).put("accept", accept)) }).optBoolean("ok") } ?: false
    }

    suspend fun removeFriend(ctx: Context, code: String) = withContext(Dispatchers.IO) {
        runCatching { withToken(Store(ctx)) { Supa.rpc(it, "remove_friend", JSONObject().put("code", code)) } }
    }

    /** Wysyła zdjęcie profilowe i zapisuje jego adres w profilu. */
    suspend fun uploadAvatar(ctx: Context, jpg: ByteArray): String? = withContext(Dispatchers.IO) {
        val s = Store(ctx)
        try {
            val uid = s.userId ?: JSONArray(withToken(s) { Supa.get(it, "profiles?select=user_id") }).getJSONObject(0).getString("user_id").also { s.userId = it }
            withToken(s) { Supa.uploadAvatar(it, uid, jpg) }
            val url = "${Supa.URL}/storage/v1/object/public/avatars/$uid/avatar.jpg?v=${System.currentTimeMillis() / 1000}"
            saveProfile(ctx, JSONObject().put("avatar_url", url))
        } catch (e: Exception) { "Nie udało się wysłać zdjęcia — " + errText(e) }
    }

    /** Test połączenia do ustawień: token, odczyt profilu i Storage. */
    suspend fun diagnose(ctx: Context): String = withContext(Dispatchers.IO) {
        val s = Store(ctx); val out = StringBuilder()
        out.append("Konto: ").append(s.email ?: "–").append("\n")
        try { val t = token(s); out.append("Token: OK\n")
            val p = JSONArray(Supa.get(t, "profiles?select=name,friend_code"))
            out.append("Profil: ").append(if (p.length() > 0) "OK (" + p.getJSONObject(0).optString("name") + ")" else "brak wiersza").append("\n")
            out.append("Osoby w aplikacji: ").append(JSONArray(Supa.rpc(t, "people")).length()).append("\n")
        } catch (e: Exception) { out.append("BŁĄD: ").append(errText(e)).append("\n") }
        out.toString().trim()
    }

    suspend fun ranking(ctx: Context): JSONArray? = withContext(Dispatchers.IO) {
        net { JSONArray(withToken(Store(ctx)) { Supa.rpc(it, "gym_ranking") }) }
    }

    private fun uploadStatsLocked(ctx: Context, s: Store) {
        val uid = s.userId ?: return
        val st = GymStats.compute(ctx).summary()
        val str = st.toString()
        if (str != s.statsSent) {
            withToken(s) { Supa.patch(it, "profiles", "user_id=eq.$uid", JSONObject().put("stats", st)) }
            s.statsSent = str
        }
        val pub = GymStats.publicProfile(ctx)
        val ps = pub.toString()
        if (ps != s.profileSent) {
            withToken(s) { Supa.patch(it, "profiles", "user_id=eq.$uid", JSONObject().put("public_profile", pub)) }
            s.profileSent = ps
        }
    }

    /* ---------- profile znajomych, aktywność, reakcje ---------- */
    suspend fun friendProfile(ctx: Context, code: String): JSONObject? = withContext(Dispatchers.IO) {
        net { withToken(Store(ctx)) { Supa.rpc(it, "friend_profile", JSONObject().put("code", code)) }.let { t -> if (t.isBlank() || t == "null") null else JSONObject(t) } }
    }

    suspend fun feed(ctx: Context): JSONArray? = withContext(Dispatchers.IO) {
        net { JSONArray(withToken(Store(ctx)) { Supa.rpc(it, "feed", JSONObject().put("lim", 40)) }) }
    }

    suspend fun react(ctx: Context, id: Long): Boolean? = withContext(Dispatchers.IO) {
        net { JSONObject(withToken(Store(ctx)) { Supa.rpc(it, "react", JSONObject().put("activity", id)) }).optBoolean("on") }
    }

    suspend fun myReactions(ctx: Context, since: String): JSONArray? = withContext(Dispatchers.IO) {
        net { JSONArray(withToken(Store(ctx)) { Supa.rpc(it, "my_reactions", JSONObject().put("since", since)) }) }
    }

    /** Wpis do aktywności znajomych po zakończonym treningu (jeden na dzień, nadpisywany). */
    suspend fun postActivity(ctx: Context, day: LocalDate, data: JSONObject) = withContext(Dispatchers.IO) {
        net { withToken(Store(ctx)) { Supa.upsert(it, "activity", "user_id,day,kind", JSONArray().put(JSONObject().put("day", day.toString()).put("kind", "workout").put("data", data).put("ts", Instant.now().toString()))) } }
    }

    /* ---------- hasło ---------- */
    suspend fun newRecoveryCode(ctx: Context): Pair<String?, String?> = withContext(Dispatchers.IO) {
        try { withToken(Store(ctx)) { t -> Supa.fn("recover", JSONObject().put("action", "new"), t) }.optString("code").takeIf { it.isNotBlank() } to null }
        catch (e: Exception) { null to errText(e) }
    }

    suspend fun hasRecoveryCode(ctx: Context): Boolean? = withContext(Dispatchers.IO) {
        net { withToken(Store(ctx)) { Supa.rpc(it, "has_recovery_code") }.trim() == "true" }
    }

    /** Ustawia nowe hasło kodem odzyskiwania (bez logowania). Zwraca błąd albo null. */
    suspend fun resetPassword(email: String, code: String, password: String): String? = withContext(Dispatchers.IO) {
        try { Supa.fn("recover", JSONObject().put("action", "reset").put("email", email.trim().lowercase()).put("code", code).put("password", password)); null }
        catch (e: Exception) { e.message ?: "Nie udało się" }
    }

    suspend fun changePassword(ctx: Context, password: String): String? = withContext(Dispatchers.IO) {
        try { withToken(Store(ctx)) { Supa.changePassword(it, password) }; null } catch (e: Exception) { if (e is Supa.AuthException) "Zaloguj się ponownie" else e.message ?: "Nie udało się" }
    }

    suspend fun syncGym(ctx: Context) = withContext(Dispatchers.IO) {
        lock.withLock { runCatching { syncGymLocked(Store(ctx)); uploadStatsLocked(ctx, Store(ctx)) } }
    }

    private fun syncGymLocked(s: Store) {
        if (!s.loggedIn) return
        val log = s.gymLog()
        val up = JSONArray()
        val pushed = HashMap<String, String>()
        log.keys().forEach { k ->
            val e = log.getJSONObject(k); if (!e.optBoolean("dirty")) return@forEach
            pushed[k] = e.toString()
            val (day, ex) = k.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            up.put(JSONObject().put("day", day).put("ex", ex).put("data", e.optJSONObject("d") ?: JSONObject())
                .put("deleted", e.optBoolean("del")).put("updated_at", Instant.now().toString()))
        }
        if (up.length() > 0) withToken(s) { Supa.upsert(it, "gym_log", "user_id,day,ex", up) }
        val arr = JSONArray(withToken(s) { Supa.get(it, "gym_log?select=day,ex,data&deleted=eq.false&order=day.asc&limit=10000") })
        val fresh = JSONObject()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            fresh.put(r.getString("day") + "|" + r.getString("ex"), JSONObject().put("d", r.optJSONObject("data") ?: JSONObject()))
        }
        // zmiany zrobione w trakcie synchronizacji zostają
        val now = s.gymLog()
        now.keys().forEach { k -> val e = now.getJSONObject(k); if (e.optBoolean("dirty") && pushed[k] != e.toString()) { if (e.optBoolean("del")) fresh.put(k, e) else fresh.put(k, e) } }
        s.saveGymLog(fresh)
    }

    /* --- dziennik siłowni: zapis lokalny natychmiast, synchronizacja w tle --- */
    private fun key(day: LocalDate, ex: String) = "$day|$ex"

    private fun data(ctx: Context, day: LocalDate, ex: String): JSONObject? {
        val e = Store(ctx).gymLog().optJSONObject(key(day, ex)) ?: return null
        return if (e.optBoolean("del")) null else e.optJSONObject("d") ?: JSONObject()
    }

    private fun put(ctx: Context, day: LocalDate, ex: String, d: JSONObject?) {
        val s = Store(ctx); val log = s.gymLog()
        log.put(key(day, ex), JSONObject().put("d", d ?: JSONObject()).put("del", d == null).put("dirty", true))
        s.saveGymLog(log)
    }

    fun isDone(ctx: Context, day: LocalDate): Boolean = data(ctx, day, "_done") != null
    fun setDone(ctx: Context, day: LocalDate, done: Boolean) =
        put(ctx, day, "_done", if (done) JSONObject().put("w", GymPlan.get(ctx).workoutFor(day)?.id ?: "") else null)

    fun doneDays(ctx: Context): Set<LocalDate> {
        val log = Store(ctx).gymLog(); val out = HashSet<LocalDate>()
        log.keys().forEach { k -> if (k.endsWith("|_done") && !log.getJSONObject(k).optBoolean("del")) runCatching { out.add(LocalDate.parse(k.substringBefore("|"))) } }
        return out
    }

    fun sets(ctx: Context, day: LocalDate, ex: String): List<SetE> =
        data(ctx, day, ex)?.optJSONArray("sets")?.let { a -> (0 until a.length()).map { SetE.of(a.getJSONObject(it)) } } ?: emptyList()

    fun setSets(ctx: Context, day: LocalDate, ex: String, list: List<SetE>) =
        put(ctx, day, ex, if (list.isEmpty()) null else JSONObject().put("sets", JSONArray(list.map { it.json() })))

    /** Ćwiczenia dodane poza planem w danym dniu. */
    fun extras(ctx: Context, day: LocalDate): List<String> =
        data(ctx, day, "_extra")?.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
    fun setExtras(ctx: Context, day: LocalDate, ids: List<String>) =
        put(ctx, day, "_extra", if (ids.isEmpty()) null else JSONObject().put("ids", JSONArray(ids)))

    /** Ćwiczenia z planu usunięte na dany dzień. */
    fun hidden(ctx: Context, day: LocalDate): List<String> =
        data(ctx, day, "_hide")?.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
    fun setHidden(ctx: Context, day: LocalDate, ids: List<String>) =
        put(ctx, day, "_hide", if (ids.isEmpty()) null else JSONObject().put("ids", JSONArray(ids)))

    /** Ćwiczenia, które mają zapisane serie danego dnia. */
    fun loggedOn(ctx: Context, day: LocalDate): List<String> =
        Store(ctx).gymLog().keys().asSequence().filter { it.startsWith("$day|") }.map { it.substringAfter('|') }
            .filter { !it.startsWith("_") && sets(ctx, day, it).isNotEmpty() }.toList()

    fun addToDay(ctx: Context, day: LocalDate, id: String) {
        if (id in hidden(ctx, day)) setHidden(ctx, day, hidden(ctx, day) - id)
        if (GymPlan.get(ctx).workoutFor(day)?.ex?.any { it.id == id } != true) setExtras(ctx, day, (extras(ctx, day) + id).distinct())
    }

    /** Usuwa ćwiczenia z treningu danego dnia (razem z zapisanymi seriami). */
    fun removeFromDay(ctx: Context, day: LocalDate, ids: Collection<String>) {
        if (ids.isEmpty()) return
        setExtras(ctx, day, extras(ctx, day).filter { it !in ids })
        setHidden(ctx, day, (hidden(ctx, day) + ids).distinct())
        ids.forEach { if (sets(ctx, day, it).isNotEmpty()) setSets(ctx, day, it, emptyList()) }
    }

    /** Przenosi zaplanowany trening na inny dzień (jeśli tam też jest trening — zamienia je miejscami). */
    suspend fun moveWorkout(ctx: Context, from: LocalDate, to: LocalDate): String? {
        val plan = GymPlan.get(ctx)
        val wFrom = plan.workoutFor(from) ?: return "Tego dnia nie ma treningu do przeniesienia"
        val wTo = plan.workoutFor(to)
        val gym = JSONObject((Store(ctx).profile()?.gym ?: JSONObject()).toString())
        val sch = when (val x = gym.opt("schedule")) {
            is JSONObject -> x
            is JSONArray -> JSONObject().also { o -> for (i in 0 until x.length()) x.optJSONObject(i)?.let { e -> o.put(e.optString("date"), e.optString("w")) } }
            else -> JSONObject()
        }
        sch.put(from.toString(), wTo?.id ?: ""); sch.put(to.toString(), wFrom.id)
        if (from.isBefore(plan.start)) gym.put("start", from.toString())
        gym.put("schedule", sch)
        // dodatki i usunięcia jadą razem z treningiem
        val exF = extras(ctx, from); val exT = extras(ctx, to); val hF = hidden(ctx, from); val hT = hidden(ctx, to)
        setExtras(ctx, to, exF); setExtras(ctx, from, exT); setHidden(ctx, to, hF); setHidden(ctx, from, hT)
        return saveProfile(ctx, JSONObject().put("gym", gym))
    }

    /** Ostatnie serie przed danym dniem (do podpowiedzi „Ostatnio”). */
    fun lastBefore(ctx: Context, day: LocalDate, ex: String): Pair<LocalDate, List<SetE>>? {
        val log = Store(ctx).gymLog(); var best: Pair<LocalDate, List<SetE>>? = null
        log.keys().forEach { k ->
            if (!k.endsWith("|$ex")) return@forEach
            val d = runCatching { LocalDate.parse(k.substringBefore("|")) }.getOrNull() ?: return@forEach
            val e = log.getJSONObject(k); if (e.optBoolean("del") || !d.isBefore(day)) return@forEach
            val a = e.optJSONObject("d")?.optJSONArray("sets") ?: return@forEach
            if (best == null || d.isAfter(best!!.first)) best = d to (0 until a.length()).map { SetE.of(a.getJSONObject(it)) }
        }
        return best
    }

    /** Cała historia: ćwiczenie -> lista (dzień, serie) od najstarszego. */
    fun history(ctx: Context): Map<String, List<Pair<LocalDate, List<SetE>>>> {
        val log = Store(ctx).gymLog(); val out = HashMap<String, ArrayList<Pair<LocalDate, List<SetE>>>>()
        log.keys().forEach { k ->
            val ex = k.substringAfter("|"); if (ex.startsWith("_")) return@forEach
            val e = log.getJSONObject(k); if (e.optBoolean("del")) return@forEach
            val d = runCatching { LocalDate.parse(k.substringBefore("|")) }.getOrNull() ?: return@forEach
            val a = e.optJSONObject("d")?.optJSONArray("sets") ?: return@forEach
            val list = (0 until a.length()).map { SetE.of(a.getJSONObject(it)) }.filter { it.kg != null || it.r != null }
            if (list.isNotEmpty()) out.getOrPut(ex) { ArrayList() }.add(d to list)
        }
        return out.mapValues { it.value.sortedBy { p -> p.first } }
    }

    fun weights(ctx: Context): List<Pair<LocalDate, Double>> {
        val log = Store(ctx).gymLog(); val out = ArrayList<Pair<LocalDate, Double>>()
        log.keys().forEach { k ->
            if (!k.endsWith("|_weight")) return@forEach
            val e = log.getJSONObject(k); if (e.optBoolean("del")) return@forEach
            val v = e.optJSONObject("d")?.optDouble("kg") ?: return@forEach
            if (!v.isNaN()) runCatching { out.add(LocalDate.parse(k.substringBefore("|")) to v) }
        }
        return out.sortedBy { it.first }
    }

    fun setWeight(ctx: Context, day: LocalDate, v: Double) = put(ctx, day, "_weight", JSONObject().put("kg", v))

    fun bodyWeight(ctx: Context): Double = weights(ctx).lastOrNull()?.second ?: Store(ctx).profile()?.weight ?: 70.0
}
