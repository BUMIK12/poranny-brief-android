package pl.kacper.brief

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/* ---------- Egzamin: im bliżej, tym groźniej ---------- */
class Threat(val hue: Float, val lvl: Int, val label: String) {
    val main: Color get() = hsl(hue, .58f, .38f)
    val deep: Color get() = hsl(hue, .66f, .22f)
    val bright: Color get() = hsl(hue, .80f, .58f)
}

fun hsl(h: Float, s: Float, l: Float): Color {
    val c = (1 - kotlin.math.abs(2 * l - 1)) * s
    val x = c * (1 - kotlin.math.abs((h / 60f) % 2 - 1))
    val m = l - c / 2
    val (r, g, b) = when {
        h < 60 -> Triple(c, x, 0f); h < 120 -> Triple(x, c, 0f); h < 180 -> Triple(0f, c, x)
        h < 240 -> Triple(0f, x, c); h < 300 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
    }
    return Color(r + m, g + m, b + m)
}

object ExamT {
    private val labels = listOf("Spokojnie, czas jeszcze jest — ale nie odkładaj", "Czas przyspieszyć", "Robi się poważnie", "Alarm: ostatni tydzień", "Ostatnia prosta!", "To dziś. Powodzenia!")
    fun date(b: JSONObject?): LocalDate = runCatching { LocalDate.parse(b?.optJSONObject("exam")?.optString("date")?.takeIf { it.isNotBlank() } ?: "2027-01-12") }.getOrDefault(LocalDate.of(2027, 1, 12))
    fun threat(days: Double): Threat {
        val t = (days / 35.0).coerceIn(0.0, 1.0).toFloat()
        val lvl = when { days <= 0 -> 5; days <= 3 -> 4; days <= 7 -> 3; days <= 14 -> 2; days <= 21 -> 1; else -> 0 }
        return Threat(2f + t * 140f, lvl, labels[lvl])
    }
    fun name(b: JSONObject?): String = b?.optJSONObject("exam")?.optString("name")?.takeIf { it.isNotBlank() } ?: "INF.03"
    /** Początek odliczania do paska postępu: 6 tygodni przed egzaminem. */
    fun start(b: JSONObject?): LocalDate = date(b).minusDays(42)
    fun daysLeft(date: LocalDate): Long = ChronoUnit.DAYS.between(LocalDate.now(), date)
    fun msLeft(date: LocalDate): Long = Duration.between(LocalDateTime.now(), date.atStartOfDay()).toMillis().coerceAtLeast(0)

    /* seria nauki: dni, w których Kacper odhaczył „dziś się uczyłem” */
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("brief", Context.MODE_PRIVATE)
    fun studyDays(ctx: Context): Set<String> = prefs(ctx).getStringSet("study", emptySet()) ?: emptySet()
    fun setStudied(ctx: Context, d: LocalDate) { prefs(ctx).edit().putStringSet("study", studyDays(ctx) + d.toString()).apply() }
    fun streak(ctx: Context): Int {
        val s = studyDays(ctx); var d = LocalDate.now(); if (!s.contains(d.toString())) d = d.minusDays(1)
        var n = 0; while (s.contains(d.toString())) { n++; d = d.minusDays(1) }; return n
    }
}

