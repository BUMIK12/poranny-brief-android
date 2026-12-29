package pl.kacper.brief

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.Normalizer
import java.util.Locale

private fun norm(s: String) = Normalizer.normalize(s.lowercase(Locale("pl")).replace('ł', 'l'), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

/** Tekst, po którym działa wyszukiwanie: nazwa, partia, mięśnie i tagi. */
private val searchText: Map<String, String> by lazy {
    val tn = Catalog.tagNames.toMap()
    Catalog.all.associate { e ->
        e.id to norm(e.name + " " + e.cat + " " + e.mus.keys.joinToString(" ") { Catalog.muscleName[it] ?: it } + " " + Catalog.tagsOf(e.id).joinToString(" ") { tn[it] ?: it } + " " + e.id.replace('_', ' '))
    }
}

@Composable
fun FilterChipRow(items: List<Pair<String, String>>, sel: String, pick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (k, n) ->
            val on = k == sel
            Text(n, fontSize = 13.sp, color = if (on) Color.White else Ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Wine2 else WineL.copy(alpha = if (LocalPal.current.dark) .25f else .7f)).clickable { pick(k) }.padding(horizontal = 13.dp, vertical = 8.dp))
        }
    }
}

@Composable
fun TagPills(id: String) {
    val tn = Catalog.tagNames.toMap()
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 3.dp)) {
        Catalog.tagsOf(id).take(3).forEach { t ->
            Text(tn[t] ?: t, fontSize = 10.sp, color = Wine, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(WineL.copy(alpha = if (LocalPal.current.dark) .25f else .6f)).padding(horizontal = 6.dp, vertical = 1.dp))
        }
    }
}

/**
 * Pełnoekranowy wybór ćwiczeń: wyszukiwarka, filtry rodzaju (tagi) i partii, ostatnio używane na górze.
 * max = 1 i onPick → wybór jednego; max > 1 i onMulti → zaznaczanie; browse = true → atlas (dotknięcie otwiera opis).
 */
@Composable
fun ExercisePicker(initial: List<String> = emptyList(), max: Int = 1, onDismiss: () -> Unit, onMulti: ((List<String>) -> Unit)? = null, onPick: ((String) -> Unit)? = null, browse: Boolean = false) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val stats = remember { GymStats.compute(ctx) }
    val recent = remember { Repo.history(ctx).entries.sortedByDescending { it.value.last().first }.map { it.key }.filter { Catalog.get(it) != null }.take(10) }
    var q by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf(if (recent.isNotEmpty() && !browse) "recent" else "all") }
    var cat by remember { mutableStateOf("all") }
    var sel by remember { mutableStateOf(initial) }
    var detail by remember { mutableStateOf<String?>(null) }

    val list = remember(q, tag, cat) {
        val nq = norm(q.trim()).split(' ').filter { it.isNotBlank() }
        val base = if (tag == "recent" && nq.isEmpty()) recent.mapNotNull { Catalog.get(it) } else Catalog.all
        base.filter { e ->
            (tag == "all" || tag == "recent" || tag in Catalog.tagsOf(e.id)) && (cat == "all" || e.cat == cat) &&
                nq.all { w -> searchText[e.id]?.contains(w) == true }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(if (pal.dark) Color(0xFF14101A) else Color(0xFFF7F1F2)).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when { browse -> "Atlas ćwiczeń"; max > 1 -> "Kluczowe ćwiczenia"; else -> "Dodaj ćwiczenie" }, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink, modifier = Modifier.weight(1f))
                Text("✕", fontSize = 22.sp, color = Soft, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onDismiss() }.padding(10.dp))
            }
            OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Szukaj: np. przysiad, drążek, biceps, hantle") },
                leadingIcon = { Text("🔍", fontSize = 16.sp) },
                trailingIcon = { if (q.isNotEmpty()) Text("✕", color = Mute, modifier = Modifier.clickable { q = "" }.padding(8.dp)) },
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp))
            Text("RODZAJ", fontSize = 10.sp, color = Mute, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
            FilterChipRow(buildList { add("all" to "Wszystko"); if (recent.isNotEmpty()) add("recent" to "🕘 Ostatnio"); addAll(Catalog.tagNames) }, tag) { tag = it }
            Text("PARTIA", fontSize = 10.sp, color = Mute, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp))
            FilterChipRow(listOf("all" to "Wszystkie") + Catalog.cats.map { it to it }, cat) { cat = it }
            Text("${list.size} ćwiczeń" + if (max > 1) " · wybrane ${sel.size}/$max" else "", fontSize = 12.sp, color = Soft, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp))

            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                val grouped = !(tag == "recent" && q.isBlank()) && cat == "all"
                if (list.isEmpty()) item { P("Nic nie znaleziono. Spróbuj innego słowa albo wyczyść filtry.", Mute, 13) }
                val groups = if (grouped) Catalog.cats.mapNotNull { c -> list.filter { it.cat == c }.takeIf { it.isNotEmpty() }?.let { c to it } } else listOf("" to list)
                groups.forEach { (c, exs) ->
                    if (c.isNotEmpty()) item(key = "h-$c") {
                        Text("$c · ${exs.size}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Wine, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    }
                    items(exs, key = { it.id }) { e ->
                        val on = e.id in sel
                        val l = stats.lifts[e.id]
                        val elite = (l?.level ?: 0.0) >= 10
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (on) WineL.copy(alpha = if (pal.dark) .3f else .8f) else pal.card)
                                .border(1.dp, if (on) Wine2 else Color.Transparent, RoundedCornerShape(16.dp))
                                .clickable {
                                    when {
                                        browse -> detail = e.id
                                        max <= 1 -> onPick?.invoke(e.id)
                                        else -> sel = if (on) sel - e.id else if (sel.size < max) sel + e.id else sel
                                    }
                                }.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExIcon(e.id, 46.dp, elite)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(e.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(muscleHint(e), fontSize = 11.sp, color = Soft, maxLines = 1)
                                TagPills(e.id)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (l?.level != null) LevelChip(l.level, GymStats.eliteOver(e, l.value), small = true)
                                if (max > 1) Text(if (on) "★" else "☆", color = if (on) Gold else Mute, fontSize = 22.sp)
                                else if (!browse) Text("ⓘ", color = Mute, fontSize = 18.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { detail = e.id }.padding(6.dp))
                            }
                        }
                    }
                }
            }
            if (max > 1) Button(onClick = { onMulti?.invoke(sel) }, modifier = Modifier.fillMaxWidth().padding(14.dp).height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Zapisz (${sel.size}/$max)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
        detail?.let { d -> ExerciseDetail(d, onDismiss = { detail = null }, onPick = if (!browse && max <= 1 && onPick != null) ({ onPick(d) }) else null) }
    }
}

