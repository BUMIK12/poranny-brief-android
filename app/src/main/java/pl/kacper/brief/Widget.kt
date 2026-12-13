package pl.kacper.brief

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.ExistingWorkPolicy
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.TimeUnit

private val WINE = Color(0xFF7A1D36)
private val INK = Color(0xFF2A1A1F)
private val SOFT = Color(0xFF6E5A5F)
private val UP = Color(0xFF2E8B57)
private val DOWN = Color(0xFFB33A4A)
private val CREAM = Color(0xFFFBF5F2)
private val PL = Locale("pl", "PL")

class BriefWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = Store(context)
        val brief = s.brief()
        val plan = runCatching { GymPlan.get(context) }.getOrNull()
        val today = LocalDate.now()
        val w = plan?.workoutFor(today)
        val done = Repo.isDone(context, today)
        val next = if (w == null) plan?.next(today.plusDays(1)) else null
        val logged = s.loggedIn
        provideContent { Content(brief, today, w, done, next, logged) }
    }

    @Composable
    private fun Content(b: JSONObject?, today: LocalDate, w: Workout?, done: Boolean, next: Pair<LocalDate, Workout>?, logged: Boolean) {
        val t = { c: Color, size: Int, bold: Boolean -> TextStyle(color = ColorProvider(c), fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal) }
        Column(
            modifier = GlanceModifier.fillMaxSize().background(CREAM).cornerRadius(22.dp).padding(14.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            val date = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PL)).replaceFirstChar { it.uppercase() }
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(date, style = t(WINE, 13, true), modifier = GlanceModifier.defaultWeight())
                val wx = b?.optJSONObject("weather")
                if (wx != null && wx.has("temp")) Text(wx.opt("temp").toString() + "° " + wx.optString("desc"), style = t(INK, 12, false), maxLines = 1)
            }
            if (!logged) {
                Spacer(GlanceModifier.height(8.dp))
                Text("Otwórz aplikację i zaloguj się", style = t(INK, 14, true))
                return@Column
            }
            Spacer(GlanceModifier.height(6.dp))
            // krypto
            val mk = b?.optJSONArray("markets")
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                for (sym in listOf("ETH", "BTC")) {
                    var m: JSONObject? = null
                    if (mk != null) for (i in 0 until mk.length()) { val x = mk.getJSONObject(i); if (x.optString("sym") == sym) m = x }
                    if (m != null) {
                        Text(sym + " " + m.optString("price") + " ", style = t(INK, 13, true), maxLines = 1)
                        if (!m.isNull("chg") && m.has("chg")) {
                            val c = m.optDouble("chg")
                            Text(fmtPct(c) + "   ", style = t(if (c >= 0) UP else DOWN, 12, true), maxLines = 1)
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            // siłownia
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    if (w != null) {
                        Text((if (done) "✓ Trening zrobiony" else "Dziś trening"), style = t(SOFT, 11, false))
                        Text(w.name, style = t(INK, 15, true), maxLines = 1)
                    } else {
                        Text("Dziś odpoczynek", style = t(SOFT, 11, false))
                        if (next != null) Text("Następny: " + next.first.format(DateTimeFormatter.ofPattern("EEE d.MM", PL)) + " · " + next.second.name, style = t(INK, 13, true), maxLines = 1)
                    }
                }
                if (w != null) {
                    Button(
                        text = if (done) "Cofnij" else "Zrobione",
                        onClick = actionRunCallback<ToggleDoneAction>(),
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = ColorProvider(if (done) Color(0xFFDDEFE4) else WINE),
                            contentColor = ColorProvider(if (done) UP else Color.White)
                        )
                    )
                }
            }
            // odcinek dnia
            val ep = b?.optJSONObject("episode")
            if (ep != null && ep.optString("title").isNotBlank() && ep.optString("date") == today.toString()) {
                Spacer(GlanceModifier.height(8.dp))
                Text("Odcinek · TikTok " + ep.optString("tiktok") + " · YT " + ep.optString("youtube"), style = t(SOFT, 11, false), maxLines = 1)
                Text(ep.optString("title"), style = t(INK, 13, true), maxLines = 2)
            }
            // egzamin
            val ex = b?.optJSONObject("exam")
            if (ex != null && ex.optString("date").isNotBlank()) {
                val days = runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(ex.getString("date"))) }.getOrNull()
                if (days != null && days >= 0) {
                    Spacer(GlanceModifier.height(6.dp))
                    Text("Egzamin INF.03 za $days dni", style = t(WINE, 12, true))
                }
            }
        }
    }
}

fun fmtPct(c: Double): String {
    val sign = if (c > 0) "+" else if (c < 0) "−" else ""
    return sign + String.format(PL, "%.1f", kotlin.math.abs(c)) + "%"
}

class ToggleDoneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val today = LocalDate.now()
        Repo.setDone(context, today, !Repo.isDone(context, today))
        BriefWidget().updateAll(context)
        Repo.syncGym(context)
        BriefWidget().updateAll(context)
    }
}

class BriefWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BriefWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
        RefreshWorker.now(context)
    }
}

class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Repo.refresh(applicationContext)
        BriefWidget().updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(2, TimeUnit.HOURS).setConstraints(net).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("brief-refresh", ExistingPeriodicWorkPolicy.KEEP, req)
        }
        fun now(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(net).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork("brief-refresh-now", ExistingWorkPolicy.REPLACE, req)
        }
    }
}
