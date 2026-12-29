package pl.kacper.brief

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Duration
import java.util.concurrent.TimeUnit

/* ===================== POWIADOMIENIA ===================== */
object Notif {
    const val UPD = "updates"; const val SOC = "social"; const val REM = "reminders"

    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(UPD, "Aktualizacje aplikacji", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(SOC, "Znajomi i ranking", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(REM, "Przypomnienia o treningu", NotificationManager.IMPORTANCE_HIGH))
    }

    fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** tab: 6 = Siłownia → Znajomi, 7 = Siłownia → Trening, inne = Start. */
    fun post(ctx: Context, id: Int, channel: String, title: String, text: String, tab: Int) {
        if (!allowed(ctx)) return
        channels(ctx)
        val i = Intent(ctx, MainActivity::class.java).putExtra("tab", tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_notif).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

/** Co pół godziny: nowa wersja, zaproszenia, aktywność i reakcje znajomych, zmiany w rankingu. */
class SocialWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val s = Store(ctx)
        val st = s.notifState
        // aktualizacja aplikacji
        Updates.check(ctx)?.let { (ver, _) ->
            if (st.optString("updNotified") != ver) {
                Notif.post(ctx, 1001, Notif.UPD, "Nowa wersja Porannego Briefu ($ver)", "Dotknij, żeby pobrać i zainstalować — dane zostają.", 1)
                st.put("updNotified", ver)
            }
        }
        if (s.loggedIn) {
            val first = !st.optBoolean("init")
            // zaproszenia
            Repo.people(ctx)?.let { a ->
                val seen = st.optJSONArray("inv")?.let { x -> (0 until x.length()).map { x.getString(it) }.toSet() } ?: emptySet()
                val now = (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("status") == "received" }
                if (!first) now.filter { it.optString("friend_code") !in seen }.forEach {
                    Notif.post(ctx, 2000 + (it.optString("friend_code").hashCode() and 0xfff), Notif.SOC, "🤝 " + it.optString("name") + " zaprasza Cię do znajomych", "Dotknij, żeby potwierdzić.", 6)
                }
                st.put("inv", JSONArray(now.map { it.optString("friend_code") }))
            }
            // aktywność znajomych
            Repo.feed(ctx)?.let { a ->
                val last = st.optLong("feedId", 0)
                var mx = last
                for (i in a.length() - 1 downTo 0) {
                    val o = a.getJSONObject(i); val id = o.optLong("id"); if (id > mx) mx = id
                    if (!first && id > last && !o.optBoolean("mine")) {
                        val d = o.optJSONObject("data") ?: JSONObject()
                        val prs = d.optJSONArray("prs")?.length() ?: 0
                        Notif.post(ctx, 3000 + (id % 1000).toInt(), Notif.SOC, "💪 " + o.optString("name") + " skończył trening: " + d.optString("name", "trening"),
                            listOfNotNull(d.optInt("sets").takeIf { it > 0 }?.let { "$it serii" }, if (prs > 0) "$prs " + (if (prs == 1) "rekord 🏆" else "rekordy 🏆") else null).joinToString(" · ").ifBlank { "Dotknij, żeby dać 💪" }, 6)
                    }
                }
                st.put("feedId", mx)
            }
            // reakcje na moje treningi
            val since = st.optString("reactSince").ifBlank { Instant.now().toString() }
            Repo.myReactions(ctx, since)?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    if (!first) Notif.post(ctx, 4000 + i, Notif.SOC, o.optString("name") + " daje 💪", "za Twój trening: " + o.optString("title").ifBlank { "trening" }, 6)
                }
                if (a.length() > 0) st.put("reactSince", a.getJSONObject(a.length() - 1).optString("created_at")) else st.put("reactSince", since)
            }
            // ranking: kto mnie wyprzedził
            Repo.ranking(ctx)?.let { a ->
                val rows = (0 until a.length()).map { a.getJSONObject(it) }
                val myPos = rows.indexOfFirst { it.optBoolean("me") }
                if (myPos >= 0) {
                    val prevAbove = st.optJSONArray("above")?.let { x -> (0 until x.length()).map { x.getString(it) }.toSet() }
                    val above = rows.take(myPos).map { it.optString("friend_code") }
                    if (!first && prevAbove != null) rows.take(myPos).filter { it.optString("friend_code") !in prevAbove }.forEach {
                        Notif.post(ctx, 5000 + (it.optString("friend_code").hashCode() and 0xfff), Notif.SOC, "📉 " + it.optString("name") + " wyprzedził Cię w rankingu",
                            "Jesteś teraz na ${myPos + 1}. miejscu. Czas na trening?", 6)
                    }
                    st.put("above", JSONArray(above))
                }
            }
            st.put("init", true)
        }
        s.notifState = st
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val req = PeriodicWorkRequestBuilder<SocialWorker>(30, TimeUnit.MINUTES).setConstraints(net).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("brief-social", ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}

/** Przypomnienie o treningu o wybranej godzinie w dni treningowe. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext; val s = Store(ctx)
        if (s.remindOn) {
            val today = LocalDate.now()
            val (w, ids) = todayIds(ctx, today)
            if ((w != null || ids.isNotEmpty()) && !Repo.isDone(ctx, today))
                Notif.post(ctx, 6001, Notif.REM, "🏋 Dziś: " + (w?.name ?: "trening"), "${ids.size} ćwiczeń" + (w?.focus?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "") + ". Do dzieła!", 7)
            schedule(ctx)
        }
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            val s = Store(ctx); val wm = WorkManager.getInstance(ctx)
            if (!s.remindOn) { wm.cancelUniqueWork("brief-remind"); return }
            val now = LocalDateTime.now()
            var at = now.toLocalDate().atStartOfDay().plusMinutes(s.remindMin.toLong())
            if (!at.isAfter(now.plusMinutes(1))) at = at.plusDays(1)
            val req = OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(Duration.between(now, at).toMillis(), TimeUnit.MILLISECONDS).build()
            wm.enqueueUniqueWork("brief-remind", ExistingWorkPolicy.REPLACE, req)
        }
    }
}

/* ===================== AKTUALIZACJE W APLIKACJI ===================== */
object Updater {
    val progress = mutableFloatStateOf(-1f)          // -1 = nic, 0..1 = pobieranie
    val error = mutableStateOf<String?>(null)

    fun canInstall(ctx: Context) = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Pobiera APK do pamięci aplikacji i otwiera systemowe okno instalacji. */
    suspend fun downloadAndInstall(ctx: Context, url: String) {
        error.value = null; progress.floatValue = 0f
        val f = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(ctx.cacheDir, "apk").apply { mkdirs() }
                val out = File(dir, "PorannyBrief.apk")
                Supa.http.newBuilder().readTimeout(60, TimeUnit.SECONDS).build().newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
                    val body = r.body ?: throw java.io.IOException("Pusta odpowiedź")
                    val total = body.contentLength().takeIf { it > 0 } ?: 12_000_000L
                    out.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024); var read = 0L
                        body.byteStream().use { ins -> while (true) { val n = ins.read(buf); if (n < 0) break; os.write(buf, 0, n); read += n; progress.floatValue = (read.toFloat() / total).coerceIn(0f, 0.99f) } }
                    }
                }
                out
            }.onFailure { error.value = "Nie udało się pobrać: " + (it.message ?: it.javaClass.simpleName) }.getOrNull()
        }
        progress.floatValue = -1f
        if (f == null) return
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { error.value = "Nie udało się otworzyć instalacji: " + it.message }
    }
}
