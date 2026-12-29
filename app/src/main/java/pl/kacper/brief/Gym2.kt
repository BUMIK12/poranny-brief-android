package pl.kacper.brief

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val PLG = Locale("pl", "PL")
val ELITE = listOf(Color(0xFF3B6FD8), Color(0xFF63A9F2))
val ELITE_BG = Color(0xFFE3EEFF)
val ELITE_INK = Color(0xFF1D3F8F)

/* =====================================================================
   SILNIK: levele siły (1–10 + Elita), porównania tydzień do tygodnia, rangi
   ===================================================================== */
class Cmp(val prev: String, val cur: String, val pct: Double?, val dReps: Int?, val dir: Int)
class Lift(val id: String, val ex: Ex?, val value: Double, val level: Double?, val bestLabel: String, val cmp: Cmp?, val days: List<Pair<LocalDate, Double>>)

class GymResult(
    val level: Double?, val title: String, val cali: Boolean, val workouts: Int, val workouts30: Int,
    val prs: Int, val streak: Int, val lifts: Map<String, Lift>, val cats: Map<String, Double>, val levelFrom: Int
) {
    val elite get() = (level ?: 0.0) >= 10.0
    fun summary(): JSONObject = JSONObject().put("level", level?.let { Math.round(it * 10) / 10.0 } ?: JSONObject.NULL)
        .put("title", title).put("cali", cali).put("workouts", workouts).put("workouts30", workouts30).put("prs", prs).put("streak", streak)
}

object GymStats {
    /** Wartość serii do leveli: w — szacowany 1RM / masa ciała; bw — powtórzenia (z obciążeniem przeliczone); t — sekundy. */
    fun value(st: SetE, ex: Ex?, bw: Double): Double = when (ex?.kind ?: "w") {
        "w" -> { val kg = st.kg ?: 0.0; val r = st.r; if (kg <= 0) 0.0 else (if (r == null || r <= 1) kg else kg * (1 + r.coerceAtMost(15) / 30.0)) / bw }
        "bw" -> (st.r ?: 0) * (bw + (st.kg ?: 0.0).coerceAtLeast(0.0)) / bw
        "carry" -> (st.kg ?: 0.0) / bw
        "sk" -> { val v = (st.kg ?: 0.0).toInt().coerceIn(0, 3); val s = st.r ?: 0; if (v < 3) v + s.coerceAtMost(20) / 20.0 else 3 + s / 20.0 }
        else -> (st.r ?: 0).toDouble()
    }

    /** Level z progów: 0 → 1, kolejne progi → 2, 4, 6, 8, 10; powyżej 10 = Elita. */
    fun level(ex: Ex?, v: Double): Double? {
        val a = ex?.a ?: return null
        if (v <= 0) return null
        if (v >= a[4]) return 10.0 + (v - a[4]) / (a[4] - a[3]) * 2.0
        val xs = doubleArrayOf(0.0, a[0], a[1], a[2], a[3], a[4]); val ys = doubleArrayOf(1.0, 2.0, 4.0, 6.0, 8.0, 10.0)
        for (i in 1 until xs.size) if (v <= xs[i]) return ys[i - 1] + (v - xs[i - 1]) / (xs[i] - xs[i - 1]) * (ys[i] - ys[i - 1])
        return 10.0
    }
    fun eliteOver(ex: Ex?, v: Double): Int = ex?.a?.let { Math.round((v / it[4] - 1) * 100).toInt() } ?: 0

    fun rank(l: Double?): String = when {
        l == null -> "Bez wyników"; l < 3 -> "Nowicjusz"; l < 5 -> "Początkujący"; l < 7 -> "Wprawiony"; l < 9 -> "Zaawansowany"; l < 10 -> "Mistrz"; else -> "Elita"
    }

    fun label(st: SetE?, kind: String): String {
        if (st == null) return "–"
        return when (kind) {
            "w" -> fmtKg(st.kg ?: 0.0) + " kg" + (st.r?.let { " × $it" } ?: "")
            "t" -> secs(st.r ?: 0)
            "carry" -> fmtKg(st.kg ?: 0.0) + " kg" + (st.r?.let { " × $it m" } ?: "")
            "sk" -> SKILL[(st.kg ?: 0.0).toInt().coerceIn(0, 3)] + " · " + secs(st.r ?: 0)
            else -> (st.r?.let { "$it powt." } ?: "–") + (st.kg?.takeIf { it > 0 }?.let { " +" + fmtKg(it) + " kg" } ?: "")
        }
    }
    fun secs(s: Int) = if (s >= 60) "${s / 60} min" + (if (s % 60 > 0) " ${s % 60} s" else "") else "$s s"

    fun top(sets: List<SetE>, kind: String): SetE? = if (kind == "sk") sets.maxByOrNull { (it.kg ?: 0.0) * 1000 + (it.r ?: 0) }
    else if (kind == "w" || kind == "carry")
        sets.filter { (it.kg ?: 0.0) > 0 }.maxWithOrNull(compareBy<SetE>({ it.kg ?: 0.0 }, { it.r ?: 0 }))
    else sets.maxWithOrNull(compareBy<SetE>({ it.r ?: 0 }, { it.kg ?: 0.0 }))

