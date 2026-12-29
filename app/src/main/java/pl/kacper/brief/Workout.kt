package pl.kacper.brief

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Przerwa z opisu planu: "2–3 min" -> 120 s, "60–90 s" -> 60 s. */
fun restSecs(s: String?): Int {
    if (s.isNullOrBlank()) return 90
    val n = Regex("\\d+(?:[.,]\\d+)?").find(s)?.value?.replace(',', '.')?.toDoubleOrNull() ?: return 90
    return (if (s.contains("min")) n * 60 else n).toInt().coerceIn(15, 600)
}

/** Górna granica zakresu powtórzeń: "8–12" -> 12, "5" -> 5, "max" -> null. */
fun repTop(s: String?): Int? = s?.let { Regex("\\d+").findAll(it).lastOrNull()?.value?.toIntOrNull() }
fun repLow(s: String?): Int? = s?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() }

private fun buzz(ctx: Context) {
    runCatching {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 150, 250, 150, 400), -1))
    }
}

private class Before(val level: Map<String, Double?>, val best: Map<String, Double>)

@Composable
fun WorkoutScreen(startAt: Int, day: LocalDate = LocalDate.now(), onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val today = day
    val past = day.isBefore(LocalDate.now())
    var ver by remember { mutableIntStateOf(0) }
    val (w, ids) = remember(ver) { todayIds(ctx, today) }
    var idx by remember { mutableIntStateOf(startAt.coerceIn(0, (ids.size - 1).coerceAtLeast(0))) }
    val before = remember {
        val r = GymStats.compute(ctx)
        Before(ids.associateWith { r.lifts[it]?.level }, ids.associateWith { r.lifts[it]?.value ?: 0.0 })
    }
    val started = remember { System.currentTimeMillis() }
    val scope = rememberCoroutineScope()
    var rest by remember { mutableIntStateOf(0) }     // pozostałe sekundy przerwy
    var restTotal by remember { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }

    LaunchedEffect(rest > 0) {
        while (rest > 0) { delay(1000); rest--; if (rest == 0) buzz(ctx) }
    }
    BackHandler { onClose() }

    Column(Modifier.fillMaxSize().background(if (pal.dark) Color(0xFF14101A) else Color(0xFFF7F1F2)).statusBarsPadding().navigationBarsPadding()) {
        /* górny pasek */
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✕", fontSize = 22.sp, color = Soft, modifier = Modifier.clip(CircleShape).clickable { onClose() }.padding(8.dp))
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(if (summary) "Podsumowanie" else (w?.name ?: "Trening") + if (past) " · " + day.format(java.time.format.DateTimeFormatter.ofPattern("d.MM")) else "", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!summary && ids.isNotEmpty()) Text("Ćwiczenie ${idx + 1} z ${ids.size}", fontSize = 12.sp, color = Mute)
            }
            if (!summary) Text("Zakończ", color = Wine, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { rest = 0; summary = true }.padding(8.dp))
        }
        if (!summary) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ids.forEachIndexed { i, id ->
                val has = Repo.sets(ctx, today, id).isNotEmpty() || ver < 0
                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(50)).background(when { i == idx -> Wine2; has -> Up; else -> WineL }).clickable { idx = i })
            }
        }

        if (past && !summary) Text("Uzupełniasz trening z przeszłości — przerwy są wyłączone.", fontSize = 12.sp, color = Gold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        if (summary) { SummaryView(ids, before, if (past) 0L else started, today) { data ->
            Repo.setDone(ctx, today, true)
            val app = ctx.applicationContext
            AppScope.launch { Repo.syncGym(app); Repo.postActivity(app, day, data.put("name", w?.name ?: "Trening")) }
            onClose()
        }; return@Column }
        if (ids.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                B("Dziś brak ćwiczeń w planie", 18)
                Button(onClick = { picking = true }, modifier = Modifier.padding(top = 12.dp)) { Text("+ Dodaj ćwiczenie") }
            }
        } else {
            val id = ids[idx]
            ExercisePane(id, w?.ex?.firstOrNull { it.id == id }, today, ver, onChange = { ver++; scope.launch { Repo.syncGym(ctx) } }, onSetDone = { secs -> if (!past) { restTotal = secs; rest = secs } }, modifier = Modifier.weight(1f))
        }

        /* pasek przerwy */
        if (rest > 0) {
            Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF6E1830), Color(0xFFA3304F)))).padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PRZERWA", color = Color.White.copy(alpha = .75f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text(String.format("%d:%02d", rest / 60, rest % 60), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Text("+15 s", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x33FFFFFF)).clickable { rest += 15; restTotal += 15 }.padding(horizontal = 14.dp, vertical = 10.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pomiń", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x33FFFFFF)).clickable { rest = 0 }.padding(horizontal = 14.dp, vertical = 10.dp))
                }
                LinearProgressIndicator(progress = { if (restTotal > 0) rest / restTotal.toFloat() else 0f }, color = Color.White, trackColor = Color(0x33FFFFFF), modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(5.dp).clip(RoundedCornerShape(50)))
            }
        }
        /* nawigacja */
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { if (idx > 0) idx-- }, enabled = idx > 0, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) { Text("‹ Poprzednie") }
            if (idx < ids.size - 1) Button(onClick = { idx++ }, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) { Text("Następne ›", fontWeight = FontWeight.Bold) }
            else Button(onClick = { rest = 0; summary = true }, enabled = ids.isNotEmpty(), modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Up)) { Text("Zakończ ✓", fontWeight = FontWeight.Bold) }
        }
        Text("+ Dodaj ćwiczenie do dzisiejszego treningu", color = Wine, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp).clickable { picking = true })
    }
    if (picking) ExercisePicker(onDismiss = { picking = false }, onPick = { nid ->
        Repo.addToDay(ctx, today, nid); picking = false; ver++
        idx = todayIds(ctx, today).second.indexOf(nid).coerceAtLeast(0)
    })
}

