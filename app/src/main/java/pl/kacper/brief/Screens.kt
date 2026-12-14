package pl.kacper.brief

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val PLS = Locale("pl", "PL")

/* ===================== START ===================== */
fun LazyListScope.startTab(b: JSONObject?, wx: LiveWx?, gymTick: Int, changed: () -> Unit, go: (Int) -> Unit) {
    item(key = "start-gym-$gymTick") { GymWorkoutCard(changed, compactTitle = true) }
    item(key = "start-wx") { WeatherChartCard(b, wx) }
    item(key = "start-mail") { MailSummaryCard(b) { go(2) } }
    item(key = "start-exam") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ExamMiniCard(b, Modifier.weight(1f).fillMaxHeight()) { go(4) }
            PortfolioMiniCard(b, Modifier.weight(1f).fillMaxHeight()) { go(4) }
        }
    }
    item(key = "start-exp-$gymTick") { ExpensesMiniCard { go(4) } }
    b?.optJSONObject("portfolio")?.let { p -> if (p.has("history")) item(key = "start-pf") { PortfolioChartCard(p) } }
}

/* ---------- pogoda jako wykres ---------- */
@Composable
fun WeatherChartCard(b: JSONObject?, wx: LiveWx?) {
    val w = b?.optJSONObject("weather")
    if (wx == null) {
        CardBox("Pogoda · Głogówek", w?.optJSONObject("source")?.optString("name")) {
            if (w != null) { B((w.opt("temp")?.toString() ?: "–") + "° · " + w.s("desc"), 20); P(w.s("details"), Mute, 12); P(w.s("tomorrow"), Mute, 12) }
            else P("Pogoda pojawi się po połączeniu z internetem.", size = 13)
        }
        return
    }
    val sub = "na żywo · " + java.time.Instant.ofEpochMilli(wx.fetchedAt).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
    CardBox("Pogoda · Głogówek", sub) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.get(Weather.icon(wx.code)), null, tint = Wine2, modifier = Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(fmtT(wx.temp) + "°", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Ink, lineHeight = 42.sp)
                P(Weather.desc(wx.code) + " · odczuwalna " + fmtT(wx.feels) + "°", size = 13)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (wx.todayMax != null && wx.todayMin != null) Text("↑ ${fmtT(wx.todayMax)}°  ↓ ${fmtT(wx.todayMin)}°", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                Text("wiatr ${Math.round(wx.wind)} km/h", fontSize = 12.sp, color = Soft)
                wx.sunset?.let { Text("zachód $it", fontSize = 12.sp, color = Soft) }
            }
        }
        val now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0)
        val hrs = wx.hours.filter { !it.time.isBefore(now) }.take(25)
        if (hrs.size >= 4) {
            Spacer(Modifier.height(12.dp))
            TempChart(hrs)
        }
        if (wx.tomorrowMin != null && wx.tomorrowMax != null)
            P("Jutro: " + (wx.tomorrowCode?.let { Weather.desc(it).lowercase(PLS) + ", " } ?: "") + "od ${fmtT(wx.tomorrowMin)}° do ${fmtT(wx.tomorrowMax)}°", Mute, 12)
        Text("Dane pogodowe: Open-Meteo.com", fontSize = 10.sp, color = Mute, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun TempChart(hrs: List<HourWx>) {
    val tm = rememberTextMeasurer()
    val ink = Ink; val soft = Soft; val wine2 = Wine2; val wine = Wine
    val step = 3
    Column {
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val top = 22.dp.toPx(); val bottom = size.height - 20.dp.toPx(); val left = 6.dp.toPx(); val right = size.width - 6.dp.toPx()
            val temps = hrs.map { it.temp }
            var mn = temps.min(); var mx = temps.max()
            if (mx - mn < 4) { val m = (mx + mn) / 2; mn = m - 2; mx = m + 2 }
            fun x(i: Int) = left + (right - left) * i / (hrs.size - 1).toFloat()
            fun y(t: Double) = (bottom - (bottom - top) * ((t - mn) / (mx - mn))).toFloat()
            // zero
            if (mn < 0 && mx > 0) drawLine(soft.copy(alpha = .35f), Offset(left, y(0.0)), Offset(right, y(0.0)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            val line = Path(); val area = Path()
            hrs.forEachIndexed { i, h -> val px = x(i); val py = y(h.temp); if (i == 0) { line.moveTo(px, py); area.moveTo(px, bottom); area.lineTo(px, py) } else { line.lineTo(px, py); area.lineTo(px, py) } }
            area.lineTo(x(hrs.size - 1), bottom); area.close()
            drawPath(area, Brush.verticalGradient(listOf(wine2.copy(alpha = .35f), wine2.copy(alpha = .02f)), startY = top, endY = bottom))
            drawPath(line, wine, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            hrs.forEachIndexed { i, h ->
                if (i % step != 0) return@forEachIndexed
                val px = x(i); val py = y(h.temp)
                drawCircle(Color.White, 4.dp.toPx(), Offset(px, py)); drawCircle(wine, 2.5.dp.toPx(), Offset(px, py))
                val t = tm.measure(fmtT(h.temp) + "°", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ink))
                drawText(t, topLeft = Offset((px - t.size.width / 2f).coerceIn(0f, size.width - t.size.width), py - t.size.height - 4.dp.toPx()))
                val lab = if (i == 0) "teraz" else h.time.format(DateTimeFormatter.ofPattern("HH"))
                val l = tm.measure(lab, TextStyle(fontSize = 10.sp, color = soft))
                drawText(l, topLeft = Offset((px - l.size.width / 2f).coerceIn(0f, size.width - l.size.width), size.height - l.size.height))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            hrs.forEachIndexed { i, h -> if (i % step == 0) Icon(Ico.get(Weather.icon(h.code)), null, tint = Wine2.copy(alpha = .8f), modifier = Modifier.size(15.dp)) }
        }
    }
}

/* ---------- portfel jako wykres ---------- */
@Composable
fun PortfolioChartCard(p: JSONObject) {
    CardBox("Wirtualny portfel", "symulacja · " + p.s("asOf")) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(String.format(PLS, "%,.2f zł", p.optDouble("total")), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
            val pct = p.optDouble("pct")
            Text(fmtPct(pct), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (pct >= 0) Up else Down)
        }
        val bp = p.optDouble("benchPct")
        P("ETF VT dla porównania: " + fmtPct(bp) + " · gotówka " + String.format(PLS, "%,.0f zł", p.optDouble("cash")), size = 12)
        LineChart(p.optJSONArray("history"))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
            Legend(Wine, "portfel", false); Legend(Soft, "ETF VT", true)
        }
    }
}

@Composable
fun Legend(c: Color, t: String, dashed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 18.dp, height = 8.dp)) {
            drawLine(c, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(), pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 5f)) else null)
        }
        Text(" $t", fontSize = 11.sp, color = Soft)
    }
}

