package pl.kacper.brief

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

val Wine = Color(0xFF7A1D36)
val Wine2 = Color(0xFFA3304F)
val WineL = Color(0xFFF3DCE2)
val Ink = Color(0xFF2A1A1F)
val Soft = Color(0xFF6E5A5F)
val Mute = Color(0xFF9C8A8E)
val Cream = Color(0xFFF6EDE8)
val Up = Color(0xFF2E8B57)
val Down = Color(0xFFB33A4A)
val Gold = Color(0xFFD9A441)
private val PLL = Locale("pl", "PL")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RefreshWorker.schedule(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Wine, onPrimary = Color.White, secondary = Wine2, background = Cream,
                    surface = Color.White, onSurface = Ink, surfaceVariant = WineL, primaryContainer = WineL
                )
            ) { App() }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { Repo.refresh(this@MainActivity); BriefWidget().updateAll(this@MainActivity) }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var logged by remember { mutableStateOf(store.loggedIn) }
    if (!logged) LoginScreen { logged = true } else MainScreen(onLogout = { store.logout(); logged = false })
}

@Composable
fun LoginScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(store.email) }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Wine2, Wine))).padding(28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Poranny brief", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("Zaloguj się kontem Supabase (tym samym co w projekcie sklepu).", color = Color.White.copy(alpha = .85f), fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White) {
            Column(Modifier.padding(18.dp)) {
                OutlinedTextField(email, { email = it }, label = { Text("E-mail") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(pass, { pass = it }, label = { Text("Hasło") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                err?.let { Text(it, color = Down, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        busy = true; err = null
                        scope.launch {
                            try { Repo.login(ctx, email, pass); Repo.refresh(ctx); BriefWidget().updateAll(ctx); onDone() }
                            catch (e: Exception) { err = e.message ?: "Nie udało się zalogować" }
                            busy = false
                        }
                    },
                    enabled = !busy && email.isNotBlank() && pass.isNotBlank(), modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Loguję…" else "Zaloguj") }
            }
        }
    }
}

private data class Tab(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val scope = rememberCoroutineScope()
    var brief by remember { mutableStateOf(store.brief()) }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var gymTick by remember { mutableIntStateOf(0) }
    val tabs = listOf(Tab("Dziś", Icons.Filled.Home), Tab("Rynki", Icons.Filled.Star), Tab("Siłownia", Icons.Filled.Favorite), Tab("Twórczość", Icons.Filled.PlayArrow), Tab("Nauka", Icons.Filled.Create))

    fun reload() {
        busy = true
        scope.launch {
            msg = Repo.refresh(ctx)
            if (!store.loggedIn) { onLogout(); return@launch }
            brief = store.brief(); gymTick++; busy = false
            BriefWidget().updateAll(ctx)
        }
    }
    LaunchedEffect(Unit) { reload() }

    Scaffold(
        containerColor = Cream,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tabs[tab].title, fontWeight = FontWeight.Bold)
                        Text("Dane: " + (brief?.optString("asOf") ?: "–"), fontSize = 12.sp, color = Soft)
                    }
                },
                actions = {
                    if (busy) CircularProgressIndicator(Modifier.size(22.dp).padding(end = 4.dp), strokeWidth = 2.dp)
                    IconButton(onClick = { reload() }) { Icon(Icons.Filled.Refresh, "Odśwież", tint = Wine) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Cream)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(t.icon, t.title) }, label = { Text(t.title, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Wine, selectedTextColor = Wine, indicatorColor = WineL))
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val b = brief
            LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                msg?.let { m -> item { Note(m) } }
                if (b == null && tab != 2) item { CardBox { Text("Brak danych. Poranne zadanie zapisze tu brief po najbliższej aktualizacji (codziennie ok. 9:15).", color = Soft) } }
                when (tab) {
                    0 -> if (b != null) todayTab(b) { tab = it }
                    1 -> if (b != null) marketsTab(b)
                    2 -> gymTab(gymTick) { gymTick++; scope.launch { Repo.syncGym(ctx); BriefWidget().updateAll(ctx) } }
                    3 -> if (b != null) creatorTab(b)
                    4 -> if (b != null) studyTab(b)
                }
                item {
                    TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Wyloguj", color = Mute) }
                }
            }
        }
    }
}

