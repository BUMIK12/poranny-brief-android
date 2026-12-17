package pl.kacper.brief

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val PLG = Locale("pl", "PL")

/* =====================================================================
   SILNIK: rekordy, porównania tydzień do tygodnia, XP, levele, odznaki
   ===================================================================== */
class Cmp(val prev: String, val cur: String, val pct: Double?, val dReps: Int?, val dir: Int)
class Lift(val id: String, val ex: Ex?, val best: Double, val bestLabel: String, val cmp: Cmp?, val days: List<Pair<LocalDate, Double>>)
class Badge(val icon: String, val name: String, val desc: String, val got: Boolean)

class GymResult(
    val xp: Int, val level: Int, val title: String, val into: Int, val need: Int,
    val workouts: Int, val prs: Int, val sets: Int, val streak: Int, val weekSets: Int,
    val cats: Map<String, Int>, val lifts: Map<String, Lift>, val badges: List<Badge>
) {
    fun summary(): JSONObject = JSONObject().put("xp", xp).put("level", level).put("title", title)
        .put("workouts", workouts).put("prs", prs).put("streak", streak).put("weekSets", weekSets)
        .put("cats", JSONObject(cats.filterValues { it > 0 }))
}

object GymStats {
    fun score(st: SetE, kind: String): Double = when (kind) {
        "w" -> { val kg = st.kg ?: 0.0; val r = st.r; if (kg <= 0) 0.0 else if (r == null || r <= 1) kg else kg * (1 + r.coerceAtMost(15) / 30.0) }
        else -> (st.r ?: 0).toDouble()
    }

    fun label(st: SetE?, kind: String): String {
        if (st == null) return "–"
        return when (kind) {
            "w" -> fmtKg(st.kg ?: 0.0) + " kg" + (st.r?.let { " × $it" } ?: "")
            "t" -> secs(st.r ?: 0)
            else -> (st.r?.let { "$it powt." } ?: "–") + (st.kg?.takeIf { it > 0 }?.let { " +" + fmtKg(it) + " kg" } ?: "")
        }
    }

    fun secs(s: Int) = if (s >= 60) "${s / 60} min" + (if (s % 60 > 0) " ${s % 60} s" else "") else "$s s"

    /** Najlepsza seria dnia: dla ciężaru — najcięższa (przy remisie więcej powtórzeń), dla reszty — najwięcej powtórzeń/sekund. */
    fun top(sets: List<SetE>, kind: String): SetE? = if (kind == "w")
        sets.filter { (it.kg ?: 0.0) > 0 }.maxWithOrNull(compareBy<SetE>({ it.kg ?: 0.0 }, { it.r ?: 0 }))
    else sets.maxByOrNull { it.r ?: 0 }