@Composable
fun LineChart(h: JSONArray?) {
    if (h == null || h.length() < 2) return
    val pts = (0 until h.length()).map { h.getJSONObject(it) }
    val v = pts.map { it.optDouble("v") }; val bb = pts.map { it.optDouble("b", Double.NaN) }
    val all = (v + bb.filter { !it.isNaN() })
    var mn = all.min(); var mx = all.max(); val pad = (mx - mn) * .12 + 1; mn -= pad; mx += pad
    val tm = rememberTextMeasurer()
    val wine = Wine; val wine2 = Wine2; val soft = Soft; val up = Up; val down = Down
    Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 10.dp)) {
        val left = 44.dp.toPx(); val right = size.width - 4.dp.toPx(); val top = 4.dp.toPx(); val bottom = size.height - 18.dp.toPx()
        fun x(i: Int) = left + (right - left) * i / (pts.size - 1).toFloat()
        fun y(t: Double) = (bottom - (bottom - top) * ((t - mn) / (mx - mn))).toFloat()
        // siatka i opisy osi Y
        for (k in 0..2) {
            val tv = mn + (mx - mn) * k / 2.0; val yy = y(tv)
            drawLine(soft.copy(alpha = .18f), Offset(left, yy), Offset(right, yy), 1.dp.toPx())
            val t = tm.measure(String.format(PLS, "%,.0f", tv), TextStyle(fontSize = 9.sp, color = soft))
            drawText(t, topLeft = Offset(0f, yy - t.size.height / 2f))
        }
        // linia startowa 10 000
        if (10000.0 in mn..mx) drawLine(soft.copy(alpha = .4f), Offset(left, y(10000.0)), Offset(right, y(10000.0)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 6f)))
        // benchmark
        val bl = Path(); var started = false
        bb.forEachIndexed { i, t -> if (!t.isNaN()) { if (!started) { bl.moveTo(x(i), y(t)); started = true } else bl.lineTo(x(i), y(t)) } }
        drawPath(bl, soft, style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
        // portfel: wypełnienie + linia
        val line = Path(); val area = Path()
        v.forEachIndexed { i, t -> if (i == 0) { line.moveTo(x(i), y(t)); area.moveTo(x(i), bottom); area.lineTo(x(i), y(t)) } else { line.lineTo(x(i), y(t)); area.lineTo(x(i), y(t)) } }
        area.lineTo(x(v.size - 1), bottom); area.close()
        drawPath(area, Brush.verticalGradient(listOf(wine2.copy(alpha = .30f), wine2.copy(alpha = .02f)), startY = top, endY = bottom))
        drawPath(line, wine, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val lx = x(v.size - 1); val ly = y(v.last())
        drawCircle(Color.White, 5.dp.toPx(), Offset(lx, ly)); drawCircle(if (v.last() >= 10000) up else down, 3.dp.toPx(), Offset(lx, ly))
        // daty
        listOf(0, pts.size / 2, pts.size - 1).distinct().forEach { i ->
            val t = tm.measure(pts[i].s("d"), TextStyle(fontSize = 9.sp, color = soft))
            drawText(t, topLeft = Offset((x(i) - t.size.width / 2f).coerceIn(left - 10f, size.width - t.size.width), size.height - t.size.height))
        }
    }
}