    fun weekOf(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun compare(prev: SetE?, cur: SetE?, kind: String): Cmp? {
        if (prev == null || cur == null) return null
        val pl = label(prev, kind); val cl = label(cur, kind)
        if (kind == "sk") {
            val a = (prev.kg ?: 0.0).toInt().coerceIn(0, 3) + (prev.r ?: 0) / 20.0
            val b = (cur.kg ?: 0.0).toInt().coerceIn(0, 3) + (cur.r ?: 0) / 20.0
            if (a <= 0) return null
            val pct = (b - a) / a * 100
            return Cmp(pl, cl, pct, null, if (pct > 0.05) 1 else if (pct < -0.05) -1 else 0)
        }
        return if (kind == "w" || kind == "carry") {
            val a = prev.kg ?: 0.0; val b = cur.kg ?: 0.0
            if (a <= 0) return null
            val pct = (b - a) / a * 100
            if (kotlin.math.abs(pct) < 0.05) { val dr = (cur.r ?: 0) - (prev.r ?: 0); Cmp(pl, cl, 0.0, if (prev.r != null && cur.r != null) dr else null, sgn(dr)) }
            else Cmp(pl, cl, pct, null, if (pct > 0) 1 else -1)
        } else {
            val a = (prev.r ?: 0).toDouble(); val b = (cur.r ?: 0).toDouble()
            if (a <= 0) return null
            val pct = (b - a) / a * 100
            Cmp(pl, cl, pct, null, if (pct > 0.05) 1 else if (pct < -0.05) -1 else 0)
        }
    }
    private fun sgn(i: Int) = if (i > 0) 1 else if (i < 0) -1 else 0

    /** Najlepszy wynik ćwiczenia przed danym dniem (do wykrywania rekordów). */
    fun bestBefore(ctx: Context, id: String, day: LocalDate): Double {
        val bw = Repo.bodyWeight(ctx).coerceAtLeast(30.0); val ex = Catalog.get(id)
        return Repo.history(ctx)[id]?.filter { it.first.isBefore(day) }?.flatMap { it.second }?.maxOfOrNull { value(it, ex, bw) } ?: 0.0
    }

    fun compute(ctx: Context): GymResult {
        val hist = Repo.history(ctx)
        val done = Repo.doneDays(ctx)
        val bw = Repo.bodyWeight(ctx).coerceAtLeast(30.0)
        val plan = GymPlan.get(ctx)
        var prs = 0
        val lifts = HashMap<String, Lift>()
        hist.forEach { (id, days) ->
            val ex = Catalog.get(id); val kind = ex?.kind ?: "w"
            var run = 0.0; var best = 0.0; var bestSet: SetE? = null
            val pts = ArrayList<Pair<LocalDate, Double>>()
            val byWeek = LinkedHashMap<LocalDate, SetE>()
            days.forEach { (d, list) ->
                val dayBest = list.maxOf { value(it, ex, bw) }
                if (run > 0 && dayBest > run + 1e-9) prs++
                if (dayBest > run) run = dayBest
                if (dayBest > best) { best = dayBest; bestSet = list.maxByOrNull { value(it, ex, bw) } }
                top(list, kind)?.let { t ->
                    pts.add(d to when (kind) { "w", "carry" -> t.kg ?: 0.0; "sk" -> (t.kg ?: 0.0).toInt() + (t.r ?: 0) / 20.0; else -> (t.r ?: 0).toDouble() })
                    val w = weekOf(d); val cur = byWeek[w]
                    if (cur == null || value(t, ex, bw) > value(cur, ex, bw)) byWeek[w] = t
                }
            }
            val wk = byWeek.keys.sorted()
            val cmp = if (wk.size >= 2) compare(byWeek[wk[wk.size - 2]], byWeek[wk.last()], kind) else null
            lifts[id] = Lift(id, ex, best, level(ex, best), label(bestSet, kind), cmp, pts)
        }
        // level konta = średnia z kluczowych ćwiczeń (albo 5 najlepszych, gdy kluczowych brak)
        val keys = Store(ctx).profile()?.keyLifts ?: emptyList()
        val keyLv = keys.mapNotNull { lifts[it]?.level }
        val src = keyLv.ifEmpty { lifts.values.mapNotNull { it.level }.sortedDescending().take(5) }
        val overall = if (src.isEmpty()) null else src.average()
        val caliLv = lifts.values.filter { (it.ex?.kind == "bw" || it.ex?.kind == "sk") && it.level != null }.mapNotNull { it.level }
        val cali = caliLv.size >= 2 && caliLv.average() >= 6.0
        val cats = HashMap<String, Double>()
        lifts.values.forEach { l -> val c = l.ex?.cat ?: return@forEach; val lv = l.level ?: return@forEach; if (lv > (cats[c] ?: 0.0)) cats[c] = lv }
        val perWeek = done.groupingBy { weekOf(it) }.eachCount()
        val goal = if (plan.daysPerWeek >= 2) 2 else 1
        var streak = 0; var w = weekOf(LocalDate.now())
        if ((perWeek[w] ?: 0) < goal) w = w.minusWeeks(1)
        while ((perWeek[w] ?: 0) >= goal) { streak++; w = w.minusWeeks(1) }
        val m30 = LocalDate.now().minusDays(30)
        return GymResult(overall, rank(overall), cali, done.size, done.count { it.isAfter(m30) }, prs, streak, lifts, cats, keyLv.size)
    }

    /** Szacowany maks w kg (dla ćwiczeń z ciężarem) albo wartość wyniku dla innych rodzajów. */
    fun e1rm(st: SetE, ex: Ex?): Double = when (ex?.kind ?: "w") {
        "w" -> { val kg = st.kg ?: 0.0; val r = st.r; if (r == null || r <= 1) kg else kg * (1 + r.coerceAtMost(15) / 30.0) }
        "carry" -> st.kg ?: 0.0
        "sk" -> (st.kg ?: 0.0).toInt() + (st.r ?: 0) / 20.0
        else -> (st.r ?: 0).toDouble()
    }

    class PrPoint(val day: LocalDate, val value: Double, val label: String, val pr: Boolean)

    /** Historia ćwiczenia: najlepsza seria każdego dnia i czy była rekordem. */
    fun history(ctx: Context, id: String): List<PrPoint> {
        val ex = Catalog.get(id); var best = 0.0
        return (Repo.history(ctx)[id] ?: emptyList()).mapNotNull { (d, list) ->
            val top = list.maxByOrNull { e1rm(it, ex) } ?: return@mapNotNull null
            val v = e1rm(top, ex); val pr = v > best + 1e-9
            if (pr) best = v
            PrPoint(d, v, label(top, ex?.kind ?: "w"), pr)
        }
    }

    /** Profil widoczny dla znajomych: najlepsze wyniki, ostatnie treningi, serie na partie z tygodnia. */
    fun publicProfile(ctx: Context): JSONObject {
        val r = compute(ctx); val plan = GymPlan.get(ctx); val hist = Repo.history(ctx)
        val lifts = JSONObject()
        r.lifts.forEach { (id, l) ->
            val pts = history(ctx, id)
            val top = hist[id]?.flatMap { d -> d.second.map { d.first to it } }?.maxByOrNull { e1rm(it.second, l.ex) }
            lifts.put(id, JSONObject().put("b", l.bestLabel).put("lv", l.level?.let { Math.round(it * 10) / 10.0 } ?: JSONObject.NULL)
                .put("v", Math.round(l.value * 1000) / 1000.0).put("e", Math.round((pts.maxOfOrNull { it.value } ?: 0.0) * 10) / 10.0)
                .put("d", top?.first?.toString() ?: "").put("n", pts.size))
        }
        val recent = JSONArray()
        Repo.doneDays(ctx).sortedDescending().take(8).forEach { d ->
            var sets = 0; var vol = 0.0
            hist.forEach { (id, days) -> days.firstOrNull { it.first == d }?.second?.let { l -> sets += l.size; if (Catalog.get(id)?.kind == "w") l.forEach { vol += (it.kg ?: 0.0) * (it.r ?: 0) } } }
            recent.put(JSONObject().put("d", d.toString()).put("name", plan.workoutFor(d)?.name ?: "Trening").put("sets", sets).put("vol", Math.round(vol)))
        }
        val today = LocalDate.now()
        val mus = JSONObject(); muscleSets(ctx, weekOf(today), today).forEach { (m, v) -> if (v >= 0.5) mus.put(m, Math.round(v * 10) / 10.0) }
        return JSONObject().put("lifts", lifts).put("recent", recent).put("muscles", mus).put("keys", JSONArray(Store(ctx).profile()?.keyLifts ?: emptyList<String>()))
    }

    /** Serie na partie mięśni w okresie (serie × udział mięśnia). */
    fun muscleSets(ctx: Context, from: LocalDate, to: LocalDate): Map<String, Double> {
        val out = HashMap<String, Double>()
        Repo.history(ctx).forEach { (id, days) ->
            val ex = Catalog.get(id) ?: return@forEach
            days.forEach { (d, list) -> if (!d.isBefore(from) && !d.isAfter(to)) ex.mus.forEach { (m, w) -> out[m] = (out[m] ?: 0.0) + list.size * w } }
        }
        return out
    }
}

/* =====================================================================
   ELEMENTY WSPÓLNE: level, strzałka, mięśnie
   ===================================================================== */
fun fmtLv(l: Double) = String.format(PLG, "%.1f", l)

@Composable
fun LevelChip(l: Double?, over: Int = 0, small: Boolean = false) {
    if (l == null) { Text("–", fontSize = 11.sp, color = Mute); return }
    val elite = l >= 10.0
    val wl = WineL
    Text(
        if (elite) "👑 Elita" + (if (over > 0) " +$over%" else "") else "lvl " + fmtLv(l),
        color = if (elite) Color.White else Wine, fontSize = if (small) 10.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (elite) Brush.horizontalGradient(ELITE) else Brush.horizontalGradient(listOf(wl, wl))).padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

@Composable
fun LevelBar(l: Double?, modifier: Modifier = Modifier) {
    val v = (l ?: 0.0)
    val w2 = Wine2; val wl = WineL
    Row(modifier.height(7.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 1..10) {
            val fill = ((v - (i - 1)).coerceIn(0.0, 1.0)).toFloat()
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(wl)) {
                if (fill > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(if (v >= 10) Brush.horizontalGradient(ELITE) else Brush.horizontalGradient(listOf(w2, if (i >= 8) Gold else w2))))
            }
        }
    }
}

@Composable
fun CmpArrow(c: Cmp?, compact: Boolean = false) {
    if (c == null) { Text("pierwszy tydzień", fontSize = 11.sp, color = Mute); return }
    val col = when (c.dir) { 1 -> Up; -1 -> Down; else -> Mute }
    val txt = when {
        c.pct != null && kotlin.math.abs(c.pct) >= 0.05 -> (if (c.pct > 0) "▲ +" else "▼ −") + String.format(PLG, "%.1f", kotlin.math.abs(c.pct)) + "%"
        c.dReps != null && c.dReps != 0 -> (if (c.dReps > 0) "▲ +" else "▼ −") + kotlin.math.abs(c.dReps) + " powt."
        else -> "● 0%"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!compact) Text(c.prev, fontSize = 12.sp, color = Soft, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
            if (!compact) Box(Modifier.width(10.dp).height(2.dp).background(col))
            Text(txt, color = col, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(col.copy(alpha = .14f)).padding(horizontal = 7.dp, vertical = 2.dp))
            if (!compact) { Box(Modifier.width(10.dp).height(2.dp).background(col)); Text("▶", color = col, fontSize = 9.sp) }
        }
        if (!compact) Text(c.cur, fontSize = 13.sp, color = Ink, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun MuscleBars(ex: Ex?, max: Int = 3) {
    if (ex == null) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        ex.mus.entries.sortedByDescending { it.value }.take(max).forEach { (m, w) ->
            Column(Modifier.weight(1f)) {
                Text((Catalog.muscleName[m] ?: m) + " " + Math.round(w * 100) + "%", fontSize = 10.sp, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(WineL)) {
                    Box(Modifier.fillMaxWidth(w.toFloat().coerceIn(.05f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Wine2))
                }
            }
        }
    }
}

fun muscleHint(ex: Ex?): String = ex?.mus?.entries?.sortedByDescending { it.value }?.take(2)?.joinToString(", ") { (Catalog.muscleName[it.key] ?: it.key).lowercase(PLG) } ?: ""

/* =====================================================================
   ZAKŁADKA SIŁOWNIA: Trening · Postępy · Ranking
   ===================================================================== */
object WorkoutNav {
    val at = mutableStateOf<Int?>(null)
    val day = mutableStateOf(LocalDate.now())
    fun open(i: Int, d: LocalDate = LocalDate.now()) { day.value = d; at.value = i }
}

fun LazyListScope.gymTrain(tick: Int, changed: () -> Unit, openSettings: () -> Unit) {
    item(key = "g-today-$tick") { GymWorkoutCard(changed) }
    item(key = "g-cal-$tick") { GymCalendarCard() }
    item(key = "g-w-$tick") { WeightCard(changed) }
    item(key = "g-plan-$tick") { GymPlanCard(openSettings, changed) }
    item(key = "g-atlas-t") { AtlasCard() }
}

fun LazyListScope.gymProgress(tick: Int, changed: () -> Unit) {
    item(key = "g-acc-$tick") { AccountCard(tick) }
    item(key = "g-key-$tick") { KeyLiftsCard(tick, changed) }
    item(key = "g-map-$tick") { MuscleMapCard(tick) }
    item(key = "g-all-$tick") { AllLiftsCard(tick) }
    item(key = "g-atlas-p") { AtlasCard() }
}

fun LazyListScope.gymRanking(changed: () -> Unit) {
    item(key = "g-rank") { RankingCard(changed) }
}

/* ---------- dzisiejszy trening (karta) ---------- */
fun todayIds(ctx: Context, day: LocalDate): Pair<Workout?, List<String>> {
    val w = GymPlan.get(ctx).workoutFor(day)
    val extras = Repo.extras(ctx, day)
    val hide = Repo.hidden(ctx, day).toSet()
    val logged = Repo.loggedOn(ctx, day)
    return w to ((w?.ex?.map { it.id }?.filter { it !in hide } ?: emptyList()) + extras.filter { e -> w?.ex?.none { it.id == e } ?: true } + logged).distinct()
}

/** Pasek zaznaczania: liczba zaznaczonych, anuluj i usuń. */
@Composable
fun SelectionBar(n: Int, onCancel: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(Down.copy(alpha = .12f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("Zaznaczone: $n", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
        Text("Anuluj", color = Soft, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onCancel() }.padding(8.dp))
        Text("🗑 Usuń", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Down).clickable(enabled = n > 0) { onDelete() }.padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

/** Wiersz ćwiczenia z zaznaczaniem przez przytrzymanie. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExRow(id: String, day: LocalDate, target: Exercise?, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val ex = Catalog.get(id); val sets = Repo.sets(ctx, day, id)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp))
        .background(if (selected) Down.copy(alpha = .16f) else Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLong() })
        .padding(vertical = 4.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (selecting) Text(if (selected) "☑" else "☐", fontSize = 20.sp, color = if (selected) Down else Mute, modifier = Modifier.padding(end = 6.dp))
        ExIcon(id, 40.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(ex?.name ?: id, fontSize = 14.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(if (sets.isNotEmpty()) sets.joinToString(", ") { GymStats.label(it, ex?.kind ?: "w").replace(" kg", "") } else listOfNotNull(target?.let { "${it.s} × ${it.r}" }, muscleHint(ex).ifBlank { null }).joinToString(" · "),
                fontSize = 11.sp, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!selecting) Text(if (sets.isNotEmpty()) "✓" else "›", color = if (sets.isNotEmpty()) Up else Mute, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GymWorkoutCard(changed: () -> Unit, compactTitle: Boolean = false) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    var ver by remember { mutableIntStateOf(0) }
    val (w, ids) = remember(ver) { todayIds(ctx, today) }
    val plan = remember { GymPlan.get(ctx) }
    val done = remember(ver) { Repo.isDone(ctx, today) }
    val logged = remember(ver) { ids.count { Repo.sets(ctx, today, it).isNotEmpty() } }
    var picking by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf(setOf<String>()) }
    CardBox(if (compactTitle) "Siłownia" else "Trening na dziś", if (ids.isNotEmpty()) "$logged/${ids.size} ćwiczeń" else null) {
        B(when { w != null -> (if (done) "✓ " else "") + w.name; ids.isNotEmpty() -> "Dodatkowy trening"; else -> "Dziś odpoczynek" }, 20)
        if (w != null) P(w.focus + (if (w.time.isNotBlank()) " · " + w.time else ""), size = 13)
        else plan.next(today.plusDays(1))?.let { (d, nw) -> P("Następny: " + d.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLG)) + " – " + nw.name, size = 13) }
        plan.notes[today]?.let { P("📌 $it", Gold, 12) }
        if (sel.isNotEmpty()) { Spacer(Modifier.height(8.dp)); SelectionBar(sel.size, { sel = emptySet() }) { Repo.removeFromDay(ctx, today, sel); sel = emptySet(); ver++; changed() } }
        val hiddenN = remember(ver) { Repo.hidden(ctx, today).size }
        if (ids.isNotEmpty() && sel.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { WorkoutNav.open(ids.indexOfFirst { Repo.sets(ctx, today, it).isEmpty() }.coerceAtLeast(0)) },
                colors = if (done) ButtonDefaults.buttonColors(containerColor = Up.copy(alpha = .15f), contentColor = Up) else ButtonDefaults.buttonColors(),
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)
            ) { Text(if (done) "✓ Trening zrobiony — otwórz" else if (logged > 0) "▶  Kontynuuj trening" else "▶  Rozpocznij trening", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        }
        if (ids.isNotEmpty()) {
            ids.forEachIndexed { i, id ->
                ExRow(id, today, w?.ex?.firstOrNull { it.id == id }, sel.isNotEmpty(), id in sel,
                    onClick = { if (sel.isNotEmpty()) sel = if (id in sel) sel - id else sel + id else WorkoutNav.open(i) },
                    onLong = { sel = if (id in sel) sel - id else sel + id })
            }
            if (sel.isEmpty()) Text("Przytrzymaj ćwiczenie, żeby je zaznaczyć i usunąć", fontSize = 11.sp, color = Mute, modifier = Modifier.padding(top = 6.dp))
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(if (ids.isEmpty()) "+ Dodatkowy trening" else "+ Dodaj ćwiczenie", color = Wine, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.clickable { picking = true })
            if (ids.isNotEmpty()) Text(if (done) "Cofnij „zrobiony”" else "Oznacz jako zrobiony", color = Mute, fontSize = 13.sp, modifier = Modifier.clickable { Repo.setDone(ctx, today, !done); ver++; changed() })
        }
        if (hiddenN > 0) Text("↺ Przywróć usunięte z planu ($hiddenN)", color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp).clickable { Repo.setHidden(ctx, today, emptyList()); ver++; changed() })
    }
    if (picking) ExercisePicker(onDismiss = { picking = false }, onPick = { id -> Repo.addToDay(ctx, today, id); picking = false; ver++; changed() })
}

/* ---------- pasek konta z rangami ---------- */
@Composable
fun AccountCard(tick: Int) {
    val ctx = LocalContext.current
    val r = remember(tick) { GymStats.compute(ctx) }
    val l = r.level
    val elite = r.elite
    val bg = if (elite) Brush.linearGradient(listOf(Color(0xFF2A55B8), Color(0xFF4F95E8))) else HeroBrush
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(bg).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("TWOJA RANGA", color = Color.White.copy(alpha = .75f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text((if (elite) "👑 " else "") + r.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                if (r.cali) Text("🤸 Kalistenik", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF)).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("LEVEL", color = Color.White.copy(alpha = .75f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(l?.let { if (it >= 10) "10+" else fmtLv(it) } ?: "–", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        val ranks = listOf("Nowicjusz", "Początkujący", "Wprawiony", "Zaawansowany", "Mistrz")
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))) {
            val f = (((l ?: 1.0) - 1.0) / 9.0).coerceIn(0.0, 1.0).toFloat()
            Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceAtLeast(.02f)).clip(RoundedCornerShape(50))
                .background(if (elite) Brush.horizontalGradient(listOf(Color(0xFFBFE0FF), Color.White)) else Brush.horizontalGradient(listOf(Color(0xFFFFD9A8), Color.White))))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            ranks.forEachIndexed { i, n ->
                Text(n, color = Color.White.copy(alpha = if (r.title == n) 1f else .65f), fontSize = 9.sp, fontWeight = if (r.title == n) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(if (i == ranks.size - 1) 1f else 2f), maxLines = 1)
            }
            Text("👑", fontSize = 10.sp)
        }
        Text(
            when {
                l == null -> "Zapisz serie w trybie treningu, a pojawi się Twój level. Liczy się siła względem masy ciała."
                r.levelFrom > 0 -> "Level konta = średnia z ${r.levelFrom} kluczowych ćwiczeń. Level 10 to poziom zawodnika, wyżej jest Elita."
                else -> "Level konta = średnia z Twoich 5 najlepszych ćwiczeń (wybierz kluczowe niżej). Level 10 to poziom zawodnika."
            }, color = Color.White.copy(alpha = .8f), fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("${r.workouts30}" to "treningów / 30 dni", "${r.prs}" to "rekordów", "${r.streak}" to "tyg. z rzędu").forEach { (v, t) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0x26FFFFFF)).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(t, color = Color.White.copy(alpha = .8f), fontSize = 10.sp, maxLines = 1)
                }
            }
        }
    }
}

/* ---------- 5 kluczowych ćwiczeń ---------- */
@Composable
fun KeyLiftsCard(tick: Int, changed: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val r = remember(tick) { GymStats.compute(ctx) }
    var keys by remember { mutableStateOf(Store(ctx).profile()?.keyLifts ?: emptyList()) }
    var editing by remember { mutableStateOf(false) }
    CardBox("Kluczowe ćwiczenia", "tydzień do tygodnia") {
        if (keys.isEmpty()) P("Wybierz do 5 ćwiczeń, na których najbardziej Ci zależy — liczą się do levelu konta.", size = 13)
        keys.forEach { id ->
            val l = r.lifts[id]; val ex = Catalog.get(id)
            val elite = (l?.level ?: 0.0) >= 10
            Column(Modifier.padding(vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (elite) ELITE_BG else Color.Transparent).padding(if (elite) 8.dp else 0.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExIcon(id, 36.dp, elite)
                    Text(ex?.name ?: id, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (elite) ELITE_INK else Ink, modifier = Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    LevelChip(l?.level, if (l != null) GymStats.eliteOver(ex, l.value) else 0)
                }
                if (l != null) {
                    LevelBar(l.level, Modifier.padding(start = 46.dp, top = 5.dp).fillMaxWidth())
                    Row(Modifier.padding(start = 46.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) { CmpArrow(l.cmp) }
                    Text("najlepiej: " + l.bestLabel, fontSize = 11.sp, color = Soft, modifier = Modifier.padding(start = 46.dp))
                } else Text("Brak wyników — zrób serię w trybie treningu.", fontSize = 11.sp, color = Mute, modifier = Modifier.padding(start = 46.dp))
            }
        }
        Text(if (keys.isEmpty()) "Wybierz ćwiczenia" else "Zmień kluczowe ćwiczenia", color = Wine, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp).clickable { editing = true })
    }
    if (editing) ExercisePicker(initial = keys, max = 5, onDismiss = { editing = false }, onMulti = { sel ->
        keys = sel; editing = false
        val gym = Store(ctx).profile()?.gym ?: JSONObject()
        gym.put("key", JSONArray(sel))
        scope.launch { Repo.saveProfile(ctx, JSONObject().put("gym", gym)); changed() }
    })
}

/* ---------- mapa mięśni ---------- */
private class Region(val m: String, val back: Boolean, val r: Rect, val oval: Boolean = false)

private val REGIONS: List<Region> = run {
    fun pair(m: String, back: Boolean, l: Float, t: Float, rr: Float, b: Float, oval: Boolean = false) =
        listOf(Region(m, back, Rect(l, t, rr, b), oval), Region(m, back, Rect(1f - rr, t, 1f - l, b), oval))
    pair("fdelt", false, .21f, .145f, .33f, .225f, true) + pair("sdelt", false, .16f, .16f, .22f, .245f, true) +
        pair("chest", false, .335f, .17f, .495f, .285f) + pair("bi", false, .18f, .245f, .28f, .38f, true) +
        pair("fore", false, .13f, .43f, .24f, .6f, true) + listOf(Region("abs", false, Rect(.4f, .3f, .6f, .49f))) + pair("obl", false, .325f, .31f, .395f, .5f) +
        pair("quads", false, .325f, .54f, .485f, .75f, true) + pair("calves", false, .345f, .79f, .465f, .93f, true) +
        listOf(Region("traps", true, Rect(.37f, .13f, .63f, .25f))) + pair("rdelt", true, .21f, .15f, .33f, .225f, true) +
        pair("sdelt", true, .16f, .16f, .22f, .245f, true) + pair("lats", true, .31f, .25f, .45f, .42f) +
        listOf(Region("lowback", true, Rect(.42f, .38f, .58f, .5f))) + pair("tri", true, .18f, .235f, .28f, .38f, true) +
        pair("fore", true, .13f, .43f, .24f, .6f, true) + pair("glutes", true, .325f, .5f, .49f, .6f, true) +
        pair("hams", true, .33f, .61f, .48f, .77f, true) + pair("calves", true, .34f, .79f, .47f, .93f, true)
}

@Composable
fun MuscleMapCard(tick: Int) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    var period by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf<String?>(null) }
    val today = LocalDate.now()
    val sets = remember(tick, period) {
        if (period == 0) GymStats.muscleSets(ctx, GymStats.weekOf(today), today)
        else GymStats.muscleSets(ctx, GymStats.weekOf(today).minusWeeks(4), GymStats.weekOf(today).minusDays(1)).mapValues { it.value / 4.0 }
    }
    val lifts = remember(tick) { GymStats.compute(ctx).lifts }
    val base = if (pal.dark) Color(0x22FFFFFF) else Color(0xFFE9DCDF)
    val wine = Wine2; val gold = Gold; val ink = Ink
    fun col(v: Double) = when { v <= 0.01 -> base; v < 4 -> wine.copy(alpha = .3f); v < 10 -> wine.copy(alpha = .6f); v <= 20 -> wine; else -> gold }
    CardBox("Mapa mięśni", "serie na partię") {
        Segmented(listOf("Ten tydzień", "Średnio z 4 tyg."), period) { period = it }
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(280.dp).pointerInput(Unit) {
            detectTapGestures { p ->
                val half = size.width / 2f
                val back = p.x > half
                val fx = (p.x - if (back) half else 0f) / half; val fy = p.y / size.height
                sel = REGIONS.firstOrNull { it.back == back && it.r.contains(Offset(fx, fy)) }?.m ?: sel
            }
        }) {
            val half = size.width / 2f; val h = size.height
            for (back in listOf(false, true)) {
                val ox = if (back) half else 0f
                fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float) =
                    drawRoundRect(base, Offset(ox + l * half, t * h), Size((r - l) * half, (b - t) * h), CornerRadius(rad, rad))
                drawCircle(base, h * .055f, Offset(ox + .5f * half, h * .07f))
                rr(.3f, .13f, .7f, .52f, 30f); rr(.16f, .14f, .3f, .42f, 26f); rr(.7f, .14f, .84f, .42f, 26f)
                rr(.12f, .4f, .26f, .63f, 22f); rr(.74f, .4f, .88f, .63f, 22f)
                rr(.31f, .5f, .495f, .96f, 26f); rr(.505f, .5f, .69f, .96f, 26f)
                REGIONS.filter { it.back == back }.forEach { g ->
                    val c = col(sets[g.m] ?: 0.0)
                    val tl = Offset(ox + g.r.left * half, g.r.top * h); val sz = Size(g.r.width * half, g.r.height * h)
                    if (g.oval) drawOval(c, tl, sz) else drawRoundRect(c, tl, sz, CornerRadius(12f, 12f))
                    if (g.m == sel) { if (g.oval) drawOval(ink, tl, sz, style = Stroke(4f)) else drawRoundRect(ink, tl, sz, CornerRadius(12f, 12f), style = Stroke(4f)) }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text("przód", fontSize = 11.sp, color = Mute, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("tył", fontSize = 11.sp, color = Mute, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        }
        Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(base to "0", wine.copy(alpha = .3f) to "1–3", wine.copy(alpha = .6f) to "4–9", wine to "10–20 (optimum)", gold to "20+").forEach { (c, t) ->
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c)); Text(" $t", fontSize = 11.sp, color = Soft) }
            }
        }
        P("Dotknij partii, żeby zobaczyć, ile serii dostała i które ćwiczenia ją budują.", Mute, 11)
        sel?.let { m ->
            val v = sets[m] ?: 0.0
            Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WineL.copy(alpha = if (pal.dark) .2f else .5f)).padding(12.dp)) {
                B(Catalog.muscleName[m] ?: m, 16)
                P(String.format(PLG, "%.1f", v) + " serii " + (if (period == 0) "w tym tygodniu" else "tygodniowo (średnio)") + " · zalecane 10–20" +
                    when { v < 4 -> " — za mało"; v < 10 -> " — trochę mało"; v <= 20 -> " — w sam raz"; else -> " — bardzo dużo" }, size = 12)
                Text("Najmocniej pracuje w:", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 6.dp))
                Catalog.all.filter { (it.mus[m] ?: 0.0) >= .2 && it.cat != "Cardio" }.sortedByDescending { it.mus[m] }.take(6).forEach { e ->
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExIcon(e.id, 30.dp)
                        Text(Math.round((e.mus[m] ?: 0.0) * 100).toString() + "%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Wine, modifier = Modifier.padding(start = 8.dp).width(40.dp))
                        Text(e.name, fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        lifts[e.id]?.let { LevelChip(it.level, GymStats.eliteOver(e, it.value), small = true) }
                    }
                }
            }
        }
    }
}