/* ---------- elementy wspólne ---------- */
@Composable
fun CardBox(title: String? = null, sub: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = Color.White, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink, modifier = Modifier.weight(1f))
                    if (sub != null) Text(sub, fontSize = 12.sp, color = Mute)
                }
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable fun Note(t: String) = Text(t, fontSize = 12.sp, color = Down, modifier = Modifier.fillMaxWidth().background(Color(0x14B33A4A), RoundedCornerShape(12.dp)).padding(10.dp))
@Composable fun P(t: String, color: Color = Soft, size: Int = 14) { if (t.isNotBlank()) Text(t, color = color, fontSize = size.sp, lineHeight = (size + 6).sp) }
@Composable fun B(t: String, size: Int = 15) { if (t.isNotBlank()) Text(t, color = Ink, fontSize = size.sp, fontWeight = FontWeight.Bold, lineHeight = (size + 5).sp) }

@Composable
fun Labeled(label: String, text: String) {
    if (text.isBlank()) return
    Text(buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Ink)) { append(label) }
        append(text)
    }, fontSize = 14.sp, color = Soft, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
}

@Composable
fun LinkText(name: String, url: String?) {
    val ctx = LocalContext.current
    if (url.isNullOrBlank() || !url.startsWith("https://")) return
    Text(name, color = Wine, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp).clickable {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    })
}

@Composable
fun Pill(t: String, color: Color = Wine, bg: Color = WineL) =
    Text(t, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp))

@Composable
fun ItemsList(arr: JSONArray?, title: (JSONObject) -> String, body: (JSONObject) -> String, link: (JSONObject) -> Pair<String, String?>? = { null }) {
    if (arr == null) return
    for (i in 0 until arr.length()) {
        val x = arr.optJSONObject(i) ?: continue
        Row(Modifier.padding(vertical = 6.dp)) {
            Text("${i + 1}", color = Wine, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.background(WineL, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                B(title(x), 14); P(body(x), size = 13)
                link(x)?.let { LinkText(it.first, it.second) }
            }
        }
    }
}

fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k)
fun JSONObject.src(): Pair<String, String?>? = optJSONObject("src")?.let { it.optString("name", "źródło") to it.optString("url") }

@Composable
fun StatRow(items: List<Triple<String, String, Double?>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        items.forEach { (lbl, v, chg) ->
            Surface(shape = RoundedCornerShape(18.dp), color = Color.White, shadowElevation = 1.dp, modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(12.dp)) {
                    Text(lbl, fontSize = 12.sp, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(v, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                    if (chg != null) Text(fmtPct(chg), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (chg >= 0) Up else Down)
                }
            }
        }
    }
}

fun marketOf(b: JSONObject, sym: String): JSONObject? {
    val a = b.optJSONArray("markets") ?: return null
    for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (x.optString("sym") == sym) return x }
    return null
}
fun chgOf(m: JSONObject?): Double? = if (m == null || m.isNull("chg") || !m.has("chg")) null else m.optDouble("chg")

