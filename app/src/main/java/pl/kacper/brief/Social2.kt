package pl.kacper.brief

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PLS = Locale("pl", "PL")

/** Który profil znajomego jest otwarty (kod znajomego). */
object ProfileNav { val code = mutableStateOf<String?>(null) }

fun ago(ts: String): String = runCatching {
    val t = ts.replace(" ", "T")
    val inst = runCatching { java.time.OffsetDateTime.parse(t).toInstant() }.getOrElse { Instant.parse(if (t.endsWith("Z")) t else t + "Z") }
    val m = Duration.between(inst, Instant.now()).toMinutes()
    when { m < 1 -> "przed chwilą"; m < 60 -> "$m min temu"; m < 24 * 60 -> "${m / 60} godz. temu"; m < 48 * 60 -> "wczoraj"; else -> "${m / (24 * 60)} dni temu" }
}.getOrDefault("")

/* ===================== PROFIL ZNAJOMEGO ===================== */
@Composable
fun FriendProfileScreen(code: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var cat by remember { mutableStateOf("all") }
    val me = remember { GymStats.compute(ctx) }
    val myBw = remember { Repo.bodyWeight(ctx) }
    LaunchedEffect(code) { data = Repo.friendProfile(ctx, code); loaded = true }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(if (pal.dark) Color(0xFF14101A) else Color(0xFFF7F1F2)).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("‹", fontSize = 28.sp, color = Wine, modifier = Modifier.clip(CircleShape).clickable { onClose() }.padding(horizontal = 12.dp))
                Text("Profil", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            val d = data
            if (d == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (!loaded) CircularProgressIndicator() else P(Repo.lastNetError ?: "Nie udało się wczytać profilu.", Down, 14)
                }
                return@Column
            }
            val st = d.optJSONObject("stats") ?: JSONObject()
            val lv = if (st.has("level") && !st.isNull("level")) st.optDouble("level") else null
            val elite = (lv ?: 0.0) >= 10
            val prof = d.optJSONObject("profile")
            val lifts = prof?.optJSONObject("lifts") ?: JSONObject()
            val isMe = code == Store(ctx).profile()?.code
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp)) {
                /* nagłówek */
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if (elite) Brush.linearGradient(listOf(Color(0xFF2A55B8), Color(0xFF4F95E8))) else HeroBrush).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(d.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }, d.optString("name"), 92.dp, elite)
                    Text(d.optString("name"), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp))
                    Text((if (elite) "👑 " else "") + st.optString("title", "Bez wyników") + (if (st.optBoolean("cali")) " · 🤸 Kalistenik" else "") + (lv?.let { " · lvl " + fmtLv(it) } ?: ""),
                        color = Color.White.copy(alpha = .9f), fontSize = 14.sp)
                    LevelBar(lv, Modifier.fillMaxWidth().padding(top = 10.dp))
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val w = if (d.has("weight") && !d.isNull("weight")) d.optDouble("weight") else null
                        listOf((w?.let { fmtKg(it) + " kg" } ?: "–") to "waga ciała", "${st.optInt("workouts30")}" to "treningów / 30 dni", "${st.optInt("prs")}" to "rekordów").forEach { (v, t) ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0x26FFFFFF)).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(v, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                                Text(t, color = Color.White.copy(alpha = .8f), fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
                if (prof == null || !d.optBoolean("share_lifts", true)) {
                    Spacer(Modifier.height(12.dp))
                    CardBox("Wyniki") { P(d.optString("name") + " nie pokazuje swoich ciężarów.", size = 13) }
                    return@Column
                }
                /* kluczowe */
                val keys = prof.optJSONArray("keys")?.let { a -> (0 until a.length()).map { a.getString(it) } }?.filter { lifts.has(it) } ?: emptyList()
                if (keys.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    CardBox("Kluczowe ćwiczenia") { keys.forEach { LiftCompareRow(it, lifts.getJSONObject(it), me, myBw, isMe) } }
                }
                /* wszystkie wyniki */
                Spacer(Modifier.height(12.dp))
                CardBox("Wszystkie wyniki", "${lifts.length()}") {
                    if (!isMe) P("Obok każdego wyniku Twój — strzałka pokazuje, kto jest mocniejszy.", Mute, 11)
                    val ids = lifts.keys().asSequence().toList().filter { Catalog.get(it) != null }
                    val cats = Catalog.cats.filter { c -> ids.any { Catalog.get(it)?.cat == c } }
                    FilterChipRow(listOf("all" to "Wszystkie") + cats.map { it to it }, cat) { cat = it }
                    Catalog.cats.forEach { c ->
                        val inCat = ids.filter { Catalog.get(it)?.cat == c && (cat == "all" || cat == c) }
                            .sortedByDescending { lifts.getJSONObject(it).optDouble("lv", 0.0) }
                        if (inCat.isNotEmpty()) {
                            Text(c, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Wine, modifier = Modifier.padding(top = 12.dp))
                            inCat.forEach { LiftCompareRow(it, lifts.getJSONObject(it), me, myBw, isMe) }
                        }
                    }
                    if (ids.isEmpty()) P("Brak zapisanych wyników.", Mute, 13)
                }
                /* ostatnie treningi */
                val rec = prof.optJSONArray("recent") ?: JSONArray()
                if (rec.length() > 0) {
                    Spacer(Modifier.height(12.dp))
                    CardBox("Ostatnie treningi") {
                        for (i in 0 until rec.length()) {
                            val o = rec.getJSONObject(i)
                            val day = runCatching { LocalDate.parse(o.optString("d")) }.getOrNull()
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(day?.format(DateTimeFormatter.ofPattern("EEE d.MM", PLS)) ?: "", fontSize = 12.sp, color = Soft, modifier = Modifier.width(70.dp))
                                Text(o.optString("name"), fontSize = 14.sp, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("${o.optInt("sets")} serii" + (o.optLong("vol").takeIf { it > 0 }?.let { " · ${it} kg" } ?: ""), fontSize = 12.sp, color = Soft)
                            }
                        }
                    }
                }
                /* partie w tym tygodniu */
                val mus = prof.optJSONObject("muscles")
                if (mus != null && mus.length() > 0) {
                    Spacer(Modifier.height(12.dp))
                    CardBox("Partie w tym tygodniu", "serie") {
                        val mx = mus.keys().asSequence().maxOf { mus.optDouble(it) }.coerceAtLeast(1.0)
                        mus.keys().asSequence().sortedByDescending { mus.optDouble(it) }.forEach { m ->
                            val v = mus.optDouble(m)
                            Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(Catalog.muscleName[m] ?: m, fontSize = 12.sp, color = Ink, modifier = Modifier.width(110.dp), maxLines = 1)
                                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)).background(WineL)) {
                                    Box(Modifier.fillMaxWidth((v / mx).toFloat()).fillMaxHeight().clip(RoundedCornerShape(50)).background(Wine2))
                                }
                                Text(String.format(PLS, "%.1f", v), fontSize = 12.sp, color = Soft, modifier = Modifier.padding(start = 8.dp).width(34.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun LiftCompareRow(id: String, o: JSONObject, me: GymResult, myBw: Double, isMe: Boolean) {
    val ex = Catalog.get(id)
    val lv = if (o.has("lv") && !o.isNull("lv")) o.optDouble("lv") else null
    val elite = (lv ?: 0.0) >= 10
    val mine = me.lifts[id]
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(if (elite) ELITE_BG else Color.Transparent).padding(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExIcon(id, 36.dp, elite)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(ex?.name ?: id, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (elite) ELITE_INK else Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(o.optString("b") + (if (ex?.kind == "w" && o.optDouble("e") > 0) " · maks ~" + fmtKg(o.optDouble("e")) + " kg" else ""), fontSize = 12.sp, color = Ink)
            }
            LevelChip(lv, if (ex?.a != null && lv != null && lv >= 10) GymStats.eliteOver(ex, o.optDouble("v")) else 0, small = true)
        }
        if (!isMe) Row(Modifier.padding(start = 46.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (mine == null) Text("Ty: brak wyniku", fontSize = 11.sp, color = Mute)
            else {
                val diff = (mine.level ?: 0.0) - (lv ?: 0.0)
                Text("Ty: " + mine.bestLabel, fontSize = 11.sp, color = Soft)
                val col = if (diff > 0.05) Up else if (diff < -0.05) Down else Mute
                Text(if (diff > 0.05) "  ▲ mocniejszy o " + fmtLv(diff) + " lvl" else if (diff < -0.05) "  ▼ słabszy o " + fmtLv(-diff) + " lvl" else "  ● remis", fontSize = 11.sp, color = col, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/* ===================== AKTYWNOŚĆ ZNAJOMYCH ===================== */
@Composable
fun FeedCard(tick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var feed by remember { mutableStateOf<JSONArray?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var ver by remember { mutableIntStateOf(0) }
    var showAll by remember { mutableStateOf(false) }
    LaunchedEffect(tick, ver) { feed = Repo.feed(ctx); loaded = true }
    CardBox("Aktywność znajomych", "30 dni") {
        val a = feed
        if (a == null) { P(if (!loaded) "Ładuję…" else (Repo.lastNetError ?: "Nie udało się pobrać aktywności."), Mute, 12); return@CardBox }
        if (a.length() == 0) { P("Tu pojawią się treningi Twoich znajomych. Zakończ trening przyciskiem „Zapisz trening”, a znajomi zobaczą Twój.", size = 13); return@CardBox }
        val n = if (showAll) a.length() else minOf(a.length(), 6)
        for (i in 0 until n) {
            val o = a.getJSONObject(i); val dt = o.optJSONObject("data") ?: JSONObject()
            val mine = o.optBoolean("mine"); val reacted = o.optBoolean("reacted"); val cnt = o.optInt("reactions")
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.clickable { ProfileNav.code.value = o.optString("friend_code") }) {
                    Avatar(o.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }, o.optString("name"), 40.dp)
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text((if (mine) "Ty" else o.optString("name")) + " · " + dt.optString("name", "trening"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                    val parts = listOfNotNull(
                        dt.optInt("sets").takeIf { it > 0 }?.let { "$it serii" },
                        dt.optLong("vol").takeIf { it > 0 }?.let { "$it kg objętości" },
                        dt.optInt("min").takeIf { it > 0 }?.let { "$it min" })
                    Text(parts.joinToString(" · ") + "  ·  " + ago(o.optString("ts")), fontSize = 11.sp, color = Soft)
                    val prs = dt.optJSONArray("prs")
                    if (prs != null && prs.length() > 0) Text("🏆 " + (0 until prs.length()).joinToString(", ") { prs.getString(it) }, fontSize = 12.sp, color = Gold, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    if (cnt > 0) Text("💪 " + o.optString("reactors"), fontSize = 11.sp, color = Mute, modifier = Modifier.padding(top = 2.dp))
                }
                if (!mine) Text("💪" + (if (cnt > 0) " $cnt" else ""), fontSize = 15.sp, color = if (reacted) Color.White else Ink,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (reacted) Wine2 else WineL.copy(alpha = .6f))
                        .clickable { scope.launch { Repo.react(ctx, o.optLong("id")); ver++ } }.padding(horizontal = 12.dp, vertical = 6.dp))
                else if (cnt > 0) Text("💪 $cnt", fontSize = 14.sp, color = Wine, fontWeight = FontWeight.Bold)
            }
        }
        if (a.length() > 6) Text(if (showAll) "Pokaż mniej" else "Pokaż wszystko (${a.length()})", color = Wine, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 10.dp).clickable { showAll = !showAll })
    }
}
