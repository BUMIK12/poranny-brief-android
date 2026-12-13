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
import androidx.glance.ImageProvider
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

private val PL = Locale("pl", "PL")

private class WPal(val dark: Boolean) {
    val wine = if (dark) Color(0xFFE88AA4) else Color(0xFF7A1D36)
    val ink = if (dark) Color(0xFFF5E9EC) else Color(0xFF2A1A1F)
    val soft = if (dark) Color(0xFFCDB8BE) else Color(0xFF6E5A5F)
    val up = if (dark) Color(0xFF62C990) else Color(0xFF2E8B57)
    val down = if (dark) Color(0xFFF08090) else Color(0xFFB33A4A)
    val bg = if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
    val chip = if (dark) R.drawable.widget_chip_dark else R.drawable.widget_chip_light
}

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
        val wx = Weather.cached(context)
        val sysDark = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = when (s.theme) { "dark" -> true; "light" -> false; else -> sysDark }
        provideContent { Content(WPal(dark), brief, wx, today, w, done, next, logged) }
    }

    @Composable
    private fun Content(p: WPal, b: JSONObject?, wx: LiveWx?, today: LocalDate, w: Workout?, done: Boolean, next: Pair<LocalDate, Workout>?, logged: Boolean) {
        val t = { c: Color, size: Int, bold: Boolean -> TextStyle(color = ColorProvider(c), fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal) }
        Column(
            modifier = GlanceModifier.fillMaxSize().background(ImageProvider(p.bg)).cornerRadius(24.dp).padding(14.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            val date = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PL)).replaceFirstChar { it.uppercase() }
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("PORANNY BRIEF", style = t(p.soft, 9, true))
                    Text(date, style = t(p.wine, 14, true), maxLines = 1)
                }
                if (wx != null) {
                    Text(Weather.emoji(wx.code) + " " + fmtT(wx.temp) + "°", style = t(p.ink, 20, true))
                } else {
                    val bw = b?.optJSONObject("weather")
                    if (bw != null && bw.has("temp")) Text(bw.opt("temp").toString() + "°", style = t(p.ink, 20, true))
                }
            }
            if (wx != null) Text(Weather.desc(wx.code) + " · odczuwalna " + fmtT(wx.feels) + "°" + (wx.todayMax?.let { " · max " + fmtT(it) + "°" } ?: ""), style = t(p.soft, 11, false), maxLines = 1)
            if (!logged) {
                Spacer(GlanceModifier.height(8.dp))
                Text("Otwórz aplikację i zaloguj się", style = t(p.ink, 14, true))
                return@Column
            }
            Spacer(GlanceModifier.height(8.dp))
            // krypto
            val mk = b?.optJSONArray("markets")
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                for ((i, sym) in listOf("ETH", "BTC").withIndex()) {
                    var m: JSONObject? = null
                    if (mk != null) for (j in 0 until mk.length()) { val x = mk.getJSONObject(j); if (x.optString("sym") == sym) m = x }
                    if (m != null) {
                        if (i > 0) Spacer(GlanceModifier.width(6.dp))
                        Column(modifier = GlanceModifier.defaultWeight().background(ImageProvider(p.chip)).cornerRadius(14.dp).padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(sym, style = t(p.soft, 10, true))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(m.optString("price") + " ", style = t(p.ink, 13, true), maxLines = 1)
                                if (m.has("chg") && !m.isNull("chg")) {
                                    val c = m.optDouble("chg")
                                    Text(fmtPct(c), style = t(if (c >= 0) p.up else p.down, 11, true), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            // siłownia
            Row(modifier = GlanceModifier.fillMaxWidth().background(ImageProvider(p.chip)).cornerRadius(14.dp).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    if (w != null) {
                        Text((if (done) "✓ Trening zrobiony" else "Dziś trening"), style = t(if (done) p.up else p.soft, 10, true))
                        Text(w.name, style = t(p.ink, 14, true), maxLines = 1)
                    } else {
                        Text("Dziś odpoczynek", style = t(p.soft, 10, true))
                        if (next != null) Text("Następny: " + next.first.format(DateTimeFormatter.ofPattern("EEE d.MM", PL)) + " · " + next.second.name, style = t(p.ink, 13, true), maxLines = 1)
                    }
                }
                if (w != null) {
                    Button(
                        text = if (done) "Cofnij" else "Zrobione",
                        onClick = actionRunCallback<ToggleDoneAction>(),
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = ColorProvider(if (done) Color(0x332E8B57) else Color(0xFF8E2443)),
                            contentColor = ColorProvider(if (done) p.up else Color.White)
                        )
                    )
                }
            }
            // odcinek dnia
            val ep = b?.optJSONObject("episode")
            if (ep != null && ep.optString("title").isNotBlank() && ep.optString("date") == today.toString()) {
                Spacer(GlanceModifier.height(6.dp))
                Text("Odcinek · TikTok " + ep.optString("tiktok") + " · YT " + ep.optString("youtube"), style = t(p.soft, 10, true), maxLines = 1)
                Text(ep.optString("title"), style = t(p.ink, 13, true), maxLines = 2)
            }
            // egzamin
            val ex = b?.optJSONObject("exam")
            if (ex != null && ex.optString("date").isNotBlank()) {
                val days = runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(ex.getString("date"))) }.getOrNull()
                if (days != null && days >= 0) {
                    Spacer(GlanceModifier.height(4.dp))
                    Text("Egzamin INF.03 za $days dni", style = t(p.wine, 12, true))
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
        Weather.refresh(applicationContext, 20)
        Repo.refresh(applicationContext)
        BriefWidget().updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(1, TimeUnit.HOURS).setConstraints(net).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("brief-refresh", ExistingPeriodicWorkPolicy.UPDATE, req)
        }
        fun now(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(net).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork("brief-refresh-now", ExistingWorkPolicy.REPLACE, req)
        }
    }
}