/* ---------- DZIŚ ---------- */
fun LazyListScope.todayTab(b: JSONObject, go: (Int) -> Unit) {
    item {
        Surface(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.background(Brush.linearGradient(listOf(Wine2, Wine))).padding(18.dp)) {
                val d = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PLL)).replaceFirstChar { it.uppercase() }
                Text(d, color = Color.White.copy(alpha = .8f), fontSize = 13.sp)
                Text(b.s("headline"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp, modifier = Modifier.padding(vertical = 6.dp))
                Text(b.s("heroSub"), color = Color.White.copy(alpha = .88f), fontSize = 14.sp, lineHeight = 20.sp)
                b.optJSONArray("acts")?.let { a ->
                    for (i in 0 until a.length()) {
                        val x = a.getJSONObject(i)
                        Column(Modifier.padding(top = 10.dp).fillMaxWidth().background(Color(0x22FFFFFF), RoundedCornerShape(14.dp)).padding(12.dp)) {
                            Text(x.s("t"), color = Color(0xFFFFD9E2), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(x.s("p"), color = Color.White.copy(alpha = .9f), fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
        }
    }
    item {
        val w = b.optJSONObject("weather")
        CardBox("Pogoda", w?.optJSONObject("src")?.optString("name") ?: w?.optJSONObject("source")?.optString("name")) {
            if (w != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (w.has("temp")) w.opt("temp").toString() else "–") + "°", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Wine)
                    Spacer(Modifier.width(12.dp))
                    Column { B(w.s("desc")); if (!w.isNull("feels") && w.has("feels")) P("odczuwalna " + w.opt("feels") + "°", size = 13) }
                }
                P(w.s("details"), Mute, 12); P(w.s("tomorrow"), Mute, 12)
            }
        }
    }
    item {
        val e = marketOf(b, "ETH"); val c = marketOf(b, "BTC")
        StatRow(listOfNotNull(e?.let { Triple("Ethereum", it.s("price"), chgOf(it)) }, c?.let { Triple("Bitcoin", it.s("price"), chgOf(it)) }))
    }
    item { GymTodayCard { go(2) } }
    item { EpisodeCard(b) }
    item { GameCard(b) }
    item {
        val cal = b.optJSONArray("calendar"); val mail = b.optJSONArray("mail")
        CardBox("Kalendarz i poczta") {
            if ((cal?.length() ?: 0) == 0) P("Brak wydarzeń dziś i jutro.", size = 13)
            ItemsList(cal, { (it.s("when").ifBlank { it.s("date") }) + " · " + it.s("title") }, { it.s("text") })
            if ((mail?.length() ?: 0) == 0) P(if (b.optBoolean("mailChecked")) "Nic nie czeka na Twoją odpowiedź." else "", size = 13)
            ItemsList(mail, { it.s("title") }, { it.s("text") })
        }
    }
    b.optJSONObject("idea")?.let { idea ->
        item { CardBox("Pomysł dnia na grę") { B(idea.s("title")); P(idea.s("text"), size = 13); P(idea.s("why"), Mute, 12) } }
    }
}

@Composable
fun GymTodayCard(open: () -> Unit) {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    val today = LocalDate.now()
    val w = plan.workoutFor(today)
    val done = Repo.isDone(ctx, today)
    CardBox("Siłownia", "plan →") {
        Column(Modifier.clickable { open() }) {
            if (w != null) { B((if (done) "✓ Zrobione: " else "Dziś: ") + w.name, 18); P(w.focus + " · " + w.ex.size + " ćwiczeń · " + w.time, size = 13) }
            else {
                B("Dziś odpoczynek", 18)
                plan.next(today.plusDays(1))?.let { (d, nw) -> P("Następny: " + d.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLL)) + " – " + nw.name, size = 13) }
            }
        }
    }
}