/** Opis ćwiczenia: mięśnie, tagi, Twój wynik i co znaczy każdy level przy Twojej wadze. */
@Composable
fun ExerciseDetail(id: String, onDismiss: () -> Unit, onPick: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val e = Catalog.get(id) ?: return
    val bw = remember { Repo.bodyWeight(ctx).coerceAtLeast(30.0) }
    val l = remember { GymStats.compute(ctx).lifts[id] }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { if (onPick != null) TextButton(onClick = onPick) { Text("Dodaj do treningu") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } },
        title = null,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExIcon(id, 72.dp, (l?.level ?: 0.0) >= 10)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(e.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Text(e.cat, fontSize = 12.sp, color = Soft)
                        TagPills(id)
                    }
                }
                Text("Pracujące mięśnie", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 14.dp))
                MuscleBars(e, 4)
                if (l != null) Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Twój najlepszy: " + l.bestLabel + "  ", fontSize = 13.sp, color = Ink)
                    LevelChip(l.level, GymStats.eliteOver(e, l.value), small = true)
                }
                val hist = remember { GymStats.history(ctx, id) }
                if (hist.isNotEmpty()) {
                    Text(if (e.kind == "w") "Szacowany maks (kg) w czasie" else "Najlepszy wynik w czasie", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 14.dp))
                    KgChart(hist.takeLast(20).map { it.day to Math.round(it.value * 10) / 10.0 })
                    Text("Rekordy", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 10.dp))
                    hist.filter { it.pr }.reversed().take(8).forEachIndexed { i, pt ->
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (i == 0) "🏆" else "•", fontSize = 13.sp, modifier = Modifier.width(24.dp))
                            Text(pt.day.format(java.time.format.DateTimeFormatter.ofPattern("d.MM.yyyy")), fontSize = 12.sp, color = Soft, modifier = Modifier.width(84.dp))
                            Text(pt.label + (if (e.kind == "w") " · maks ~" + fmtKg(Math.round(pt.value * 2) / 2.0) + " kg" else ""), fontSize = 13.sp, color = Ink, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    P("Treningi z tym ćwiczeniem: ${hist.size}", Mute, 11)
                }
                val a = e.a
                if (a != null) {
                    Text("Co znaczą levele" + if (e.kind == "w" || e.kind == "carry") " (przy Twojej wadze ${fmtKg(bw)} kg)" else "", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 14.dp))
                    val lv = listOf(2, 4, 6, 8, 10)
                    lv.forEachIndexed { i, n ->
                        Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(76.dp)) { LevelChip(n.toDouble(), small = true) }
                            Text(levelMeaning(e, a[i], bw), fontSize = 13.sp, color = Soft)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(76.dp)) { LevelChip(10.5, small = true) }
                        Text("więcej niż próg 10", fontSize = 13.sp, color = Soft)
                    }
                    if (e.kind == "w") P("Ciężary to maks na 1 powtórzenie. Seria 5 powtórzeń liczy się jak ok. 85% maksa.", Mute, 11)
                } else P("Cardio nie ma leveli — liczy się do treningów i mapy mięśni.", Mute, 12)
            }
        }
    )
}

val SKILL = listOf("tuck", "zaawansowany tuck", "jedna noga / straddle", "pełny")

private fun levelMeaning(e: Ex, v: Double, bw: Double): String = when (e.kind) {
    "w" -> fmtKg(Math.round(v * bw / e.step.coerceAtLeast(1.0)) * e.step.coerceAtLeast(1.0)) + " kg × 1"
    "carry" -> fmtKg(Math.round(v * bw).toDouble()) + " kg w każdej ręce"
    "bw" -> if (v < 1) "pierwsze częściowe powtórzenie" else "${Math.round(v)} powt."
    "t" -> GymStats.secs(v.toInt())
    "sk" -> { val vi = v.toInt().coerceIn(0, 3); val s = Math.round((v - vi) * 20).toInt(); SKILL[vi] + (if (s > 0) " · $s s" else " · utrzymanie") }
    else -> ""
}