/* ---------- egzamin i portfel w małych kartach ---------- */
@Composable
fun ExamMiniCard(b: JSONObject?, modifier: Modifier, open: () -> Unit) {
    val ex = b?.optJSONObject("exam")
    val date = ex?.s("date")?.takeIf { it.isNotBlank() } ?: "2027-01-12"
    val days = runCatching { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(date)) }.getOrNull() ?: 0
    val total = ChronoUnit.DAYS.between(LocalDate.of(2026, 12, 1), LocalDate.parse(date)).toFloat().coerceAtLeast(1f)
    val prog = (1f - days / total).coerceIn(0f, 1f)
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(HeroBrush).clickable { open() }.padding(14.dp)) {
        Text("Egzamin INF.03", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
        Text(if (days >= 0) "$days" else "✓", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 46.sp)
        Text(if (days >= 0) "dni · 12 stycznia" else "po egzaminie", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxWidth(prog.coerceAtLeast(.03f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Color.White))
        }
        ex?.optJSONObject("task")?.let { Text("Zadanie dnia: " + it.s("title"), color = Color.White.copy(alpha = .9f), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
fun PortfolioMiniCard(b: JSONObject?, modifier: Modifier, open: () -> Unit) {
    val pal = LocalPal.current
    val p = b?.optJSONObject("portfolio")
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(pal.card).border(1.dp, pal.border, RoundedCornerShape(22.dp)).clickable { open() }.padding(14.dp)) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(G_WINE)), contentAlignment = Alignment.Center) {
            Icon(Ico.get("wallet"), null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text("Wirtualny portfel", fontSize = 12.sp, color = Soft)
        if (p == null || !p.has("total")) { P("Dane po porannej aktualizacji.", size = 12); return@Column }
        Text(String.format(PLS, "%,.0f zł", p.optDouble("total")), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
        val pct = p.optDouble("pct"); val profit = p.optDouble("profit")
        Text(fmtPct(pct) + " od startu", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (pct >= 0) Up else Down)
        Text((if (profit >= 0) "+" else "−") + String.format(PLS, "%,.0f zł", kotlin.math.abs(profit)) + " · stan " + p.s("asOf"), fontSize = 11.sp, color = Soft)
        Sparkline(p.optJSONArray("history"), Modifier.padding(top = 6.dp).fillMaxWidth().height(34.dp))
    }
}

@Composable
fun Sparkline(h: JSONArray?, modifier: Modifier) {
    if (h == null || h.length() < 2) return
    val v = (0 until h.length()).map { h.getJSONObject(it).optDouble("v") }
    val wine = Wine
    Canvas(modifier) {
        val mn = v.min(); val mx = v.max().let { if (it - mn < 1) mn + 1 else it }
        val path = Path()
        v.forEachIndexed { i, t -> val x = size.width * i / (v.size - 1); val y = (size.height - size.height * ((t - mn) / (mx - mn))).toFloat(); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        drawPath(path, wine, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/* ===================== POCZTA ===================== */
fun openApp(ctx: Context, pkg: String, fallbackUrl: String) {
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl))
    runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun MailSummaryCard(b: JSONObject?, openAll: () -> Unit) {
    val mail = b?.optJSONArray("mail"); val n = mail?.length() ?: 0
    val recent = b?.optJSONArray("mailRecent")
    CardBox("Poczta", if (n > 0) "$n czeka na odpowiedź" else "wszystko →") {
        Column(Modifier.clickable { openAll() }) {
            if (b == null || !b.optBoolean("mailChecked")) { P("Poczta pojawi się po porannej aktualizacji.", size = 13); return@Column }
            if (n == 0) P("Nic nie czeka na Twoją odpowiedź.", size = 13)
            for (i in 0 until minOf(2, n)) { val x = mail!!.getJSONObject(i); MailRow(x.s("title"), x.s("text"), true) }
            if (n == 0 && recent != null) for (i in 0 until minOf(2, recent.length())) { val x = recent.getJSONObject(i); MailRow(x.s("subject").ifBlank { x.s("title") }, x.s("from") + (if (x.s("when").isNotBlank()) " · " + x.s("when") else ""), false) }
        }
    }
}

@Composable
fun MailRow(title: String, sub: String, waiting: Boolean) {
    val pal = LocalPal.current
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (pal.dark) Color(0x12FFFFFF) else Color(0x8CFFFFFF)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(50)).background(Brush.linearGradient(if (waiting) G_WINE else G_GREY)), contentAlignment = Alignment.Center) {
            Text(title.trim().take(1).uppercase(PLS).ifBlank { "@" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = Soft, lineHeight = 16.sp)
        }
    }
}

fun LazyListScope.mailTab(b: JSONObject?) {
    item {
        val ctx = LocalContext.current
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionChip("Otwórz Gmail") { openApp(ctx, "com.google.android.gm", "https://mail.google.com") }
        }
    }
    item {
        val mail = b?.optJSONArray("mail")
        CardBox("Czeka na Twoją odpowiedź", b?.s("asOf")?.substringAfter(", ")?.let { "sprawdzone $it" }) {
            if (b == null || !b.optBoolean("mailChecked")) P("Poczta pojawi się po porannej aktualizacji.", size = 13)
            else if ((mail?.length() ?: 0) == 0) P("Nic nie czeka na Twoją odpowiedź.", size = 13)
            for (i in 0 until (mail?.length() ?: 0)) { val x = mail!!.getJSONObject(i); MailRow(x.s("title"), x.s("text"), true) }
        }
    }
    val recent = b?.optJSONArray("mailRecent")
    item {
        CardBox("Ostatnie ważne wiadomości", "z 2 dni") {
            if ((recent?.length() ?: 0) == 0) P("Lista pojawi się po najbliższej porannej aktualizacji.", size = 13)
            for (i in 0 until (recent?.length() ?: 0)) {
                val x = recent!!.getJSONObject(i)
                MailRow(x.s("subject").ifBlank { x.s("title") }, listOf(x.s("from"), x.s("when")).filter { it.isNotBlank() }.joinToString(" · ") + (if (x.s("text").isNotBlank()) "\n" + x.s("text") else ""), false)
            }
        }
    }
    item { P("Podsumowanie poczty robi poranne zadanie (raz dziennie). Claude tylko czyta pocztę — nic nie wysyła ani nie zmienia.", LocalPal.current.onBg.copy(alpha = .8f), 11) }
}

@Composable
fun ActionChip(t: String, onClick: () -> Unit) {
    val pal = LocalPal.current
    Text(t, color = if (pal.dark) pal.ink else Color(0xFF7A1D36), fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (pal.dark) Color(0x26FFFFFF) else Color(0xE6FFFFFF)).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp))
}

/* ===================== KALENDARZ ===================== */
class DayItem(val kind: String, val title: String, val sub: String)

fun dayItems(ctx: Context, b: JSONObject?, d: LocalDate): List<DayItem> {
    val out = ArrayList<DayItem>()
    b?.optJSONArray("calendar")?.let { a -> for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (x.s("date") == d.toString()) out.add(DayItem("ev", x.s("title"), x.s("when").ifBlank { x.s("text") })) } }
    b?.optJSONArray("macro")?.let { a -> for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (x.s("date") == d.toString()) out.add(DayItem("macro", x.s("title"), x.s("when") + (if (x.optBoolean("inWindow")) " · w oknie 14–17" else ""))) } }
    val plan = GymPlan.get(ctx)
    plan.workoutFor(d)?.let { w -> out.add(DayItem("gym", "Siłownia: " + w.name, w.focus + (if (Repo.isDone(ctx, d)) " · zrobione ✓" else ""))) }
    plan.notes[d]?.let { out.add(DayItem("note", it, "")) }
    val ex = b?.optJSONObject("exam")?.s("date") ?: "2027-01-12"
    if (ex == d.toString()) out.add(DayItem("exam", "Egzamin INF.03", "część praktyczna"))
    b?.optJSONObject("episode")?.let { e -> if (e.s("date") == d.toString() && e.s("title").isNotBlank()) out.add(DayItem("ep", "Odcinek: " + e.s("title"), "TikTok " + e.s("tiktok") + " · YouTube " + e.s("youtube"))) }
    return out
}