@Composable
private fun ExercisePane(id: String, target: Exercise?, today: LocalDate, ver: Int, onChange: () -> Unit, onSetDone: (Int) -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val ex = Catalog.get(id)
    val kind = ex?.kind ?: "w"
    val sets = remember(id, ver) { Repo.sets(ctx, today, id) }
    val last = remember(id) { Repo.lastBefore(ctx, today, id) }
    val bw = remember { Repo.bodyWeight(ctx).coerceAtLeast(30.0) }
    val lift = remember(id, ver) { GymStats.compute(ctx).lifts[id] }
    val top = repTop(target?.r); val low = repLow(target?.r)
    // podpowiedź progresji: w ostatniej sesji wszystkie serie na górze zakresu
    val progress = kind == "w" && last != null && top != null && last.second.isNotEmpty() && last.second.all { (it.r ?: 0) >= top }
    val lastTopKg = last?.second?.mapNotNull { it.kg }?.maxOrNull()
    val n = sets.size
    // wartości startowe kolejnej serii: poprzednia seria dziś > ta sama seria ostatnio > ostatnia
    val seed = sets.lastOrNull() ?: last?.second?.getOrNull(n) ?: last?.second?.lastOrNull()
    var kg by remember(id, n) { mutableDoubleStateOf((seed?.kg ?: 0.0).let { if (n == 0 && progress && lastTopKg != null) lastTopKg + ex!!.step.coerceAtLeast(2.5) else it }) }
    var reps by remember(id, n) { mutableIntStateOf(seed?.r ?: low ?: when (kind) { "t", "sk" -> 10; "carry" -> 30; else -> 8 }) }
    val stepKg = ex?.step?.takeIf { it > 0 && (kind == "w" || kind == "carry") } ?: 2.5
    var editing by remember(id, ver) { mutableStateOf<Int?>(null) }
    var plates by remember { mutableStateOf(false) }
    editing?.let { i -> sets.getOrNull(i)?.let { old ->
        EditSetDialog(kind, old, stepKg, onDismiss = { editing = null }) { nw -> Repo.setSets(ctx, today, id, sets.mapIndexed { j, x -> if (j == i) nw else x }); editing = null; onChange() }
    } }
    if (plates) PlateDialog(kg, "sztanga" in Catalog.tagsOf(id)) { plates = false }

    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExIcon(id, 72.dp, (lift?.level ?: 0.0) >= 10)
            Text(ex?.name ?: id, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Ink, lineHeight = 28.sp, modifier = Modifier.padding(start = 14.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text(listOfNotNull(target?.let { "${it.s} × ${it.r}" }, target?.rest?.let { "przerwa $it" }, ex?.cat).joinToString(" · "), fontSize = 13.sp, color = Soft, modifier = Modifier.weight(1f))
            LevelChip(lift?.level, lift?.let { GymStats.eliteOver(ex, it.value) } ?: 0)
        }
        MuscleBars(ex, 3)
        target?.alt?.let { Text("Zamiennik: $it", fontSize = 12.sp, color = Mute, modifier = Modifier.padding(top = 4.dp)) }
        if (last != null) Text("Ostatnio (" + last.first.format(java.time.format.DateTimeFormatter.ofPattern("d.MM")) + "): " + last.second.joinToString(", ") { GymStats.label(it, kind).replace(" kg", "") },
            fontSize = 13.sp, color = Soft, modifier = Modifier.padding(top = 8.dp))
        if (progress && n == 0) Text("💪 Ostatnio wszystkie serie na górze zakresu — spróbuj +" + fmtKg(ex!!.step.coerceAtLeast(2.5)) + " kg",
            fontSize = 13.sp, color = Up, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Up.copy(alpha = .12f)).padding(8.dp))

        /* zrobione serie */
        if (sets.isNotEmpty()) Column(Modifier.padding(top = 12.dp)) {
            sets.forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Up.copy(alpha = .1f)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("✓ Seria ${i + 1}", color = Up, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.width(90.dp))
                    Text(GymStats.label(s, kind), fontSize = 15.sp, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    val v = GymStats.value(s, ex, bw)
                    val prevBest = GymStats.bestBefore(ctx, id, today)
                    if (prevBest > 0 && v > prevBest + 1e-9 && v >= sets.maxOf { GymStats.value(it, ex, bw) } - 1e-9) Text("🏆 rekord", fontSize = 11.sp, color = Gold, fontWeight = FontWeight.Bold)
                    Text("✎", color = Wine, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp).clip(CircleShape).clickable { editing = i }.padding(6.dp))
                    Text("✕", color = Mute, modifier = Modifier.padding(start = 4.dp).clickable { Repo.setSets(ctx, today, id, sets.filterIndexed { j, _ -> j != i }); onChange() })
                }
            }
        }

        /* bieżąca seria */
        Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LocalPal.current.card).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("SERIA ${n + 1}" + (target?.let { if (n >= it.s) " (dodatkowa)" else " z ${it.s}" } ?: ""), fontSize = 12.sp, color = Mute, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            if (kind == "sk") {
                Text("wariant", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 10.dp))
                FilterChipRow(SKILL.mapIndexed { i, n -> "$i" to n }, "${kg.toInt().coerceIn(0, 3)}") { kg = it.toDouble() }
            }
            if (kind == "w" || kind == "bw" || kind == "carry") Stepper(when (kind) { "w" -> "ciężar (kg)"; "carry" -> "kg w każdej ręce"; else -> "obciążenie (+kg)" }, fmtKg(kg), { kg = (kg - stepKg).coerceAtLeast(0.0) }, { kg += stepKg })
            when (kind) {
                "cardio" -> Stepper("minuty", "$reps", { reps = (reps - 1).coerceAtLeast(0) }, { reps += 1 })
                "carry" -> Stepper("dystans (m)", "$reps", { reps = (reps - 5).coerceAtLeast(0) }, { reps += 5 })
                "t", "sk" -> Stepper("czas (s)", "$reps", { reps = (reps - 5).coerceAtLeast(0) }, { reps += 5 })
                else -> Stepper("powtórzenia", "$reps", { reps = (reps - 1).coerceAtLeast(0) }, { reps += 1 })
            }
            val kgVal: Double? = when (kind) { "w", "carry", "sk" -> kg; "bw" -> kg.takeIf { it > 0 }; else -> null }
            val v = GymStats.value(SetE(kgVal, reps), ex, bw)
            GymStats.level(ex, v)?.let { lv -> Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text("ta seria to ", fontSize = 12.sp, color = Mute); LevelChip(lv, GymStats.eliteOver(ex, v), small = true) } }
            if (kind == "w") Text(if ("sztanga" in Catalog.tagsOf(id)) "🏋 Talerze i rozgrzewka" else "🔥 Serie rozgrzewkowe", color = Wine, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).clickable { plates = true }.padding(horizontal = 10.dp, vertical = 6.dp))
            Button(
                onClick = {
                    Repo.setSets(ctx, today, id, sets + SetE(kgVal, reps))
                    onChange(); onSetDone(restSecs(target?.rest))
                },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(58.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Up)
            ) { Text("Seria zrobiona ✓", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
        ex?.let { Text(tipFor(it), fontSize = 12.sp, color = Mute, modifier = Modifier.padding(top = 10.dp)) }
    }
}