@Composable
fun EpisodeCard(b: JSONObject) {
    val e = b.optJSONObject("episode") ?: return
    val pl = e.optJSONObject("plan")
    CardBox("Dziś nagrywasz i wrzucasz", pl?.optString("name")) {
        if (e.s("title").isBlank()) { P(e.s("note").ifBlank { "Na dziś nie ma odcinka w planie." }, size = 13); return@CardBox }
        B(e.s("title"), 17)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            listOf(e.s("format"), if (e.s("goal").isNotBlank()) "cel: " + e.s("goal") else "", e.s("length")).filter { it.isNotBlank() }.forEach { Pill(it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("TikTok " + e.s("tiktok"), Ink, Color(0xFFF1E9E6)); Pill("YouTube " + e.s("youtube"), Ink, Color(0xFFF1E9E6))
        }
        Labeled("Hak: ", e.s("hook")); Labeled("Pytanie: ", e.s("question")); Labeled("Przygotuj: ", e.s("prepare"))
        Labeled("Trend: ", e.s("trend")); Labeled("Jutro: ", e.s("next"))
        pl?.let { LinkText("Otwórz plan tygodnia", it.optString("url")) }
    }
}

@Composable
fun GameCard(b: JSONObject) {
    val g = b.optJSONObject("game") ?: return
    CardBox("Wizard Tycoon: Elements", g.s("asOf")) {
        if (!g.has("visits") || g.isNull("visits")) { P(g.s("note").ifBlank { "Statystyki gry pojawią się po porannej aktualizacji." }, size = 13); return@CardBox }
        StatRow(listOf(
            Triple("Gracze teraz", g.s("playing"), null),
            Triple("Wizyty", g.s("visits"), null),
            Triple("Ulubione", g.s("favorites"), null)
        ))
        if (!g.isNull("visitsChg") && g.has("visitsChg")) P("+" + g.s("visitsChg") + " wizyt od wczoraj" + (if (g.has("likePct") && !g.isNull("likePct")) " · oceny " + g.s("likePct") + "%" else ""), size = 13)
        P(g.s("note"), Mute, 12)
    }
}

/* ---------- RYNKI ---------- */
fun LazyListScope.marketsTab(b: JSONObject) {
    item { P(b.s("marketsNote"), size = 13) }
    item {
        val ms = b.optJSONArray("markets")
        val list = (0 until (ms?.length() ?: 0)).map { ms!!.getJSONObject(it) }
        list.chunked(2).forEach { row ->
            StatRow(row.map { Triple(it.s("name"), it.s("price"), chgOf(it)) })
            Spacer(Modifier.height(10.dp))
        }
    }
    b.optJSONObject("session")?.let { s -> item { SessionCard(s) } }
    b.optJSONObject("portfolio")?.let { p ->
        item {
            CardBox("Wirtualny portfel", "symulacja · " + p.s("asOf")) {
                Text(String.format(PLL, "%,.2f zł", p.optDouble("total")), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
                val pct = p.optDouble("pct"); val bp = p.optDouble("benchPct")
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Text("Od startu " + fmtPct(pct), color = if (pct >= 0) Up else Down, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("ETF VT " + fmtPct(bp), color = if (bp >= 0) Up else Down, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                ItemsList(p.optJSONArray("points"), { it.s("b") }, { it.s("p") })
                LinkText("Otwórz panel portfela", p.s("link"))
            }
        }
    }
    item { CardBox("Krypto: co się dzieje") { ItemsList(b.optJSONArray("crypto"), { it.s("title") }, { it.s("text") }, { it.src() }) } }
    item {
        CardBox("Kalendarz makro", "godziny polskie") {
            ItemsList(b.optJSONArray("macro"), { it.s("when") + ": " + it.s("title") + (if (it.optBoolean("inWindow")) " · w Twoim oknie" else "") }, { it.s("text") }, { it.src() })
            P(b.s("macroNote"), Mute, 12)
        }
    }
}

@Composable
fun SessionCard(s: JSONObject) {
    CardBox("Przed sesją 14–17", s.s("date")) {
        if (s.optBoolean("weekend")) { P(s.s("note").ifBlank { "Weekend: dziś nie ma sesji." }, size = 13); return@CardBox }
        val fg = s.optJSONObject("fearGreed")
        val rows = listOf(
            "ETH" to s.s("price"), "RSI (14)" to s.s("rsi"),
            "Średnia 20 / 50" to (if (s.s("sma20").isNotBlank()) s.s("sma20") + " / " + s.s("sma50") else ""),
            "Wsparcie" to joinArr(s.optJSONArray("support")), "Opór" to joinArr(s.optJSONArray("resistance")),
            "Zasięg dnia (ATR)" to s.s("atr"), "Funding" to (s.optJSONObject("funding")?.s("text") ?: ""),
            "Strach i chciwość" to (if (fg != null && fg.has("value")) fg.s("value") + " · " + fg.s("label") else "")
        ).filter { it.second.isNotBlank() }
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(k, color = Soft, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(v, color = if (k == "Wsparcie") Up else if (k == "Opór") Down else Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        s.optJSONArray("checklist")?.let { a ->
            Spacer(Modifier.height(6.dp))
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i)
                val ok = if (x.isNull("ok") || !x.has("ok")) null else x.optBoolean("ok")
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(if (ok == true) "✓" else if (ok == false) "✕" else "•", color = if (ok == true) Up else if (ok == false) Down else Soft, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                    Text(x.s("t"), fontSize = 13.sp, color = Ink)
                }
            }
        }
        if (s.s("verdict").isNotBlank()) Text(s.s("verdict"), color = Wine, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            modifier = Modifier.padding(top = 10.dp).fillMaxWidth().background(WineL, RoundedCornerShape(14.dp)).padding(12.dp))
    }
}

fun joinArr(a: JSONArray?): String = if (a == null) "" else (0 until a.length()).joinToString(" · ") { a.optString(it) }

/* ---------- SIŁOWNIA ---------- */
fun LazyListScope.gymTab(tick: Int, changed: () -> Unit) {
    item(key = "gym-today-$tick") { GymWorkoutCard(changed) }
    item(key = "gym-cal-$tick") { GymCalendarCard() }
    item(key = "gym-weight-$tick") { WeightCard(changed) }
    item(key = "gym-plan") { GymPlanCard() }
    item(key = "gym-tips") {
        val plan = GymPlan.get(LocalContext.current)
        CardBox("Zasady") { plan.tips.forEach { t -> val p = t.split(" — ", limit = 2); Labeled(p[0] + " — ", p.getOrElse(1) { "" }) } }
    }
}

@Composable
fun GymWorkoutCard(changed: () -> Unit) {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    val today = LocalDate.now()
    val tw = plan.workoutFor(today)
    val nx = if (tw != null) today to tw else plan.next(today.plusDays(1))
    var done by remember { mutableStateOf(Repo.isDone(ctx, today)) }
    CardBox(if (tw != null) "Dzisiejszy trening" else "Następny trening", nx?.first?.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLL))) {
        if (nx == null) { P("Brak zaplanowanych treningów."); return@CardBox }
        val (day, w) = nx
        B(w.name, 20); P(w.focus + " · " + w.time + " · wpisz ciężar, z jakim robisz serie", size = 13)
        if (day == today) {
            Button(
                onClick = { done = !done; Repo.setDone(ctx, today, done); changed() },
                colors = ButtonDefaults.buttonColors(containerColor = if (done) Color(0xFFDDEFE4) else Wine, contentColor = if (done) Up else Color.White),
                modifier = Modifier.padding(vertical = 8.dp)
            ) { Text(if (done) "Trening zrobiony ✓" else "Zrobiłem trening") }
        }
        w.ex.forEachIndexed { i, x -> ExerciseRow(i, x, day, changed) }
    }
}

@Composable
fun ExerciseRow(i: Int, x: Exercise, day: LocalDate, changed: () -> Unit) {
    val ctx = LocalContext.current
    val prev = remember(day, x.n) { Repo.lastKgBefore(ctx, day, x.n) }
    var txt by remember(day, x.n) { mutableStateOf(Repo.kg(ctx, day, x.n)?.let { fmtKg(it) } ?: "") }
    var edited by remember { mutableStateOf(false) }
    LaunchedEffect(txt) {
        if (!edited) return@LaunchedEffect
        delay(1200)
        Repo.setKg(ctx, day, x.n, txt.replace(',', '.').toDoubleOrNull())
        changed()
    }
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().border(1.dp, Color(0x14000000), RoundedCornerShape(14.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${i + 1}", color = Wine, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.background(WineL, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(x.n, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
            Text("${x.s} × ${x.r} · przerwa ${x.rest}", fontSize = 12.sp, color = Soft)
            x.alt?.let { Text("Zamiennik: $it", fontSize = 11.sp, color = Mute) }
            Text(prev?.let { "ostatnio: " + fmtKg(it) + " kg" } ?: "pierwszy raz", fontSize = 11.sp, color = Mute)
        }
        OutlinedTextField(
            value = txt, onValueChange = { v -> if (v.length <= 6) { txt = v.filter { it.isDigit() || it == ',' || it == '.' }; edited = true } },
            singleLine = true, placeholder = { Text("kg") }, modifier = Modifier.width(86.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
    }
}

fun fmtKg(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(PLL, "%.1f", v)

@Composable
fun GymCalendarCard() {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    val today = LocalDate.now()
    val done = Repo.doneDays(ctx)
    var mon = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val ahead = (0..6).any { val d = mon.plusDays(it.toLong()); !d.isBefore(today) && plan.workoutFor(d) != null && d !in done }
    val nextWk = !ahead && today.dayOfWeek == java.time.DayOfWeek.SUNDAY
    if (nextWk) mon = mon.plusWeeks(1)
    CardBox("Kalendarz treningów", "3 tygodnie") {
        Row { listOf("pn", "wt", "śr", "cz", "pt", "sb", "nd").forEach { Text(it, fontSize = 11.sp, color = Mute, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
        for (wk in 0 until 3) {
            Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until 7) {
                    val d = mon.plusDays((wk * 7 + i).toLong())
                    val w = plan.workoutFor(d); val isDone = d in done; val note = plan.notes[d]
                    val bg = when { w == null -> Color(0x0F000000); isDone -> Color(0x292E8B57); d.isBefore(today) -> Color(0x14B33A4A); else -> WineL }
                    val fg = when { w == null -> Mute; isDone -> Up; d.isBefore(today) -> Down; else -> Wine }
                    Column(
                        Modifier.weight(1f).heightIn(min = 48.dp).background(bg, RoundedCornerShape(10.dp))
                            .then(if (d == today) Modifier.border(2.dp, Wine2, RoundedCornerShape(10.dp)) else Modifier)
                            .then(if (note != null) Modifier.border(1.dp, Gold, RoundedCornerShape(10.dp)) else Modifier)
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(d.dayOfMonth.toString(), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                        if (w != null) Text((if (isDone) "✓" else "") + w.name.replace("Całe ciało ", "").replace("Dół + brzuch", "Dół"), fontSize = 9.sp, color = fg, maxLines = 1)
                    }
                }
            }
        }
        val wkEnd = mon.plusDays(6); var pl = 0; var got = 0
        var d = mon; while (!d.isAfter(wkEnd)) { if (plan.workoutFor(d) != null) { pl++; if (d in done) got++ }; d = d.plusDays(1) }
        Text((if (nextWk) "Następny tydzień: " else "Ten tydzień: ") + "$got / $pl · razem ${done.size}", fontSize = 13.sp, color = Soft, modifier = Modifier.padding(top = 10.dp))
        plan.notes.keys.filter { !it.isBefore(today) }.minOrNull()?.let { k -> P("Złota ramka: " + k.dayOfMonth + "." + k.monthValue + " – " + plan.notes[k], Mute, 12) }
    }
}

@Composable
fun WeightCard(changed: () -> Unit) {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    var list by remember { mutableStateOf(Repo.weights(ctx)) }
    var txt by remember { mutableStateOf("") }
    CardBox("Waga", "raz w tygodniu, rano") {
        val last = list.lastOrNull()?.second ?: plan.weight0
        Text(fmtKg(last) + " kg", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink)
        val ch = Math.round((last - plan.weight0) * 10) / 10.0
        P(if (list.isEmpty()) "Start: ${fmtKg(plan.weight0)} kg. Cel na masie: ok. +0,25–0,5 kg tygodniowo." else (if (ch >= 0) "+" else "−") + fmtKg(kotlin.math.abs(ch)) + " kg od startu (${fmtKg(plan.weight0)} kg)", size = 13)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            OutlinedTextField(txt, { v -> txt = v.filter { it.isDigit() || it == ',' || it == '.' }.take(5) }, singleLine = true, placeholder = { Text("kg") },
                modifier = Modifier.width(100.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Spacer(Modifier.width(10.dp))
            Button(onClick = {
                val v = txt.replace(',', '.').toDoubleOrNull()
                if (v != null && v in 30.0..200.0) { Repo.setWeight(ctx, LocalDate.now(), v); list = Repo.weights(ctx); txt = ""; changed() }
            }) { Text("Zapisz dzisiejszą") }
        }
        list.takeLast(5).reversed().forEach { (d, v) ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text("${d.dayOfMonth}.${d.monthValue}", color = Soft, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(fmtKg(v) + " kg", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun GymPlanCard() {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    val today = LocalDate.now()
    var open by remember { mutableStateOf<String?>(null) }
    val order = ArrayList<Pair<String, Workout>>()
    val mon = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    for (i in 0 until 7) { val d = mon.plusDays(i.toLong()); if (d.isBefore(plan.from)) plan.workoutFor(d)?.let { order.add(d.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLL)) to it) } }
    plan.workouts["A"]?.let { order.add("od 21.12, na zmianę z B" to it) }
    plan.workouts["B"]?.let { order.add("od 21.12, na zmianę z A" to it) }
    CardBox("Cały plan") {
        order.forEach { (lab, w) ->
            val k = lab + w.id
            Column(Modifier.fillMaxWidth().clickable { open = if (open == k) null else k }.padding(vertical = 7.dp)) {
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = Wine)) { append(if (open == k) "▾ " else "▸ ") }
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Ink)) { append(w.name) }
                    append(" · $lab · ${w.focus}")
                }, fontSize = 13.sp, color = Soft)
                if (open == k) w.ex.forEachIndexed { i, x -> Text("${i + 1}. ${x.n} — ${x.s} × ${x.r}, przerwa ${x.rest}", fontSize = 13.sp, color = Soft, modifier = Modifier.padding(start = 16.dp, top = 3.dp)) }
            }
        }
    }
}

/* ---------- TWÓRCZOŚĆ ---------- */
fun LazyListScope.creatorTab(b: JSONObject) {
    item { EpisodeCard(b) }
    b.optJSONObject("tiktok")?.let { t ->
        item {
            StatRow(listOf(Triple("TikTok " + t.s("handle"), t.s("views"), null), Triple("Średnio/film", t.s("avg"), null), Triple("Obserwujący", t.s("followers"), null)))
        }
        item {
            CardBox("Filmy z 7 dni", t.s("range")) {
                val l = t.optJSONArray("list")
                val mx = (0 until (l?.length() ?: 0)).maxOfOrNull { l!!.getJSONObject(it).optDouble("views") } ?: 1.0
                for (i in 0 until (l?.length() ?: 0)) {
                    val x = l!!.getJSONObject(i)
                    Column(Modifier.padding(vertical = 5.dp)) {
                        Row { Text(x.s("title"), fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(x.s("views"), fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(8.dp).background(Color(0x147A1D36), RoundedCornerShape(50))) {
                            Box(Modifier.fillMaxWidth((x.optDouble("views") / mx).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(Wine2, RoundedCornerShape(50)))
                        }
                    }
                }
                P(t.s("note"), Mute, 12)
            }
        }
    }
    b.optJSONObject("youtube")?.let { y ->
        item { CardBox("YouTube · Duo Anvil Games", y.s("range")) { B(y.s("views") + " wyświetleń", 18); P("Subskrybenci: " + y.s("subs") + " (+" + y.s("subsChg") + ")", size = 13); P(y.s("note"), Mute, 12) } }
    }
    item { GameCard(b) }
    b.optJSONObject("idea")?.let { idea -> item { CardBox("Pomysł dnia na grę") { B(idea.s("title")); P(idea.s("text"), size = 13); P(idea.s("why"), Mute, 12) } } }
    item { CardBox("Trendy na Roblox") { ItemsList(b.optJSONArray("roblox"), { it.s("title") }, { it.s("text") }, { x -> x.s("url").takeIf { it.isNotBlank() }?.let { "źródło" to it } }) } }
    b.optJSONObject("trends")?.let { tr ->
        item {
            CardBox("Trendy na świecie", tr.s("date")) {
                P(tr.s("summary"), size = 13)
                val a = tr.optJSONArray("items")
                val sorted = (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.sortedByDescending { it.optJSONObject("interest")?.optInt("score") ?: 0 }
                sorted.forEach { x ->
                    Column(Modifier.padding(top = 12.dp)) {
                        Text(x.s("cat").uppercase(PLL), fontSize = 10.sp, color = Mute, fontWeight = FontWeight.Bold)
                        B(x.s("title"), 14)
                        x.optJSONObject("interest")?.let { i ->
                            val sc = i.optInt("score")
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                                Box(Modifier.width(90.dp).height(6.dp).background(Color(0x1A7A1D36), RoundedCornerShape(50))) {
                                    Box(Modifier.fillMaxWidth((sc / 100f).coerceIn(0.03f, 1f)).fillMaxHeight().background(Wine2, RoundedCornerShape(50)))
                                }
                                Text("  $sc/100", fontSize = 11.sp, color = Soft)
                            }
                        }
                        P(x.s("text"), size = 13)
                        if (x.s("how").isNotBlank()) Text("Jak wykorzystać: " + x.s("how"), fontSize = 13.sp, color = Ink, lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 4.dp).fillMaxWidth().background(Color(0x14A3304F), RoundedCornerShape(10.dp)).padding(8.dp))
                        x.src()?.let { LinkText(it.first, it.second) }
                    }
                }
            }
        }
    }
}

/* ---------- NAUKA ---------- */
fun LazyListScope.studyTab(b: JSONObject) {
    val ex = b.optJSONObject("exam") ?: run { item { CardBox { P("Egzamin za Tobą.") } }; return }
    item {
        val days = runCatching { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(ex.s("date"))) }.getOrNull()
        CardBox("Egzamin INF.03", "część praktyczna") {
            Text((days ?: 0).toString(), fontSize = 64.sp, fontWeight = FontWeight.ExtraBold, color = Wine)
            P("dni do egzaminu (12 stycznia 2027)", size = 13)
        }
    }
    ex.optJSONObject("task")?.let { t ->
        item {
            CardBox("Zadanie dnia", "JavaScript") {
                B(t.s("title"), 16); P(t.s("text"), size = 13)
                if (t.s("code").isNotBlank()) Text(t.s("code"), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color(0xFFF6E6EA), lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().background(Ink, RoundedCornerShape(14.dp)).padding(12.dp))
            }
        }
    }
    ex.optJSONArray("tips")?.let { a ->
        item { CardBox("Do zapamiętania") { for (i in 0 until a.length()) { val p = a.optString(i).split(" — ", limit = 2); Labeled(p[0] + " — ", p.getOrElse(1) { "" }) } } }
    }
}