/** Żywy licznik dni/godzin/minut/sekund z kolorem zależnym od tego, ile zostało. */
@Composable
fun ExamTimerCard(b: JSONObject?) {
    val date = ExamT.date(b)
    var ms by remember { mutableLongStateOf(ExamT.msLeft(date)) }
    LaunchedEffect(date) { while (true) { ms = ExamT.msLeft(date); delay(1000) } }
    val th = ExamT.threat(ms / 86_400_000.0)
    val inf = rememberInfiniteTransition(label = "pulse")
    val pulse by inf.animateFloat(1f, if (th.lvl >= 3) 1.025f else 1f, infiniteRepeatable(tween(if (th.lvl >= 4) 500 else 1100), RepeatMode.Reverse), label = "p")
    val blink by inf.animateFloat(1f, if (th.lvl >= 3) .2f else 1f, infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    val shake by inf.animateFloat(-1f, 1f, infiniteRepeatable(tween(90), RepeatMode.Reverse), label = "s")
    val d = ms / 86_400_000; val h = (ms / 3_600_000) % 24; val m = (ms / 60_000) % 60; val s = (ms / 1000) % 60
    val start = ExamT.start(b)
    val total = ChronoUnit.DAYS.between(start, date).coerceAtLeast(1)
    val prog = (1f - (ms / 86_400_000f) / total).coerceIn(0f, 1f)
    Column(
        Modifier.fillMaxWidth().scale(pulse)
            .shadow(if (th.lvl >= 2) 18.dp else 6.dp, RoundedCornerShape(24.dp), ambientColor = th.bright, spotColor = th.bright)
            .clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(th.main, th.deep))).padding(16.dp)
    ) {
        Text("Do egzaminu " + ExamT.name(b) + " zostało", color = Color.White.copy(alpha = .85f), fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("$d" to "DNI", "%02d".format(h) to "GODZ", "%02d".format(m) to "MIN", "%02d".format(s) to "SEK").forEach { (v, l) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0x33000000)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp)).padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(v, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp,
                        modifier = Modifier.graphicsLayer { if (th.lvl == 4) translationX = shake * 2f })
                    Text(l, color = Color.White.copy(alpha = .8f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).graphicsLayer { alpha = blink }.clip(RoundedCornerShape(50)).background(Color.White))
            Text("  " + th.label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxWidth(prog.coerceAtLeast(.02f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Color.White))
        }
        Text("Minęło " + (prog * 100).toInt() + "% czasu od startu odliczania", color = Color.White.copy(alpha = .8f), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Mała karta na Start: liczba dni w kolorze zagrożenia. */
@Composable
fun ExamMiniCard(b: JSONObject?, modifier: Modifier, open: () -> Unit) {
    val date = ExamT.date(b)
    val days = ExamT.daysLeft(date)
    val th = ExamT.threat(ExamT.msLeft(date) / 86_400_000.0)
    val total = ChronoUnit.DAYS.between(ExamT.start(b), date).toFloat().coerceAtLeast(1f)
    val prog = (1f - days / total).coerceIn(0f, 1f)
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(th.main, th.deep))).clickable { open() }.padding(14.dp)) {
        Text("Egzamin " + ExamT.name(b), color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
        Text(if (days >= 0) "$days" else "✓", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 46.sp)
        Text(if (days >= 0) "dni · " + date.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale("pl", "PL"))) else "po egzaminie", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxWidth(prog.coerceAtLeast(.03f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Color.White))
        }
        Text(th.label, color = Color.White.copy(alpha = .92f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.padding(top = 8.dp))
    }
}

/* ---------- zakładka Nauka ---------- */
fun LazyListScope.studyTab(b: JSONObject?) {
    item(key = "exam-timer") { ExamTimerCard(b) }
    item(key = "exam-facts") {
        val date = ExamT.date(b); val today = LocalDate.now()
        var wd = 0; var we = 0; var d = today
        while (d.isBefore(date)) { if (d.dayOfWeek.value >= 6) we++ else wd++; d = d.plusDays(1) }
        val days = ExamT.daysLeft(date).coerceAtLeast(0)
        CardBox("Ile realnie zostało") {
            listOf(listOf("$days" to "dni do egzaminu", "$wd" to "dni roboczych"), listOf("${(we + 1) / 2}" to "weekendów", "${days / 7}" to "pełnych tygodni")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    row.forEach { (v, l) -> TimeBox(l, v, Modifier.weight(1f)) }
                }
            }
        }
    }
    item(key = "exam-streak") {
        val ctx = LocalContext.current
        var tick by remember { mutableIntStateOf(0) }
        val done = remember(tick) { ExamT.studyDays(ctx).contains(LocalDate.now().toString()) }
        val streak = remember(tick) { ExamT.streak(ctx) }
        val total = remember(tick) { ExamT.studyDays(ctx).size }
        CardBox("Seria nauki", "odhacz każdy dzień nauki") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (done) "Dziś się uczyłem ✓" else "Dziś się uczyłem",
                    color = if (done) Up else Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (done) Up.copy(alpha = .15f) else Wine2)
                        .clickable(enabled = !done) { ExamT.setStudied(ctx, LocalDate.now()); tick++ }.padding(horizontal = 16.dp, vertical = 10.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column { B("Seria: $streak " + if (streak == 1) "dzień" else "dni", 15); P("razem $total", Mute, 12) }
            }
        }
    }
}