private fun tipFor(e: Ex): String = when (e.kind) {
    "w" -> "Level liczony z szacowanego maksa (ciężar × powtórzenia) względem Twojej masy ciała."
    "bw" -> "Level liczony z liczby powtórzeń; dodatkowe obciążenie podbija wynik."
    "t" -> "Level liczony z czasu utrzymania."
    "sk" -> "Level zależy od wariantu (tuck → pełny) i czasu utrzymania. Pełny wariant to już level 8+."
    "carry" -> "Level liczony z ciężaru w każdej ręce względem Twojej masy ciała."
    else -> "Cardio nie ma levelu — liczy się do treningów i serii."
}

@Composable
private fun Stepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 10.dp)) {
        Text(label, fontSize = 12.sp, color = Soft)
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepBtn("−", minus)
            Text(value, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.width(140.dp))
            StepBtn("+", plus)
        }
    }
}

@Composable
private fun StepBtn(t: String, on: () -> Unit) {
    Box(Modifier.size(58.dp).clip(CircleShape).background(WineL).border(1.dp, Wine2.copy(alpha = .3f), CircleShape).clickable { on() }, contentAlignment = Alignment.Center) {
        Text(t, fontSize = 30.sp, color = Wine, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SummaryView(ids: List<String>, before: Before, started: Long, today: LocalDate, finish: (org.json.JSONObject) -> Unit) {
    val ctx = LocalContext.current
    val r = remember { GymStats.compute(ctx) }
    val bw = remember { Repo.bodyWeight(ctx).coerceAtLeast(30.0) }
    val mins = if (started <= 0L) 0 else ((System.currentTimeMillis() - started) / 60000).toInt()
    var nSets = 0; var volume = 0.0
    val records = ArrayList<String>(); val ups = ArrayList<Pair<String, Pair<Double?, Double?>>>()
    ids.forEach { id ->
        val ex = Catalog.get(id); val s = Repo.sets(ctx, today, id)
        nSets += s.size
        s.forEach { if (ex?.kind == "w") volume += (it.kg ?: 0.0) * (it.r ?: 0) }
        val best = s.maxOfOrNull { GymStats.value(it, ex, bw) } ?: 0.0
        val prev = GymStats.bestBefore(ctx, id, today)
        if (best > 0 && prev > 0 && best > prev + 1e-9) records.add(ex?.name ?: id)
        val a = before.level[id]; val b = r.lifts[id]?.level
        if (b != null && (a == null || b - a >= 0.1)) ups.add((ex?.name ?: id) to (a to b))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(HeroBrush).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🔥", fontSize = 40.sp)
            Text("Dobra robota!", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf((if (mins > 0) "$mins min" else "–") to "czas", "$nSets" to "serii", (fmtKg(Math.round(volume).toDouble()) + " kg") to "objętość").forEach { (v, t) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0x26FFFFFF)).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(v, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                        Text(t, color = Color.White.copy(alpha = .8f), fontSize = 11.sp)
                    }
                }
            }
        }
        if (records.isNotEmpty()) CardBox("🏆 Nowe rekordy") { records.forEach { P("• $it", Ink, 14) } }
        if (ups.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            CardBox("Levele w górę") {
                ups.forEach { (n, p) ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(n, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        LevelChip(p.first, small = true); Text("  →  ", color = Up, fontWeight = FontWeight.Bold); LevelChip(p.second, small = true)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        CardBox("Twoja ranga") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                B((if (r.elite) "👑 " else "") + r.title + (if (r.cali) " · 🤸 Kalistenik" else ""), 18)
                Spacer(Modifier.weight(1f)); LevelChip(r.level)
            }
            LevelBar(r.level, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        Button(onClick = { finish(org.json.JSONObject().put("sets", nSets).put("vol", Math.round(volume)).put("min", mins).put("prs", org.json.JSONArray(records))) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(54.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Up)) {
            Text("Zapisz trening ✓", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}


/** Poprawianie zapisanej serii. */
@Composable
private fun EditSetDialog(kind: String, old: SetE, stepKg: Double, onDismiss: () -> Unit, onSave: (SetE) -> Unit) {
    var kg by remember { mutableDoubleStateOf(old.kg ?: 0.0) }
    var reps by remember { mutableIntStateOf(old.r ?: 0) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Popraw serię") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                if (kind == "sk") FilterChipRow(SKILL.mapIndexed { i, n -> "$i" to n }, "${kg.toInt().coerceIn(0, 3)}") { kg = it.toDouble() }
                if (kind == "w" || kind == "bw" || kind == "carry") Stepper(if (kind == "w") "ciężar (kg)" else if (kind == "carry") "kg w każdej ręce" else "obciążenie (+kg)", fmtKg(kg), { kg = (kg - stepKg).coerceAtLeast(0.0) }, { kg += stepKg })
                val st = when (kind) { "t", "sk", "carry" -> 5; else -> 1 }
                Stepper(when (kind) { "t", "sk" -> "czas (s)"; "carry" -> "dystans (m)"; "cardio" -> "minuty"; else -> "powtórzenia" }, "$reps", { reps = (reps - st).coerceAtLeast(0) }, { reps += st })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(SetE(when (kind) { "w", "carry", "sk" -> kg; "bw" -> kg.takeIf { it > 0 }; else -> null }, reps)) }) { Text("Zapisz") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } })
}

private val PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
private fun plateColor(p: Double) = when (p) { 25.0 -> Color(0xFFC0392B); 20.0 -> Color(0xFF2E6FD8); 15.0 -> Color(0xFFE0B23A); 10.0 -> Color(0xFF3FA45B); 5.0 -> Color(0xFFECECEC); 2.5 -> Color(0xFF555555); else -> Color(0xFF9E9E9E) }

/** Co założyć na każdą stronę sztangi, plus propozycja serii rozgrzewkowych. */
fun platesFor(total: Double, bar: Double): Pair<List<Double>, Double> {
    var side = ((total - bar) / 2).coerceAtLeast(0.0); val out = ArrayList<Double>()
    PLATES.forEach { p -> while (side >= p - 1e-9) { out.add(p); side -= p } }
    return out to side * 2
}

@Composable
fun PlateDialog(start: Double, barbell: Boolean, onDismiss: () -> Unit) {
    var target by remember { mutableDoubleStateOf(start.coerceAtLeast(if (barbell) 20.0 else 2.5)) }
    var bar by remember { mutableDoubleStateOf(20.0) }
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } },
        title = { Text(if (barbell) "Talerze i rozgrzewka" else "Serie rozgrzewkowe") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Stepper("ciężar docelowy (kg)", fmtKg(target), { target = (target - 2.5).coerceAtLeast(0.0) }, { target += 2.5 })
                if (barbell) {
                    Text("Gryf", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(top = 8.dp))
                    FilterChipRow(listOf("20" to "20 kg (olimpijski)", "15" to "15 kg", "10" to "10 kg (łamany)"), fmtKg(bar)) { bar = it.toDouble() }
                    val (pl, left) = platesFor(target, bar)
                    Text("Na każdą stronę:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 12.dp))
                    Row(Modifier.padding(top = 6.dp).height(70.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(28.dp).height(8.dp).background(Color(0xFF8A8A8A)))
                        pl.forEach { p ->
                            val h = (30 + p * 1.6).dp
                            Box(Modifier.padding(horizontal = 1.dp).width(if (p >= 10) 14.dp else 10.dp).height(h).clip(RoundedCornerShape(3.dp)).background(plateColor(p)))
                        }
                        Box(Modifier.width(12.dp).height(8.dp).background(Color(0xFF8A8A8A)))
                    }
                    Text(if (pl.isEmpty()) "Sam gryf" else pl.groupingBy { it }.eachCount().entries.joinToString(" + ") { (p, c) -> (if (c > 1) "$c × " else "") + fmtKg(p) + " kg" }, fontSize = 14.sp, color = Ink)
                    if (left > 0.01) Text("Nie da się dokładnie — brakuje " + fmtKg(left) + " kg", fontSize = 12.sp, color = Down)
                }
                Text("Rozgrzewka", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 14.dp))
                val warm = ArrayList<Pair<Double, Int>>()
                warm.add(if (barbell) bar to 10 else Math.round(target * 0.3 / 2.5) * 2.5 to 12)
                for ((f, r) in listOf(0.4 to 8, 0.6 to 5, 0.75 to 3, 0.85 to 1)) {
                    val k = Math.round(target * f / 2.5) * 2.5
                    if (k > warm.last().component1() + 1) warm.add(k to r)
                }
                if (target < 30) P("Przy takim ciężarze wystarczy 1–2 lekkie serie po 10–12 powtórzeń.", Soft, 12)
                else warm.forEach { (k, r) ->
                    Row(Modifier.padding(top = 4.dp)) {
                        Text(fmtKg(k) + " kg × $r", fontSize = 14.sp, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(110.dp))
                        if (barbell) Text(platesFor(k, bar).first.let { if (it.isEmpty()) "gryf" else it.joinToString(" + ") { p -> fmtKg(p) } + " / str." }, fontSize = 12.sp, color = Soft)
                    }
                }
                P("Przerwa między seriami rozgrzewkowymi 30–60 s.", Mute, 11)
            }
        })
}
