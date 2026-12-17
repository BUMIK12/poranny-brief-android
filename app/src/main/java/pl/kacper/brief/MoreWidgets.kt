package pl.kacper.brief

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PLW = Locale("pl", "PL")
val CAT_KEY = ActionParameters.Key<String>("cat")
val TAB_KEY = ActionParameters.Key<Int>("tab")

object Widgets {
    suspend fun updateAll(ctx: Context) {
        runCatching { BriefWidget().updateAll(ctx) }
        runCatching { ExpenseWidget().updateAll(ctx) }
        runCatching { ExamWidget().updateAll(ctx) }
        runCatching { SocialWidget().updateAll(ctx) }
    }
    fun dark(ctx: Context): Boolean {
        val sys = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        return when (Store(ctx).theme) { "dark" -> true; "light" -> false; else -> sys }
    }
}

private fun ts(c: Color, size: Int, bold: Boolean = false, align: TextAlign = TextAlign.Start) =
    TextStyle(color = ColorProvider(c), fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align)

private class WP(dark: Boolean) {
    val ink = if (dark) Color(0xFFF5E9EC) else Color(0xFF2A1A1F)
    val soft = if (dark) Color(0xFFCDB8BE) else Color(0xFF6E5A5F)
    val wine = if (dark) Color(0xFFE88AA4) else Color(0xFF7A1D36)
    val bg = if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
    val chip = if (dark) R.drawable.widget_chip_dark else R.drawable.widget_chip_light
}

/* ===================== Widżet: szybki wydatek ===================== */
class ExpenseWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val p = WP(Widgets.dark(context))
        val all = Exp.all(context).filter { it.currency == "PLN" }
        val today = LocalDate.now(); val ym = YearMonth.from(today)
        val month = all.filter { YearMonth.from(it.date) == ym }.sumOf { it.amount }
        val day = all.filter { it.date == today }.sumOf { it.amount }
        val last = all.firstOrNull()
        provideContent {
            Column(GlanceModifier.fillMaxSize().background(ImageProvider(p.bg)).cornerRadius(24.dp).padding(12.dp)) {
                Row(GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>(actionParametersOf(TAB_KEY to 3))), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        Text("WYDATKI · " + ym.format(DateTimeFormatter.ofPattern("LLLL", PLW)).uppercase(PLW), style = ts(p.soft, 10, true))
                        Text(zl0(month), style = ts(p.ink, 22, true), maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("DZIŚ", style = ts(p.soft, 10, true))
                        Text(zl(day), style = ts(p.wine, 14, true), maxLines = 1)
                    }
                }
                Spacer(GlanceModifier.height(8.dp))
                Row(
                    GlanceModifier.fillMaxWidth().background(Color(0xFF8E2443)).cornerRadius(16.dp).padding(vertical = 10.dp)
                        .clickable(actionStartActivity<QuickExpenseActivity>()),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically
                ) { Text("＋  Dodaj wydatek", style = ts(Color.White, 15, true)) }
                Spacer(GlanceModifier.height(6.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    listOf("Jedzenie i zakupy", "Na mieście", "Transport i paliwo", "Gry i aplikacje").forEachIndexed { i, c ->
                        if (i > 0) Spacer(GlanceModifier.width(5.dp))
                        Column(
                            GlanceModifier.defaultWeight().background(ImageProvider(p.chip)).cornerRadius(12.dp).padding(vertical = 6.dp)
                                .clickable(actionStartActivity<QuickExpenseActivity>(actionParametersOf(CAT_KEY to c))),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(Cats.emoji(c), style = ts(p.ink, 16, align = TextAlign.Center))
                            Text(Cats.short[c] ?: c, style = ts(p.soft, 10, align = TextAlign.Center), maxLines = 1)
                        }
                    }
                }
                if (last != null) {
                    Spacer(GlanceModifier.height(6.dp))
                    Text("Ostatnio: " + last.merchant + " · " + zl(last.amount), style = ts(p.soft, 11), maxLines = 1)
                }
            }
        }
    }
}

/* ===================== Widżet: egzamin ===================== */
class ExamWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val b = Store(context).brief()
        val date = ExamT.date(b)
        val days = ExamT.daysLeft(date)
        val th = ExamT.threat(ExamT.msLeft(date) / 86_400_000.0)
        provideContent {
            Column(
                GlanceModifier.fillMaxSize().background(th.main).cornerRadius(24.dp).padding(12.dp)
                    .clickable(actionStartActivity<MainActivity>(actionParametersOf(TAB_KEY to 5))),
                horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("EGZAMIN " + ExamT.name(b).uppercase(PLW), style = ts(Color(0xDDFFFFFF), 10, true, TextAlign.Center))
                Text(if (days >= 0) "$days" else "✓", style = ts(Color.White, 46, true, TextAlign.Center))
                Text(if (days == 1L) "dzień do egzaminu" else "dni do egzaminu", style = ts(Color(0xE6FFFFFF), 12, false, TextAlign.Center))
                Spacer(GlanceModifier.height(4.dp))
                Text(th.label, style = ts(Color.White, 11, true, TextAlign.Center), maxLines = 2)
            }
        }
    }
}

/* ===================== Widżet: wyniki TikTok i YouTube ===================== */
class SocialWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val p = WP(Widgets.dark(context))
        val so = Store(context).brief()?.optJSONObject("social")
        val tot = so?.optJSONObject("total"); val wk = so?.optJSONObject("week")
        provideContent {
            Column(
                GlanceModifier.fillMaxSize().background(ImageProvider(p.bg)).cornerRadius(24.dp).padding(12.dp)
                    .clickable(actionStartActivity<MainActivity>(actionParametersOf(TAB_KEY to 4)))
            ) {
                Text("TIKTOK I YOUTUBE · ŁĄCZNIE", style = ts(p.soft, 10, true))
                Text(if (tot != null) n0(tot.optInt("views")) else "—", style = ts(p.ink, 26, true))
                Text("wyświetleń" + (so?.optString("asOf")?.takeIf { it.isNotBlank() }?.let { " · stan $it" } ?: ""), style = ts(p.soft, 11))
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    listOf("TikTok · tydz." to wk?.optInt("tiktok"), "YouTube · tydz." to wk?.optInt("youtube")).forEachIndexed { i, (l, v) ->
                        if (i > 0) Spacer(GlanceModifier.width(6.dp))
                        Column(GlanceModifier.defaultWeight().background(ImageProvider(p.chip)).cornerRadius(12.dp).padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(l, style = ts(p.soft, 10, true), maxLines = 1)
                            Text(if (v != null && wk != null) n0(v) else "—", style = ts(if (i == 0) p.ink else Color(0xFFD0444B), 16, true), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

class ExpenseWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ExpenseWidget() }
class ExamWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ExamWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); RefreshWorker.schedule(context) }
}
class SocialWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SocialWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); RefreshWorker.schedule(context); RefreshWorker.now(context) }
}