    fun weekOf(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun compare(prev: SetE?, cur: SetE?, kind: String): Cmp? {
        if (prev == null || cur == null) return null
        val pl = label(prev, kind); val cl = label(cur, kind)
        return if (kind == "w") {
            val a = prev.kg ?: 0.0; val b = cur.kg ?: 0.0
            if (a <= 0) return null
            val pct = (b - a) / a * 100
            if (kotlin.math.abs(pct) < 0.05) { val dr = (cur.r ?: 0) - (prev.r ?: 0); Cmp(pl, cl, 0.0, if (prev.r != null && cur.r != null) dr else null, dr.sign()) }
            else Cmp(pl, cl, pct, null, if (pct > 0) 1 else -1)
        } else {
            val a = (prev.r ?: 0).toDouble(); val b = (cur.r ?: 0).toDouble()
            if (a <= 0) return null
            val pct = (b - a) / a * 100
            Cmp(pl, cl, pct, null, if (pct > 0.05) 1 else if (pct < -0.05) -1 else 0)
        }
    }
    private fun Int.sign() = if (this > 0) 1 else if (this < 0) -1 else 0

    fun compute(ctx: Context): GymResult {
        val hist = Repo.history(ctx)
        val done = Repo.doneDays(ctx)
        val bw = Repo.bodyWeight(ctx).coerceAtLeast(30.0)
        val plan = GymPlan.get(ctx)
        var prs = 0; var sets = 0; var weekSets = 0
        val thisWeek = weekOf(LocalDate.now())
        val lifts = HashMap<String, Lift>()
        val cats = HashMap<String, Int>()
        var club100 = false
        hist.forEach { (id, days) ->
            val ex = Catalog.get(id); val kind = ex?.kind ?: "w"
            var run = 0.0; var best = 0.0; var bestSet: SetE? = null
            val pts = ArrayList<Pair<LocalDate, Double>>()
            val byWeek = LinkedHashMap<LocalDate, SetE>()
            days.forEach { (d, list) ->
                sets += list.size
                if (weekOf(d) == thisWeek) weekSets += list.size
                if (kind == "w" && list.any { (it.kg ?: 0.0) >= 100 }) club100 = true
                val dayBest = list.maxOf { score(it, kind) }
                if (run > 0 && dayBest > run + 1e-9) prs++
                if (dayBest > run) run = dayBest
                if (dayBest > best) { best = dayBest; bestSet = list.maxByOrNull { score(it, kind) } }
                val t = top(list, kind)
                if (t != null) {
                    pts.add(d to (if (kind == "w") t.kg ?: 0.0 else (t.r ?: 0).toDouble()))
                    val w = weekOf(d); val cur = byWeek[w]
                    if (cur == null || score(t, kind) > score(cur, kind) || (kind == "w" && (t.kg ?: 0.0) > (cur.kg ?: 0.0))) byWeek[w] = t
                }
            }
            val wk = byWeek.keys.sorted()
            val cmp = if (wk.size >= 2) compare(byWeek[wk[wk.size - 2]], byWeek[wk.last()], kind) else null
            lifts[id] = Lift(id, ex, best, label(bestSet, kind), cmp, pts)
            if (ex != null && best > 0) {
                val ratio = when (kind) { "w" -> best / bw / ex.std; else -> best / ex.std }
                val lvl = (1 + Math.floor(ratio * 9)).toInt().coerceIn(1, 10)
                cats[ex.cat] = maxOf(cats[ex.cat] ?: 0, lvl)
            }
        }
        // tygodnie aktywne i seria tygodni
        val perWeek = done.groupingBy { weekOf(it) }.eachCount()
        val goal = if (plan.daysPerWeek >= 2) 2 else 1
        val active = perWeek.count { it.value >= goal }
        var streak = 0; var w = thisWeek
        if ((perWeek[w] ?: 0) < goal) w = w.minusWeeks(1)
        while ((perWeek[w] ?: 0) >= goal) { streak++; w = w.minusWeeks(1) }
        val xp = done.size * 100 + sets * 10 + prs * 50 + active * 75
        var lvl = 1; var rem = xp; var need = 300
        while (rem >= need) { rem -= need; lvl++; need += 150 }
        val title = when { lvl <= 2 -> "Nowicjusz"; lvl <= 4 -> "Bywalec"; lvl <= 7 -> "Zawodnik"; lvl <= 11 -> "Maszyna"; lvl <= 15 -> "Bestia"; else -> "Legenda" }
        val benchTop = hist["bench"]?.flatMap { it.second }?.maxOfOrNull { it.kg ?: 0.0 } ?: 0.0
        val badges = listOf(
            Badge("🏁", "Pierwszy trening", "Zalicz pierwszy trening", done.isNotEmpty()),
            Badge("🔟", "10 treningów", "Zalicz 10 treningów", done.size >= 10),
            Badge("💪", "25 treningów", "Zalicz 25 treningów", done.size >= 25),
            Badge("🏆", "Pierwszy rekord", "Pobij swój wynik", prs >= 1),
            Badge("👑", "10 rekordów", "Pobij swoje wyniki 10 razy", prs >= 10),
            Badge("🔥", "4 tygodnie", "4 tygodnie z rzędu bez opuszczania", streak >= 4),
            Badge("⚖️", "Ława = masa ciała", "Wyciśnij na płaskiej tyle, ile ważysz", benchTop >= bw),
            Badge("💯", "Klub 100 kg", "Zrób serię z co najmniej 100 kg", club100),
            Badge("📈", "500 serii", "Zapisz 500 serii", sets >= 500)
        )
        return GymResult(xp, lvl, title, rem, need, done.size, prs, sets, streak, weekSets, cats, lifts, badges)
    }
}

/* =====================================================================
   UI
   ===================================================================== */
fun LazyListScope.gymTab(tick: Int, changed: () -> Unit, openSettings: () -> Unit) {
    item(key = "g-lvl-$tick") { LevelCard(tick) }
    item(key = "g-today-$tick") { GymWorkoutCard(changed) }
    item(key = "g-key-$tick") { KeyLiftsCard(tick, changed) }
    item(key = "g-cats-$tick") { CategoriesCard(tick) }
    item(key = "g-cal-$tick") { GymCalendarCard() }
    item(key = "g-w-$tick") { WeightCard(changed) }
    item(key = "g-badges-$tick") { BadgesCard(tick) }
    item(key = "g-rank-$tick") { RankingCard(changed) }
    item(key = "g-plan-$tick") { GymPlanCard(openSettings) }
}

@Composable
fun LevelCard(tick: Int) {
    val ctx = LocalContext.current
    val r = remember(tick) { GymStats.compute(ctx) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(HeroBrush).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(62.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF)).border(2.dp, Color(0x88FFFFFF), RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("LVL", color = Color.White.copy(alpha = .8f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text("${r.level}", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 24.sp)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(r.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${r.xp} XP · do następnego poziomu ${r.need - r.into} XP", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth((r.into.toFloat() / r.need).coerceIn(.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Color.White))
                }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("${r.workouts}" to "treningów", "${r.prs}" to "rekordów", "${r.streak}" to "tyg. z rzędu", "${r.weekSets}" to "serii w tyg.").forEach { (v, l) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0x26FFFFFF)).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(l, color = Color.White.copy(alpha = .8f), fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        Text("XP: trening +100, seria +10, rekord +50, tydzień bez opuszczania +75", color = Color.White.copy(alpha = .65f), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

/* ---------- dzisiejszy trening z seriami ---------- */
@Composable
fun GymWorkoutCard(changed: () -> Unit, compactTitle: Boolean = false) {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    val today = LocalDate.now()
    var ver by remember { mutableIntStateOf(0) }
    val w = plan.workoutFor(today)
    val extras = remember(ver) { Repo.extras(ctx, today) }
    val done = remember(ver) { Repo.isDone(ctx, today) }
    val ids = (w?.ex?.map { it.id } ?: emptyList()) + extras.filter { e -> w?.ex?.none { it.id == e } ?: true }
    val logged = remember(ver) { ids.count { Repo.sets(ctx, today, it).isNotEmpty() } }
    var picking by remember { mutableStateOf(false) }
    val title = when { w != null -> (if (done) "✓ " else "Dziś: ") + w.name; extras.isNotEmpty() -> "Dodatkowy trening"; else -> "Dziś odpoczynek" }
    CardBox(if (compactTitle) "Siłownia" else "Trening na dziś", if (ids.isNotEmpty()) "$logged/${ids.size} ćwiczeń" else null) {
        B(title, 20)
        if (w != null) P(w.focus + (if (w.time.isNotBlank()) " · " + w.time else ""), size = 13)
        else plan.next(today.plusDays(1))?.let { (d, nw) -> P("Następny: " + d.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLG)) + " – " + nw.name, size = 13) }
        plan.notes[today]?.let { P("📌 $it", Gold, 12) }
        if (ids.isNotEmpty()) {
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(WineL)) {
                Box(Modifier.fillMaxWidth((logged.toFloat() / ids.size).coerceAtLeast(.02f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(if (logged == ids.size) Up else Wine2))
            }
        }
        if (compactTitle) {
            ids.forEach { id ->
                val n = Repo.sets(ctx, today, id).size
                val target = w?.ex?.firstOrNull { it.id == id }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (n > 0) "✓" else "○", color = if (n > 0) Up else Mute, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                    Text(Catalog.name(id), fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (n > 0) "$n serii" else target?.let { "${it.s} × ${it.r}" } ?: "", fontSize = 12.sp, color = Soft)
                }
            }
            if (ids.isNotEmpty()) P("Ciężary i powtórzenia wpisujesz w zakładce Siłownia.", Mute, 12)
        } else {
            ids.forEachIndexed { i, id ->
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = LocalPal.current.border)
                ExerciseLog(today, id, w?.ex?.firstOrNull { it.id == id }, i + 1, onChange = { ver++ }, onRemove = if (id in extras && w?.ex?.none { it.id == id } != false) ({ Repo.setExtras(ctx, today, extras - id); ver++; changed() }) else null)
            }
            Spacer(Modifier.height(8.dp))
            Text("+ Dodaj ćwiczenie", color = Wine, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { picking = true }.padding(vertical = 6.dp))
        }
        if (ids.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { Repo.setDone(ctx, today, !done); ver++; changed() },
                colors = if (done) ButtonDefaults.buttonColors(containerColor = Up.copy(alpha = .15f), contentColor = Up) else ButtonDefaults.buttonColors(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (done) "Trening zrobiony ✓ (cofnij)" else "Zakończ trening", fontWeight = FontWeight.Bold) }
        } else if (compactTitle) {
            Text("+ Dodatkowy trening", color = Wine, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp).clickable { picking = true })
        }
    }
    if (picking) ExercisePicker(onDismiss = { picking = false }) { id -> Repo.setExtras(ctx, today, (extras + id).distinct()); picking = false; ver++; changed() }
}

@Composable
fun ExerciseLog(day: LocalDate, id: String, target: Exercise?, nr: Int, onChange: () -> Unit, onRemove: (() -> Unit)?) {
    val ctx = LocalContext.current
    val ex = Catalog.get(id); val kind = ex?.kind ?: "w"
    var sets by remember(day, id) { mutableStateOf(Repo.sets(ctx, day, id)) }
    val last = remember(day, id) { Repo.lastBefore(ctx, day, id) }
    val prevBest = remember(day, id) { Repo.history(ctx)[id]?.filter { it.first.isBefore(day) }?.flatMap { it.second }?.maxOfOrNull { GymStats.score(it, kind) } ?: 0.0 }
    val nowBest = sets.maxOfOrNull { GymStats.score(it, kind) } ?: 0.0
    fun save(n: List<SetE>) { sets = n; Repo.setSets(ctx, day, id, n.filter { it.kg != null || it.r != null }); onChange() }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Num(nr); Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(ex?.name ?: id, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink)
                Text(listOfNotNull(ex?.cat, target?.let { "${it.s} × ${it.r}" }, target?.rest?.let { "przerwa $it" }).joinToString(" · "), fontSize = 12.sp, color = Soft)
            }
            if (prevBest > 0 && nowBest > prevBest) Pill("🏆 rekord", Up, Up.copy(alpha = .14f))
            if (onRemove != null) Text("✕", color = Mute, modifier = Modifier.padding(start = 6.dp).clickable { onRemove() }.padding(6.dp))
        }
        target?.alt?.let { P("Zamiennik: $it", Mute, 12) }
        last?.let { (d, l) -> P("Ostatnio (" + d.format(DateTimeFormatter.ofPattern("d.MM")) + "): " + l.joinToString(", ") { GymStats.label(it, kind).replace(" kg", "") }, Mute, 12) }
        val n = sets.size
        sets.forEachIndexed { i, st ->
            key("$id-$i-$n") { SetRow(i, st, kind, onChange = { v -> save(sets.toMutableList().also { it[i] = v }) }, onDelete = { save(sets.toMutableList().also { it.removeAt(i) }) }) }
        }
        Text("+ seria", color = Wine, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable {
            val base = sets.lastOrNull() ?: last?.second?.firstOrNull() ?: SetE(null, null)
            save(sets + SetE(base.kg, base.r))
        }.padding(vertical = 4.dp, horizontal = 2.dp))
    }
}