/* ---------- wszystkie ćwiczenia z levelami ---------- */
@Composable
fun AllLiftsCard(tick: Int) {
    val ctx = LocalContext.current
    val r = remember(tick) { GymStats.compute(ctx) }
    var open by remember { mutableStateOf<String?>(null) }
    var openEx by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<String?>(null) }
    detail?.let { ExerciseDetail(it, onDismiss = { detail = null }) }
    CardBox("Partie i ćwiczenia", "level 1–10") {
        P("Level 2 = pierwsze kroki, 6 = solidny średniozaawansowany, 10 = poziom zawodnika. Wyżej — 👑 Elita.", Mute, 12)
        Catalog.cats.filter { it != "Cardio" }.forEach { cat ->
            val lvl = r.cats[cat]
            val inCat = r.lifts.values.filter { it.ex?.cat == cat }.sortedByDescending { it.level ?: 0.0 }
            Column(Modifier.fillMaxWidth().clickable { open = if (open == cat) null else cat }.padding(vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (open == cat) "▾ " else "▸ ") + cat, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, modifier = Modifier.width(100.dp))
                    LevelBar(lvl, Modifier.weight(1f))
                    Box(Modifier.width(80.dp), contentAlignment = Alignment.CenterEnd) { LevelChip(lvl, small = true) }
                }
            }
            if (open == cat) {
                if (inCat.isEmpty()) P("Brak wyników w tej kategorii.", Mute, 12)
                inCat.forEach { l ->
                    val elite = (l.level ?: 0.0) >= 10
                    Column(Modifier.padding(start = 10.dp, bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (elite) ELITE_BG else Color.Transparent)
                        .clickable { openEx = if (openEx == l.id) null else l.id }.padding(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExIcon(l.id, 32.dp, elite)
                            Text(l.ex?.name ?: l.id, fontSize = 13.sp, color = if (elite) ELITE_INK else Ink, modifier = Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            LevelChip(l.level, GymStats.eliteOver(l.ex, l.value), small = true)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                            Text("najlepiej " + l.bestLabel, fontSize = 11.sp, color = Soft, modifier = Modifier.weight(1f))
                            CmpArrow(l.cmp, compact = true)
                        }
                        if (openEx == l.id) {
                            MuscleBars(l.ex); if (l.days.isNotEmpty()) KgChart(l.days.takeLast(12))
                            Text("Opis i progi leveli ›", color = Wine, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp).clickable { detail = l.id })
                        }
                    }
                }
            }
        }
    }
}