fun LazyListScope.calendarTab(b: JSONObject?) {
    item { MonthCalendar(b) }
    item {
        val ctx = LocalContext.current
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { ActionChip("Otwórz Kalendarz Google") { openApp(ctx, "com.google.android.calendar", "https://calendar.google.com") } }
    }
    item { UpcomingCard(b) }
}

@Composable
fun MonthCalendar(b: JSONObject?) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val today = LocalDate.now()
    var ym by remember { mutableStateOf(YearMonth.from(today)) }
    var sel by remember { mutableStateOf(today) }
    Glass {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹", fontSize = 24.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { ym = ym.minusMonths(1) }.padding(horizontal = 12.dp))
            Text(ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", PLS)).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("›", fontSize = 24.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { ym = ym.plusMonths(1) }.padding(horizontal = 12.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row { listOf("pn", "wt", "śr", "cz", "pt", "sb", "nd").forEach { Text(it, fontSize = 11.sp, color = Mute, modifier = Modifier.weight(1f), textAlign = TextAlign.Center) } }
        val first = ym.atDay(1); val offset = (first.dayOfWeek.value + 6) % 7
        val cells = offset + ym.lengthOfMonth(); val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (c in 0 until 7) {
                    val idx = r * 7 + c - offset
                    if (idx < 0 || idx >= ym.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(46.dp)); continue }
                    val d = ym.atDay(idx + 1)
                    val its = dayItems(ctx, b, d)
                    val isSel = d == sel; val isToday = d == today
                    val bg = when { isToday -> HeroBrush; isSel -> Brush.linearGradient(listOf(pal.wineL, pal.wineL)); else -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) }
                    Column(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).background(bg)
                            .then(if (isSel && !isToday) Modifier.border(1.dp, Wine2, RoundedCornerShape(12.dp)) else Modifier)
                            .clickable { sel = d }.padding(top = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(d.dayOfMonth.toString(), fontSize = 14.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isToday) Color.White else if (d.isBefore(today)) Mute else Ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 3.dp)) {
                            its.map { it.kind }.distinct().take(4).forEach { k ->
                                val col = when (k) { "ev" -> Color(0xFF6C7BD9); "gym" -> if (Repo.isDone(ctx, d)) Color(0xFF2E8B57) else Color(0xFFC2486C); "exam" -> Color(0xFFD9A441); "macro" -> Color(0xFF8C7A80); "ep" -> Color(0xFFE58A3A); else -> Color(0xFFD9A441) }
                                Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(if (isToday) Color.White else col))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Color(0xFF6C7BD9) to "wydarzenie", Color(0xFFC2486C) to "trening", Color(0xFF8C7A80) to "makro", Color(0xFFD9A441) to "ważne").forEach { (c, t) ->
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(c)); Text(" $t", fontSize = 10.sp, color = Soft) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(sel.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PLS)).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
        val items = dayItems(ctx, b, sel)
        if (items.isEmpty()) P(if (sel.isAfter(today.plusDays(13))) "Brief zna wydarzenia na 2 tygodnie do przodu." else "Nic zaplanowanego.", size = 13)
        items.forEach { DayRow(it) }
    }
}