@Composable
fun SetRow(i: Int, st: SetE, kind: String, onChange: (SetE) -> Unit, onDelete: () -> Unit) {
    var kgT by remember { mutableStateOf(st.kg?.let { fmtKg(it) } ?: "") }
    var rT by remember { mutableStateOf(st.r?.toString() ?: "") }
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${i + 1}.", color = Soft, fontSize = 13.sp, modifier = Modifier.width(24.dp))
        if (kind != "t") {
            OutlinedTextField(kgT, { v -> kgT = v.filter { it.isDigit() || it == ',' || it == '.' }.take(6); onChange(SetE(kgT.replace(',', '.').toDoubleOrNull(), st.r)) },
                singleLine = true, placeholder = { Text(if (kind == "bw") "+kg" else "kg") }, suffix = { Text("kg", fontSize = 11.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(108.dp), textStyle = LocalTextStyle.current.copy(fontSize = 15.sp))
            Text(" × ", color = Soft)
        }
        OutlinedTextField(rT, { v -> rT = v.filter { it.isDigit() }.take(4); onChange(SetE(st.kg, rT.toIntOrNull())) },
            singleLine = true, placeholder = { Text(if (kind == "t") "sek." else "powt.") }, suffix = { if (kind == "t") Text("s", fontSize = 11.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(if (kind == "t") 110.dp else 88.dp), textStyle = LocalTextStyle.current.copy(fontSize = 15.sp))
        Spacer(Modifier.weight(1f))
        Text("✕", color = Mute, modifier = Modifier.clickable { onDelete() }.padding(8.dp))
    }
}

/* ---------- strzałka: poprzedni tydzień → ten tydzień ---------- */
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

/* ---------- 5 kluczowych ćwiczeń ---------- */
@Composable
fun KeyLiftsCard(tick: Int, changed: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val r = remember(tick) { GymStats.compute(ctx) }
    var keys by remember { mutableStateOf(Store(ctx).profile()?.keyLifts ?: emptyList()) }
    var editing by remember { mutableStateOf(false) }
    CardBox("Kluczowe ćwiczenia", "edytuj") {
        if (keys.isEmpty()) P("Wybierz do 5 ćwiczeń, na których najbardziej Ci zależy — zobaczysz tu ich postęp tydzień do tygodnia.", size = 13)
        keys.forEach { id ->
            val l = r.lifts[id]
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("★ ", color = Gold, fontSize = 14.sp)
                    Text(Catalog.name(id), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (l != null) "max " + l.bestLabel else "brak wyników", fontSize = 11.sp, color = Soft)
                }
                Box(Modifier.padding(start = 18.dp, top = 3.dp)) { if (l != null) CmpArrow(l.cmp) else Text("Zapisz serie, a pojawi się porównanie.", fontSize = 11.sp, color = Mute) }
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

/* ---------- kategorie z levelami ---------- */
@Composable
fun CategoriesCard(tick: Int) {
    val ctx = LocalContext.current
    val r = remember(tick) { GymStats.compute(ctx) }
    var open by remember { mutableStateOf<String?>(null) }
    var openEx by remember { mutableStateOf<String?>(null) }
    CardBox("Kategorie i levele", "1–10") {
        P("Level kategorii rośnie z siłą względem Twojej masy ciała (10 = poziom zaawansowany).", Mute, 12)
        Catalog.cats.forEach { cat ->
            val lvl = r.cats[cat] ?: 0
            val inCat = r.lifts.values.filter { it.ex?.cat == cat }.sortedByDescending { it.days.size }
            Column(Modifier.fillMaxWidth().clickable { open = if (open == cat) null else cat }.padding(vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (open == cat) "▾ " else "▸ ") + cat, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, modifier = Modifier.width(110.dp))
                    Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)).background(WineL)) {
                        Box(Modifier.fillMaxWidth((lvl / 10f).coerceAtLeast(if (lvl > 0) .06f else 0f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(Wine2, Gold))))
                    }
                    Text(if (lvl > 0) "  lvl $lvl" else "  –", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (lvl > 0) Wine else Mute, modifier = Modifier.width(52.dp))
                }
            }
            if (open == cat) {
                if (inCat.isEmpty()) P("Brak wyników w tej kategorii.", Mute, 12)
                inCat.forEach { l ->
                    Column(Modifier.padding(start = 12.dp, bottom = 6.dp).clickable { openEx = if (openEx == l.id) null else l.id }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(l.ex?.name ?: l.id, fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            CmpArrow(l.cmp, compact = true)
                        }
                        Text("max " + l.bestLabel + " · " + l.days.size + " treningów", fontSize = 11.sp, color = Soft)
                        if (openEx == l.id && l.days.size >= 1) KgChart(l.days.takeLast(12))
                    }
                }
            }
        }
    }
}