/* ---------- ranking znajomych ---------- */
@Composable
fun RankingCard(changed: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var share by remember { mutableStateOf(Store(ctx).profile()?.share ?: false) }
    var rows by remember { mutableStateOf<JSONArray?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ver by remember { mutableIntStateOf(0) }
    LaunchedEffect(share, ver) { if (share) { rows = null; Repo.syncGym(ctx); rows = Repo.ranking(ctx) } }
    CardBox("Ranking znajomych", "level siły") {
        if (!share) {
            P("Porównaj się z kumplami. Ranking liczy siłę względem masy ciała, więc lżejszy i cięższy mają równe szanse. Widać tylko imię, rangę, level, liczbę treningów i rekordów — bez ciężarów i wagi. Widzisz w nim siebie i znajomych, którzy też dołączyli.", size = 13)
            Button(onClick = { busy = true; scope.launch { Repo.saveProfile(ctx, JSONObject().put("share_gym", true)); share = true; busy = false } }, enabled = !busy, modifier = Modifier.padding(top = 8.dp)) { Text("Dołącz do rankingu") }
            return@CardBox
        }
        val a = rows
        if (a == null) P("Ładuję…", Mute, 12)
        else if (a.length() <= 1) P("Na razie jesteś tu sam. Dodaj znajomych kodem powyżej — pojawią się tu, gdy też dołączą do rankingu.", size = 13)
        if (a != null) for (i in 0 until a.length()) {
            val o = a.getJSONObject(i); val st = o.optJSONObject("stats") ?: JSONObject(); val me = o.optBoolean("me")
            val lv = if (st.has("level") && !st.isNull("level")) st.optDouble("level") else null
            val elite = (lv ?: 0.0) >= 10
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp))
                .background(if (elite) ELITE_BG else if (me) WineL.copy(alpha = .6f) else Color.Transparent)
                .clickable { o.optString("friend_code").takeIf { it.isNotBlank() && it != "null" }?.let { ProfileNav.code.value = it } }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "${i + 1}." }, fontSize = 18.sp, modifier = Modifier.width(30.dp))
                Avatar(o.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }, o.optString("name"), 40.dp, elite)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(o.optString("name").ifBlank { "Bez imienia" } + if (me) " (Ty)" else "", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (elite) ELITE_INK else Ink)
                    Text(st.optString("title", "Bez wyników") + (if (st.optBoolean("cali")) " · 🤸 Kalistenik" else "") + " · ${st.optInt("workouts30")} treningów / 30 dni · ${st.optInt("prs")} rekordów", fontSize = 11.sp, color = Soft)
                }
                LevelChip(lv)
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("↻ Odśwież", color = Wine, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { ver++ })
            Text("Ukryj mnie w rankingu", color = Mute, fontSize = 12.sp, modifier = Modifier.clickable {
                scope.launch { Repo.saveProfile(ctx, JSONObject().put("share_gym", false)); share = false; rows = null }
            })
        }
        P("Wyniki aktualizują się od razu po każdej serii — wystarczy odświeżyć.", Mute, 11)
    }
}