@Composable
fun DayRow(it: DayItem) {
    val pal = LocalPal.current
    val col = when (it.kind) { "ev" -> Color(0xFF6C7BD9); "gym" -> Color(0xFFC2486C); "macro" -> Color(0xFF8C7A80); "ep" -> Color(0xFFE58A3A); else -> Color(0xFFD9A441) }
    Row(Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (pal.dark) Color(0x12FFFFFF) else Color(0x8CFFFFFF)).height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(col))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(it.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink)
            if (it.sub.isNotBlank()) Text(it.sub, fontSize = 12.sp, color = Soft)
        }
    }
}

@Composable
fun UpcomingCard(b: JSONObject?) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    CardBox("Najbliższe 14 dni") {
        var any = false
        for (i in 0 until 14) {
            val d = today.plusDays(i.toLong())
            val its = dayItems(ctx, b, d).filter { it.kind != "gym" }
            if (its.isEmpty()) continue
            any = true
            Text((if (i == 0) "Dziś" else if (i == 1) "Jutro" else d.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLS)).replaceFirstChar { it.uppercase() }), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Wine, modifier = Modifier.padding(top = 8.dp))
            its.forEach { DayRow(it) }
        }
        if (!any) P("Brak wydarzeń w najbliższych dniach (treningi widać w kalendarzu powyżej).", size = 13)
    }
}