/* ---------- odznaki ---------- */
@Composable
fun BadgesCard(tick: Int) {
    val ctx = LocalContext.current
    val r = remember(tick) { GymStats.compute(ctx) }
    val pal = LocalPal.current
    CardBox("Odznaki", "${r.badges.count { it.got }}/${r.badges.size}") {
        r.badges.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                row.forEach { b ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (b.got) Gold.copy(alpha = .16f) else (if (pal.dark) Color(0x0DFFFFFF) else Color(0x59FFFFFF)))
                            .border(1.dp, if (b.got) Gold.copy(alpha = .6f) else pal.border, RoundedCornerShape(14.dp)).padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(if (b.got) b.icon else "🔒", fontSize = 22.sp)
                        Text(b.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (b.got) Ink else Mute, textAlign = TextAlign.Center, maxLines = 2)
                        Text(b.desc, fontSize = 9.sp, color = Mute, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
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
    LaunchedEffect(share) { if (share) { Repo.syncGym(ctx); rows = Repo.ranking(ctx) } }
    CardBox("Ranking znajomych", "XP") {
        if (!share) {
            P("Porównaj się z kumplami. W rankingu widać tylko imię, level, XP, liczbę treningów i rekordów — nie Twoje ciężary ani wagę. Ranking widzą tylko osoby, które też dołączyły.", size = 13)
            Button(onClick = { busy = true; scope.launch { Repo.saveProfile(ctx, JSONObject().put("share_gym", true)); share = true; busy = false } }, enabled = !busy, modifier = Modifier.padding(top = 8.dp)) { Text("Dołącz do rankingu") }
            return@CardBox
        }
        val a = rows
        if (a == null) P("Ładuję…", Mute, 12)
        else if (a.length() <= 1) P("Na razie jesteś tu sam. Ranking zapełni się, gdy koledzy też dołączą.", size = 13)
        if (a != null) for (i in 0 until a.length()) {
            val o = a.getJSONObject(i); val st = o.optJSONObject("stats") ?: JSONObject(); val me = o.optBoolean("me")
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(if (me) WineL.copy(alpha = .6f) else Color.Transparent).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "${i + 1}." }, fontSize = 18.sp, modifier = Modifier.width(34.dp))
                Column(Modifier.weight(1f)) {
                    Text(o.optString("name").ifBlank { "Bez imienia" } + if (me) " (Ty)" else "", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                    Text("lvl ${st.optInt("level", 1)} · ${st.optString("title", "Nowicjusz")} · ${st.optInt("workouts")} treningów · ${st.optInt("prs")} rekordów", fontSize = 11.sp, color = Soft)
                }
                Text("${st.optInt("xp")} XP", fontWeight = FontWeight.Bold, color = Wine, fontSize = 14.sp)
            }
        }
        Text("Ukryj mnie w rankingu", color = Mute, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp).clickable {
            scope.launch { Repo.saveProfile(ctx, JSONObject().put("share_gym", false)); share = false; rows = null }
        })
    }
}