/* ---------- plan ---------- */
@Composable
fun GymPlanCard(openSettings: () -> Unit, changedPlan: () -> Unit = {}) {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    var open by remember { mutableStateOf<String?>(null) }
    var tipsOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    if (editing) PlanEditor { editing = false; changedPlan() }
    CardBox("Twój plan", "zmień →") {
        if (plan.isEmpty) P("Nie masz planu — dodajesz ćwiczenia w dniu treningu. Gotowe plany na 3, 4 i 5 dni wybierzesz w Ustawieniach.", size = 13)
        plan.workouts.values.forEach { w ->
            Column(Modifier.fillMaxWidth().clickable { open = if (open == w.id) null else w.id }.padding(vertical = 7.dp)) {
                Text((if (open == w.id) "▾ " else "▸ ") + w.name + (if (w.focus.isNotBlank()) " · " + w.focus else ""), fontSize = 14.sp, color = Ink, fontWeight = FontWeight.SemiBold)
                if (open == w.id) w.ex.forEach { x ->
                    Row(Modifier.padding(start = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExIcon(x.id, 32.dp)
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(x.n, fontSize = 13.sp, color = Ink, fontWeight = FontWeight.SemiBold)
                            Text("${x.s} × ${x.r} · przerwa ${x.rest}", fontSize = 12.sp, color = Soft)
                        }
                    }
                }
            }
        }
        if (plan.tips.isNotEmpty()) {
            Text(if (tipsOpen) "▾ Wskazówki" else "▸ Wskazówki", fontSize = 13.sp, color = Wine, modifier = Modifier.padding(top = 6.dp).clickable { tipsOpen = !tipsOpen })
            if (tipsOpen) plan.tips.forEach { P("• $it", size = 13) }
        }
        if (!plan.isEmpty) Text("✎ Edytuj plan (ćwiczenia, kolejność, serie)", color = Wine, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp).clickable { editing = true })
        Text("Gotowe plany, dni treningowe i kluczowe ćwiczenia zmienisz w Ustawieniach", color = Mute, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp).clickable { openSettings() })
    }
}