/* ===================== WIĘCEJ ===================== */
@Composable
fun SectionHead(t: String) = Text(t, color = LocalPal.current.onBg, fontSize = 20.sp, fontWeight = FontWeight.Bold, style = headShadow(), modifier = Modifier.padding(top = 6.dp))

fun LazyListScope.moreTab(b: JSONObject, tick: Int = 0, changed: () -> Unit = {}) {
    item { SectionHead("Wydatki") }
    expensesSection(tick, changed)
    item { SectionHead("Rynki i portfel") }
    marketsTab(b)
    item { SectionHead("Twórczość") }
    creatorTab(b)
    item { SectionHead("Nauka do egzaminu") }
    studyTab(b)
}

/* ===================== WYNIKI SIŁOWNI ===================== */
@Composable
fun ResultsCard() {
    val ctx = LocalContext.current
    val hist = remember { Repo.kgHistory(ctx) }
    val plan = remember { GymPlan.get(ctx) }
    var open by remember { mutableStateOf<String?>(null) }
    // kolejność jak w planie, potem reszta
    val order = LinkedHashSet<String>()
    plan.workouts.values.forEach { w -> w.ex.forEach { if (hist.containsKey(it.n)) order.add(it.n) } }
    order.addAll(hist.keys)
    CardBox("Wyniki ćwiczeń", "dotknij, żeby rozwinąć") {
        if (order.isEmpty()) { P("Wpisuj ciężar przy ćwiczeniach — tu pojawi się historia i postęp każdego z nich.", size = 13); return@CardBox }
        order.forEach { name ->
            val h = hist[name] ?: return@forEach
            val last = h.last().second; val first = h.first().second; val best = h.maxOf { it.second }
            val diff = last - first
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { open = if (open == name) null else name }.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${h.size}× · rekord " + kgLabel(best) + " · ostatnio " + h.last().first.format(DateTimeFormatter.ofPattern("d.MM")), fontSize = 11.sp, color = Soft)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(kgLabel(last), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink)
                        if (h.size > 1 && first > 0) Text((if (diff >= 0) "+" else "−") + fmtKg(kotlin.math.abs(diff)) + " kg", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (diff >= 0) Up else Down)
                    }
                }
                if (open == name) {
                    if (h.size >= 2) KgChart(h)
                    h.reversed().take(10).forEach { (d, v) ->
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            Text(d.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLS)), fontSize = 12.sp, color = Soft, modifier = Modifier.weight(1f))
                            Text(kgLabel(v), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KgChart(h: List<Pair<LocalDate, Double>>) {
    val tm = rememberTextMeasurer()
    val wine = Wine; val wine2 = Wine2; val soft = Soft; val ink = Ink
    Canvas(Modifier.fillMaxWidth().height(110.dp).padding(top = 8.dp)) {
        val left = 6.dp.toPx(); val right = size.width - 6.dp.toPx(); val top = 18.dp.toPx(); val bottom = size.height - 16.dp.toPx()
        var mn = h.minOf { it.second }; var mx = h.maxOf { it.second }
        if (mx - mn < 2) { mn -= 1; mx += 1 }
        fun x(i: Int) = if (h.size == 1) (left + right) / 2 else left + (right - left) * i / (h.size - 1).toFloat()
        fun y(v: Double) = (bottom - (bottom - top) * ((v - mn) / (mx - mn))).toFloat()
        val line = Path(); val area = Path()
        h.forEachIndexed { i, p -> if (i == 0) { line.moveTo(x(i), y(p.second)); area.moveTo(x(i), bottom); area.lineTo(x(i), y(p.second)) } else { line.lineTo(x(i), y(p.second)); area.lineTo(x(i), y(p.second)) } }
        area.lineTo(x(h.size - 1), bottom); area.close()
        drawPath(area, Brush.verticalGradient(listOf(wine2.copy(alpha = .28f), wine2.copy(alpha = .02f)), startY = top, endY = bottom))
        drawPath(line, wine, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        h.forEachIndexed { i, p ->
            drawCircle(Color.White, 4.dp.toPx(), Offset(x(i), y(p.second))); drawCircle(wine, 2.5.dp.toPx(), Offset(x(i), y(p.second)))
            if (h.size <= 8 || i == 0 || i == h.size - 1) {
                val t = tm.measure(fmtKg(p.second), TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ink))
                drawText(t, topLeft = Offset((x(i) - t.size.width / 2f).coerceIn(0f, size.width - t.size.width), y(p.second) - t.size.height - 3.dp.toPx()))
                val d = tm.measure(p.first.format(DateTimeFormatter.ofPattern("d.MM")), TextStyle(fontSize = 9.sp, color = soft))
                drawText(d, topLeft = Offset((x(i) - d.size.width / 2f).coerceIn(0f, size.width - d.size.width), size.height - d.size.height))
            }
        }
    }
}

@Composable
fun HistoryCard() {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    val done = remember { Repo.doneDays(ctx).sortedDescending() }
    var open by remember { mutableStateOf<LocalDate?>(null) }
    CardBox("Historia treningów", if (done.isEmpty()) null else "${done.size} " + if (done.size == 1) "trening" else "treningów") {
        if (done.isEmpty()) { P("Zrobione treningi pojawią się tutaj razem z ciężarami.", size = 13); return@CardBox }
        done.take(20).forEach { d ->
            val w = plan.workoutFor(d)
            Column(Modifier.fillMaxWidth().clickable { open = if (open == d) null else d }.padding(vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).background(Brush.linearGradient(G_GREEN)), contentAlignment = Alignment.Center) { Text("✓", color = Color.White, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(w?.name ?: "Trening", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                        Text(d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PLS)), fontSize = 12.sp, color = Soft)
                    }
                    Text(if (open == d) "▾" else "▸", color = Wine)
                }
                if (open == d) {
                    val exs = w?.ex ?: emptyList()
                    if (exs.isEmpty()) P("Brak szczegółów.", size = 12)
                    exs.forEach { x ->
                        val v = Repo.kg(ctx, d, x.n)
                        Row(Modifier.fillMaxWidth().padding(start = 38.dp, top = 4.dp)) {
                            Text(x.n, fontSize = 12.sp, color = Soft, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(v?.let { kgLabel(it) } ?: "—", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                }
            }
        }
    }
}