/* ---------- plan ---------- */
@Composable
fun GymPlanCard(openSettings: () -> Unit) {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    var open by remember { mutableStateOf<String?>(null) }
    CardBox("Twój plan", "zmień →") {
        if (plan.isEmpty) P("Nie masz planu — dodajesz ćwiczenia w dniu treningu. Gotowy plan wybierzesz w Ustawieniach.", size = 13)
        plan.workouts.values.forEach { w ->
            Column(Modifier.fillMaxWidth().clickable { open = if (open == w.id) null else w.id }.padding(vertical = 7.dp)) {
                Text((if (open == w.id) "▾ " else "▸ ") + w.name + (if (w.focus.isNotBlank()) " · " + w.focus else ""), fontSize = 14.sp, color = Ink, fontWeight = FontWeight.SemiBold)
                if (open == w.id) w.ex.forEachIndexed { i, x -> Text("${i + 1}. ${x.n} — ${x.s} × ${x.r}, przerwa ${x.rest}", fontSize = 13.sp, color = Soft, modifier = Modifier.padding(start = 16.dp, top = 3.dp)) }
            }
        }
        if (plan.tips.isNotEmpty()) {
            var tipsOpen by remember { mutableStateOf(false) }
            Text(if (tipsOpen) "▾ Wskazówki" else "▸ Wskazówki", fontSize = 13.sp, color = Wine, modifier = Modifier.padding(top = 6.dp).clickable { tipsOpen = !tipsOpen })
            if (tipsOpen) plan.tips.forEach { P("• $it", size = 13) }
        }
        Text("Zmień plan, dni lub kluczowe ćwiczenia w Ustawieniach", color = Wine, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp).clickable { openSettings() })
    }
}