/* ---------- wejście do atlasu ćwiczeń ---------- */
@Composable
fun AtlasCard() {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LocalPal.current.card).clickable { open = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        ExIcon("deadlift", 46.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("Atlas ćwiczeń", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("${Catalog.all.size} ćwiczeń · szukaj po nazwie, partii, sprzęcie lub stylu (trójbój, kalistenika, siła)", fontSize = 12.sp, color = Soft)
        }
        Text("›", fontSize = 24.sp, color = Mute)
    }
    if (open) ExercisePicker(browse = true, onDismiss = { open = false })
}


/* ---------- edytor planu na stałe ---------- */
private val RESTS = listOf("60 s", "90 s", "2 min", "2–3 min", "3–5 min")

@Composable
fun PlanEditor(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val gym = remember { JSONObject((Store(ctx).profile()?.gym ?: JSONObject()).toString()) }
    val wo = remember { gym.optJSONObject("workouts") ?: JSONObject() }
    val keys = remember { wo.keys().asSequence().toList() }
    var cur by remember { mutableStateOf(keys.firstOrNull() ?: "") }
    var ver by remember { mutableIntStateOf(0) }
    var dirty by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf<Int?>(null) }   // -1 = dodaj, i = zamień
    var msg by remember { mutableStateOf<String?>(null) }
    fun exArr(): JSONArray = wo.optJSONObject(cur)?.optJSONArray("ex") ?: JSONArray().also { wo.optJSONObject(cur)?.put("ex", it) }
    fun list(): List<JSONObject> { val a = exArr(); return (0 until a.length()).map { a.getJSONObject(it) } }
    fun setList(l: List<JSONObject>) { wo.optJSONObject(cur)?.put("ex", JSONArray(l)); dirty = true; ver++ }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(if (pal.dark) Color(0xFF14101A) else Color(0xFFF7F1F2)).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Edytuj plan", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.weight(1f))
                Text("✕", fontSize = 22.sp, color = Soft, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onClose() }.padding(10.dp))
            }
            if (keys.isEmpty()) { P("Nie masz planu. Wybierz gotowy plan w Ustawieniach.", size = 14); return@Column }
            FilterChipRow(keys.map { it to (wo.optJSONObject(it)?.optString("name", it) ?: it) }, cur) { cur = it; ver++ }
            P("Zmiany dotyczą wszystkich przyszłych treningów „" + (wo.optJSONObject(cur)?.optString("name") ?: "") + "”. Strzałkami zmieniasz kolejność, dotknięcie otwiera szczegóły.", Mute, 12)
            key(cur, ver) {
                val l = list()
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
                    l.forEachIndexed { i, e ->
                        val id = e.optString("id")
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(16.dp)).background(pal.card).clickable { edit = i }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            ExIcon(id, 42.dp)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(Catalog.name(id), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${e.optInt("s", 3)} × ${e.optString("r", "8–12")} · przerwa ${e.optString("rest", "90 s")}", fontSize = 12.sp, color = Soft)
                            }
                            Text("▲", color = if (i > 0) Wine else Mute.copy(alpha = .3f), fontSize = 16.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = i > 0) {
                                setList(l.toMutableList().also { m -> val t = m[i]; m[i] = m[i - 1]; m[i - 1] = t }) }.padding(8.dp))
                            Text("▼", color = if (i < l.size - 1) Wine else Mute.copy(alpha = .3f), fontSize = 16.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = i < l.size - 1) {
                                setList(l.toMutableList().also { m -> val t = m[i]; m[i] = m[i + 1]; m[i + 1] = t }) }.padding(8.dp))
                        }
                    }
                    Text("+ Dodaj ćwiczenie do planu", color = Wine, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp).clickable { picking = -1 })
                }
                edit?.let { i -> l.getOrNull(i)?.let { e ->
                    var sets by remember(i, ver) { mutableIntStateOf(e.optInt("s", 3)) }
                    var reps by remember(i, ver) { mutableStateOf(e.optString("r", "8–12")) }
                    var rest by remember(i, ver) { mutableStateOf(e.optString("rest", "90 s")) }
                    AlertDialog(onDismissRequest = { edit = null },
                        title = { Text(Catalog.name(e.optString("id"))) },
                        text = {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Serie", fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
                                    Text("−", fontSize = 24.sp, color = Wine, modifier = Modifier.clickable { sets = (sets - 1).coerceAtLeast(1) }.padding(horizontal = 14.dp))
                                    Text("$sets", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
                                    Text("+", fontSize = 24.sp, color = Wine, modifier = Modifier.clickable { sets = (sets + 1).coerceAtMost(10) }.padding(horizontal = 14.dp))
                                }
                                OutlinedTextField(reps, { reps = it.take(12) }, singleLine = true, label = { Text("Powtórzenia, np. 8–12 albo 5") }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                                Text("Przerwa", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                                FilterChipRow(RESTS.map { it to it }, rest) { rest = it }
                                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text("⇄ Zamień ćwiczenie", color = Wine, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { picking = i; edit = null })
                                    Text("🗑 Usuń z planu", color = Down, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { setList(l.filterIndexed { j, _ -> j != i }); edit = null })
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { e.put("s", sets).put("r", reps.ifBlank { "8–12" }).put("rest", rest); setList(l); edit = null }) { Text("OK") } },
                        dismissButton = { TextButton(onClick = { edit = null }) { Text("Anuluj") } })
                } }
            }
            msg?.let { P(it, Down, 12) }
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) { Text("Anuluj") }
                Button(onClick = {
                    gym.put("workouts", wo)
                    scope.launch { msg = Repo.saveProfile(ctx, JSONObject().put("gym", gym)); if (msg == null) onClose() }
                }, enabled = dirty, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) { Text("Zapisz plan", fontWeight = FontWeight.Bold) }
            }
        }
        picking?.let { pi ->
            ExercisePicker(onDismiss = { picking = null }, onPick = { nid ->
                val l = list().toMutableList()
                if (pi < 0) l.add(JSONObject().put("id", nid).put("s", 3).put("r", "8–12").put("rest", "90 s"))
                else l.getOrNull(pi)?.let { old -> l[pi] = JSONObject(old.toString()).put("id", nid).also { it.remove("n"); it.remove("alt") } }
                setList(l); picking = null
            })
        }
    }
}