/* ---------- wybór ćwiczeń z katalogu ---------- */
@Composable
fun ExercisePicker(initial: List<String> = emptyList(), max: Int = 1, onDismiss: () -> Unit, onMulti: ((List<String>) -> Unit)? = null, onPick: ((String) -> Unit)? = null) {
    var cat by remember { mutableStateOf(Catalog.cats.first()) }
    var sel by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (max > 1) "Wybierz do $max ćwiczeń" else "Dodaj ćwiczenie") },
        text = {
            Column {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Catalog.cats.forEach { c ->
                        val on = c == cat
                        Text(c, fontSize = 13.sp, color = if (on) Color.White else Ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Wine2 else WineL.copy(alpha = .6f)).clickable { cat = c }.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
                Column(Modifier.padding(top = 10.dp).heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    Catalog.all.filter { it.cat == cat }.forEach { e ->
                        val on = e.id in sel
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                            if (max <= 1) onPick?.invoke(e.id)
                            else sel = if (on) sel - e.id else if (sel.size < max) sel + e.id else sel
                        }.padding(vertical = 10.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (max > 1) Text(if (on) "★" else "☆", color = if (on) Gold else Mute, fontSize = 18.sp, modifier = Modifier.width(28.dp))
                            Text(e.name, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
                            Text(when (e.kind) { "bw" -> "masa ciała"; "t" -> "czas"; else -> "" }, fontSize = 11.sp, color = Mute)
                        }
                    }
                }
                if (max > 1) Text("Wybrane: ${sel.size}/$max" + if (sel.isNotEmpty()) " — " + sel.joinToString(", ") { Catalog.name(it) } else "", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { if (max > 1) TextButton(onClick = { onMulti?.invoke(sel) }) { Text("Zapisz") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}
