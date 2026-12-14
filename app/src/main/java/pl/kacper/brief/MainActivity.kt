package pl.kacper.brief

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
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
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/* ---------- Paleta: jasna i ciemna (jak brief na komputerze) ---------- */
class Pal(
    val dark: Boolean, val bg: List<Color>, val glow: Color, val glow2: Color,
    val card: Color, val border: Color, val ink: Color, val soft: Color, val mute: Color,
    val wine: Color, val wine2: Color, val wineL: Color, val up: Color, val down: Color,
    val onBg: Color, val nav: Color, val field: Color
)

val LightPal = Pal(
    dark = false,
    bg = listOf(Color(0xFF6B4A3C), Color(0xFFB48E74), Color(0xFFE2CDB8), Color(0xFF8E6450)),
    glow = Color(0xF2FFECD2), glow2 = Color(0x8C96463C),
    card = Color(0xA8FFFAF8), border = Color(0xA6FFFFFF),
    ink = Color(0xFF2A1A1F), soft = Color(0xFF6E5A5F), mute = Color(0xFF9C8A8E),
    wine = Color(0xFF7A1D36), wine2 = Color(0xFFA3304F), wineL = Color(0xFFF3DCE2),
    up = Color(0xFF2E8B57), down = Color(0xFFB33A4A), onBg = Color.White,
    nav = Color(0xE6FFFAF8), field = Color.White
)

val DarkPal = Pal(
    dark = true,
    bg = listOf(Color(0xFF120B0D), Color(0xFF2A171D), Color(0xFF3A2329), Color(0xFF160E11)),
    glow = Color(0x40C2486C), glow2 = Color(0x33A06A50),
    card = Color(0xC2241619), border = Color(0x22FFFFFF),
    ink = Color(0xFFF5E9EC), soft = Color(0xFFCDB8BE), mute = Color(0xFF9C8A8E),
    wine = Color(0xFFE88AA4), wine2 = Color(0xFFC2486C), wineL = Color(0x33E37A97),
    up = Color(0xFF62C990), down = Color(0xFFF08090), onBg = Color(0xFFF5E9EC),
    nav = Color(0xF01C1114), field = Color(0xFF2E1E23)
)

val LocalPal = staticCompositionLocalOf { LightPal }
val Ink: Color @Composable @ReadOnlyComposable get() = LocalPal.current.ink
val Soft: Color @Composable @ReadOnlyComposable get() = LocalPal.current.soft
val Mute: Color @Composable @ReadOnlyComposable get() = LocalPal.current.mute
val Wine: Color @Composable @ReadOnlyComposable get() = LocalPal.current.wine
val Wine2: Color @Composable @ReadOnlyComposable get() = LocalPal.current.wine2
val WineL: Color @Composable @ReadOnlyComposable get() = LocalPal.current.wineL
val Up: Color @Composable @ReadOnlyComposable get() = LocalPal.current.up
val Down: Color @Composable @ReadOnlyComposable get() = LocalPal.current.down
val HeroBrush = Brush.linearGradient(listOf(Color(0xEBA3304F), Color(0xF06E1830)))
val Gold = Color(0xFFD9A441)
private val PLL = Locale("pl", "PL")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        RefreshWorker.schedule(this)
        setContent { Root() }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            Weather.refresh(this@MainActivity)
            Repo.refresh(this@MainActivity)
            BriefWidget().updateAll(this@MainActivity)
        }
    }
}

@Composable
fun Root() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var theme by remember { mutableStateOf(store.theme) }
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val pal = if (dark) DarkPal else LightPal
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFFC2486C), onPrimary = Color.White, secondary = pal.wine, background = pal.bg[1],
        surface = pal.field, onSurface = pal.ink, onSurfaceVariant = pal.soft, outline = Color(0x44FFFFFF)
    ) else lightColorScheme(
        primary = Color(0xFF7A1D36), onPrimary = Color.White, secondary = pal.wine2, background = pal.bg[2],
        surface = Color.White, onSurface = pal.ink, primaryContainer = pal.wineL
    )
    CompositionLocalProvider(LocalPal provides pal) {
        MaterialTheme(colorScheme = scheme) {
            Box(Modifier.fillMaxSize()) {
                Backdrop(pal)
                var logged by remember { mutableStateOf(store.loggedIn) }
                if (!logged) LoginScreen { logged = true }
                else MainScreen(
                    theme = theme,
                    onTheme = { t ->
                        theme = t; store.theme = t
                        (ctx as? ComponentActivity)?.lifecycleScope?.launch { BriefWidget().updateAll(ctx) }
                    },
                    onLogout = { store.logout(); logged = false }
                )
            }
        }
    }
}

/* ciepłe, „rozmyte” tło jak na komputerze */
@Composable
fun Backdrop(p: Pal) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.linearGradient(p.bg, start = Offset.Zero, end = Offset(size.width, size.height)))
        drawRect(Brush.radialGradient(listOf(p.glow, Color.Transparent), center = Offset(size.width * .82f, size.height * .12f), radius = size.width * .75f))
        drawRect(Brush.radialGradient(listOf(p.glow2, Color.Transparent), center = Offset(size.width * .1f, size.height * .86f), radius = size.width * .8f))
        drawRect(Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color(0x2E28141A))))
    }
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
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("PORANNY BRIEF", color = LocalPal.current.onBg, letterSpacing = 5.sp, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text("Zaloguj się", color = LocalPal.current.onBg, fontSize = 34.sp, fontWeight = FontWeight.Bold, style = headShadow())
        Text("Kontem Supabase, tym samym co w projekcie sklepu.", color = LocalPal.current.onBg.copy(alpha = .85f), fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))
        Glass {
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

private data class Tab(val title: String, val icon: String)

@Composable
fun MainScreen(theme: String, onTheme: (String) -> Unit, onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val store = remember { Store(ctx) }
    val scope = rememberCoroutineScope()
    var brief by remember { mutableStateOf(store.brief()) }
    var wx by remember { mutableStateOf(Weather.cached(ctx)) }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var gymTick by remember { mutableIntStateOf(0) }
    val tabs = listOf(Tab("Start", "home"), Tab("Kalendarz", "cal"), Tab("Poczta", "mail"), Tab("Siłownia", "dumb"), Tab("Więcej", "chart"))

    fun reload(force: Boolean) {
        busy = true
        scope.launch {
            wx = Weather.refresh(ctx, if (force) 0 else 15)
            msg = Repo.refresh(ctx)
            if (!store.loggedIn) { onLogout(); return@launch }
            Exp.sync(ctx)
            brief = store.brief(); gymTick++; busy = false
            BriefWidget().updateAll(ctx)
        }
    }
    LaunchedEffect(Unit) { reload(false) }
    // pogoda odświeża się sama co 15 minut, gdy aplikacja jest otwarta
    LaunchedEffect(Unit) { while (true) { delay(15 * 60_000L); wx = Weather.refresh(ctx) } }

    Column(Modifier.fillMaxSize()) {
        /* nagłówek jak na komputerze: biały tytuł na tle + przyciski */
        Row(Modifier.statusBarsPadding().padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val title = if (tab == 0) greet() + ", Kacper" else tabs[tab].title
                Text(title, color = pal.onBg, fontSize = 28.sp, fontWeight = FontWeight.Bold, style = headShadow(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val d = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PLL)).replaceFirstChar { it.uppercase() }
                Text(d + (wx?.let { " · " + fmtT(it.temp) + "°C, " + Weather.desc(it.code).lowercase(PLL) } ?: ""), color = pal.onBg.copy(alpha = .88f), fontSize = 13.sp, style = headShadow())
            }
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = pal.onBg, strokeWidth = 2.dp)
            HeadButton(if (theme == "dark") "moon" else if (theme == "light") "sun" else "auto") {
                onTheme(when (theme) { "auto" -> "light"; "light" -> "dark"; else -> "auto" })
            }
            HeadButton("refresh") { reload(true) }
        }
        Text(
            "Motyw: " + when (theme) { "dark" -> "ciemny"; "light" -> "jasny"; else -> "jak w telefonie" } + " · dane z " + (brief?.optString("asOf") ?: "–"),
            color = pal.onBg.copy(alpha = .75f), fontSize = 11.sp, style = headShadow(), modifier = Modifier.padding(start = 20.dp, bottom = 4.dp)
        )
        val b = brief
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            msg?.let { m -> item { Note(m) } }
            if (b == null && tab == 4) item { CardBox { P("Brak danych. Poranne zadanie zapisze tu brief po najbliższej aktualizacji (codziennie ok. 9:15).") } }
            val changed: () -> Unit = { gymTick++; scope.launch { Repo.syncGym(ctx); BriefWidget().updateAll(ctx) } }
            when (tab) {
                0 -> startTab(b, wx, gymTick, changed) { tab = it }
                1 -> calendarTab(b)
                2 -> mailTab(b)
                3 -> gymTab(gymTick, changed)
                4 -> if (b != null) moreTab(b, gymTick) { gymTick++; scope.launch { Exp.sync(ctx); gymTick++ } } else expensesSection(gymTick) { gymTick++; scope.launch { Exp.sync(ctx); gymTick++ } }
            }
            item { TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Wyloguj", color = pal.onBg.copy(alpha = .7f)) } }
        }
        /* dolne menu w stylu szklanego paska */
        Row(
            Modifier.fillMaxWidth().background(pal.nav).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tabs.forEachIndexed { i, t ->
                val on = tab == i
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) (if (pal.dark) Color(0x22FFFFFF) else Color.White) else Color.Transparent)
                        .clickable { tab = i }.padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Ico.get(t.icon), t.title, tint = if (on) Wine else Soft, modifier = Modifier.size(22.dp))
                    Text(t.title, fontSize = 11.sp, color = if (on) Wine else Soft, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun HeadButton(icon: String, onClick: () -> Unit) {
    val pal = LocalPal.current
    Box(
        Modifier.padding(start = 6.dp).size(40.dp).clip(RoundedCornerShape(12.dp))
            .background(if (pal.dark) Color(0x26FFFFFF) else Color(0xB3FFFFFF)).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Icon(Ico.get(icon), null, tint = if (pal.dark) pal.ink else Color(0xFF7A1D36), modifier = Modifier.size(20.dp)) }
}

fun greet(): String { val h = LocalTime.now().hour; return if (h < 5) "Dobranoc" else if (h < 12) "Dzień dobry" else if (h < 18) "Miłego popołudnia" else "Dobry wieczór" }
fun headShadow() = TextStyle(shadow = Shadow(Color(0x66281418), Offset(0f, 2f), 14f))

/* ---------- elementy wspólne ---------- */
@Composable
fun Glass(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val pal = LocalPal.current
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(pal.card)
            .border(1.dp, pal.border, RoundedCornerShape(22.dp)).padding(16.dp), content = content
    )
}

@Composable
fun CardBox(title: String? = null, sub: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Glass {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
                if (!sub.isNullOrBlank()) Text(sub, fontSize = 12.sp, color = Soft)
            }
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable fun Note(t: String) = Text(t, fontSize = 12.sp, color = Down, modifier = Modifier.fillMaxWidth().background(LocalPal.current.card, RoundedCornerShape(12.dp)).padding(10.dp))
@Composable fun P(t: String, color: Color = Soft, size: Int = 14) { if (t.isNotBlank()) Text(t, color = color, fontSize = size.sp, lineHeight = (size + 6).sp) }
@Composable fun B(t: String, size: Int = 15) { if (t.isNotBlank()) Text(t, color = Ink, fontSize = size.sp, fontWeight = FontWeight.Bold, lineHeight = (size + 5).sp) }

@Composable
fun Labeled(label: String, text: String) {
    if (text.isBlank()) return
    val ink = Ink
    Text(buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ink)) { append(label) }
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
fun Num(n: Int) = Text("$n", color = Wine, fontWeight = FontWeight.Bold, fontSize = 12.sp,
    modifier = Modifier.background(WineL, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp))

@Composable
fun ItemsList(arr: JSONArray?, title: (JSONObject) -> String, body: (JSONObject) -> String, link: (JSONObject) -> Pair<String, String?>? = { null }) {
    if (arr == null) return
    for (i in 0 until arr.length()) {
        val x = arr.optJSONObject(i) ?: continue
        Row(Modifier.padding(vertical = 6.dp)) {
            Num(i + 1)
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

/* karta statystyki jak na komputerze: ikona w kolorowym kafelku, etykieta, duża liczba, zmiana */
class StatItem(val label: String, val value: String, val sub: String = "", val icon: String = "chart", val grad: List<Color> = listOf(Color(0xFFA3304F), Color(0xFF7A1D36)), val chg: Double? = null)

@Composable
fun StatGrid(items: List<StatItem>) {
    items.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            row.forEach { s -> StatCard(s, Modifier.weight(1f)) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun StatCard(s: StatItem, modifier: Modifier) {
    val pal = LocalPal.current
    Box(modifier.clip(RoundedCornerShape(22.dp)).background(pal.card).border(1.dp, pal.border, RoundedCornerShape(22.dp)).padding(14.dp)) {
        Column {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Brush.linearGradient(s.grad)), contentAlignment = Alignment.Center) {
                Icon(Ico.get(s.icon), null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(s.label, fontSize = 12.sp, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (s.sub.isNotBlank()) Text(s.sub, fontSize = 11.sp, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        s.chg?.let { c ->
            Text(fmtPct(c), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (c >= 0) Up else Down,
                modifier = Modifier.align(Alignment.TopEnd).background(if (c >= 0) Up.copy(alpha = .14f) else Down.copy(alpha = .14f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
        }
    }
}

val G_ETH = listOf(Color(0xFF6C7BD9), Color(0xFF3E4BA8))
val G_BTC = listOf(Color(0xFFF2A541), Color(0xFFD9772B))
val G_GREEN = listOf(Color(0xFF4BA38A), Color(0xFF2E7563))
val G_WINE = listOf(Color(0xFFA3304F), Color(0xFF7A1D36))
val G_DARK = listOf(Color(0xFF2A1A1F), Color(0xFF5A3A44))
val G_GREY = listOf(Color(0xFF8C7A80), Color(0xFF5E4D53))
val G_RED = listOf(Color(0xFFE0484E), Color(0xFFA82830))

fun marketOf(b: JSONObject, sym: String): JSONObject? {
    val a = b.optJSONArray("markets") ?: return null
    for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (x.optString("sym") == sym) return x }
    return null
}
fun chgOf(m: JSONObject?): Double? = if (m == null || m.isNull("chg") || !m.has("chg")) null else m.optDouble("chg")

/* ---------- DZIŚ ---------- */
fun LazyListScope.todayTab(b: JSONObject, wx: LiveWx?, go: (Int) -> Unit) {
    item { HeroCard(b, go) }
    item { WeatherCard(b, wx) }
    item {
        val e = marketOf(b, "ETH"); val c = marketOf(b, "BTC"); val p = b.optJSONObject("portfolio"); val t = b.optJSONObject("tiktok")
        StatGrid(listOfNotNull(
            e?.let { StatItem("Ethereum", it.s("price"), "zmiana 24h", "eth", G_ETH, chgOf(it)) },
            c?.let { StatItem("Bitcoin", it.s("price"), "zmiana 24h", "btc", G_BTC, chgOf(it)) },
            p?.takeIf { it.has("total") }?.let { StatItem("Wirtualny portfel", String.format(PLL, "%,.0f zł", it.optDouble("total")), "od startu 10 000 zł", "wallet", G_WINE, it.optDouble("pct")) },
            t?.takeIf { it.has("views") }?.let { StatItem("TikTok " + it.s("handle"), it.s("views"), it.s("videos") + " filmów · " + it.s("range"), "tt", G_DARK) }
        ))
    }
    item { GymTodayCard { go(2) } }
    item { EpisodeCard(b) }
    item { GameCard(b) }
    item {
        val cal = b.optJSONArray("calendar"); val mail = b.optJSONArray("mail"); val macro = b.optJSONArray("macro")
        CardBox("Kalendarz", LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM", PLL))) {
            WeekStrip(b)
            Spacer(Modifier.height(8.dp))
            val ev = ArrayList<Pair<String, String>>()
            cal?.let { for (i in 0 until it.length()) { val x = it.getJSONObject(i); ev.add(x.s("title") to (x.s("when").ifBlank { x.s("date") })) } }
            macro?.let { for (i in 0 until minOf(3, it.length())) { val x = it.getJSONObject(i); ev.add(x.s("title") to x.s("when")) } }
            if (ev.isEmpty()) P("Brak wydarzeń.", size = 13)
            ev.take(4).forEach { (t, w) -> EventRow(t, w) }
            if ((mail?.length() ?: 0) > 0) { Spacer(Modifier.height(8.dp)); B("Poczta", 14); ItemsList(mail, { it.s("title") }, { it.s("text") }) }
            else if (b.optBoolean("mailChecked")) P("Poczta: nic nie czeka na Twoją odpowiedź.", Mute, 12)
        }
    }
    b.optJSONObject("idea")?.let { idea ->
        item { CardBox("Pomysł dnia na grę") { B(idea.s("title")); P(idea.s("text"), size = 13) } }
    }
}

@Composable
fun EventRow(title: String, w: String) {
    val pal = LocalPal.current
    Row(Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (pal.dark) Color(0x14FFFFFF) else Color(0x8CFFFFFF)).height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(Wine2))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) { Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink); Text(w, fontSize = 12.sp, color = Soft) }
    }
}

@Composable
fun WeekStrip(b: JSONObject) {
    val today = LocalDate.now()
    val mon = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val evDays = HashSet<String>()
    b.optJSONArray("calendar")?.let { for (i in 0 until it.length()) evDays.add(it.getJSONObject(i).s("date")) }
    b.optJSONArray("macro")?.let { for (i in 0 until it.length()) evDays.add(it.getJSONObject(i).s("date")) }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until 7) {
            val d = mon.plusDays(i.toLong()); val on = d == today
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) HeroBrush else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(d.format(DateTimeFormatter.ofPattern("EEE", PLL)).replace(".", ""), fontSize = 11.sp, color = if (on) Color.White.copy(alpha = .85f) else Soft)
                Text(d.dayOfMonth.toString(), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Ink)
                Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(if (evDays.contains(d.toString())) (if (on) Color.White else Wine2) else Color.Transparent))
            }
        }
    }
}

@Composable
fun HeroCard(b: JSONObject, go: (Int) -> Unit) {
    val ex = b.optJSONObject("exam")
    val days = ex?.let { runCatching { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(it.s("date"))) }.getOrNull() }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(HeroBrush).border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(22.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Twój dzień w skrócie", color = Color.White.copy(alpha = .82f), fontSize = 12.sp, modifier = Modifier.weight(1f))
            if (days != null && days >= 0) Text("Egzamin za $days dni", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.background(Color(0x2EFFFFFF), RoundedCornerShape(50)).border(1.dp, Color(0x4DFFFFFF), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) {
                Text(b.s("headline"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp)
                Text(b.s("heroSub"), color = Color.White.copy(alpha = .85f), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
            }
            if (days != null && days >= 0) {
                Spacer(Modifier.width(10.dp))
                ExamRing(days)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            Text("Zadanie dnia", color = Color(0xFF7A1D36), fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable { go(4) }.padding(horizontal = 14.dp, vertical = 7.dp))
            Text("Rynki i portfel", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x26FFFFFF)).border(1.dp, Color(0x59FFFFFF), RoundedCornerShape(50)).clickable { go(1) }.padding(horizontal = 14.dp, vertical = 7.dp))
        }
        b.optJSONArray("acts")?.let { a ->
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i)
                Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(14.dp)).padding(12.dp)) {
                    Text(x.s("t"), color = Color(0xFFFFD9E2), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                    Text(x.s("p"), color = Color.White.copy(alpha = .9f), fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
    }
}

@Composable
fun ExamRing(days: Long) {
    val start = LocalDate.of(2026, 12, 1); val end = LocalDate.of(2027, 1, 12)
    val total = ChronoUnit.DAYS.between(start, end).toFloat()
    val p = (ChronoUnit.DAYS.between(start, LocalDate.now()).toFloat() / total).coerceIn(0f, 1f)
    Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 7.dp.toPx()
            drawArc(Color(0x2EFFFFFF), -90f, 360f, false, style = Stroke(w))
            drawArc(Color.White, -90f, 360f * p, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$days", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("dni", color = Color.White.copy(alpha = .85f), fontSize = 10.sp)
        }
    }
}

@Composable
fun WeatherCard(b: JSONObject, wx: LiveWx?) {
    val w = b.optJSONObject("weather")
    val live = wx != null
    val sub = if (live) "na żywo · " + java.time.Instant.ofEpochMilli(wx!!.fetchedAt).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) else (w?.optJSONObject("source")?.optString("name") ?: "")
    CardBox("Pogoda · Głogówek", sub) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val icon = if (live) Weather.icon(wx!!.code) else (w?.s("icon")?.ifBlank { "cloud" } ?: "cloud")
            Icon(Ico.get(icon), null, tint = Wine2, modifier = Modifier.size(56.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                val temp = if (live) fmtT(wx!!.temp) else (w?.opt("temp")?.toString() ?: "–")
                Text("$temp°", fontSize = 46.sp, fontWeight = FontWeight.Bold, color = Ink, lineHeight = 48.sp)
                val desc = if (live) Weather.desc(wx!!.code) + ", odczuwalna " + fmtT(wx.feels) + "°" else (w?.s("desc") ?: "")
                P(desc, size = 13)
            }
        }
        if (live) {
            val x = wx!!
            P(listOfNotNull(
                x.todayMin?.let { mn -> x.todayMax?.let { mx -> "dziś od ${fmtT(mn)}° do ${fmtT(mx)}°" } },
                "wiatr ${Math.round(x.wind)} km/h",
                x.sunset?.let { "zachód $it" }
            ).joinToString(" · "), Mute, 12)
            val now = java.time.LocalDateTime.now().withMinute(0).withSecond(0).withNano(0)
            val hrs = x.hours.filter { !it.time.isBefore(now) }.take(8)
            if (hrs.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(hrs) { h ->
                        Column(Modifier.clip(RoundedCornerShape(12.dp)).background(WineL.copy(alpha = .6f)).padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(h.time.format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 11.sp, color = Soft)
                            Icon(Ico.get(Weather.icon(h.code)), null, tint = Wine2, modifier = Modifier.size(18.dp).padding(vertical = 1.dp))
                            Text(fmtT(h.temp) + "°", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                }
            }
            if (x.tomorrowMin != null && x.tomorrowMax != null)
                P("Jutro: " + (x.tomorrowCode?.let { Weather.desc(it).lowercase(PLL) + ", " } ?: "") + "od ${fmtT(x.tomorrowMin)}° do ${fmtT(x.tomorrowMax)}°", Mute, 12)
            Text("Dane pogodowe: Open-Meteo.com", fontSize = 10.sp, color = Mute, modifier = Modifier.padding(top = 6.dp))
        } else if (w != null) {
            P(w.s("details"), Mute, 12); P(w.s("tomorrow"), Mute, 12)
        }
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
        Row(Modifier.clickable { open() }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(if (done) G_GREEN else G_WINE)), contentAlignment = Alignment.Center) {
                Icon(Ico.get("dumb"), null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                if (w != null) { B((if (done) "✓ Zrobione: " else "Dziś: ") + w.name, 17); P(w.focus + " · " + w.ex.size + " ćwiczeń · " + w.time, size = 12) }
                else {
                    B("Dziś odpoczynek", 17)
                    plan.next(today.plusDays(1))?.let { (d, nw) -> P("Następny: " + d.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLL)) + " – " + nw.name, size = 12) }
                }
            }
        }
    }
}

@Composable
fun EpisodeCard(b: JSONObject) {
    val e = b.optJSONObject("episode") ?: return
    val pl = e.optJSONObject("plan")
    CardBox("Dziś nagrywasz i wrzucasz", pl?.optString("name")) {
        if (e.s("title").isBlank() || e.s("date") != LocalDate.now().toString()) {
            P(if (e.s("title").isNotBlank()) "Odcinek z " + e.s("date") + ": " + e.s("title") + ". Dzisiejszy pojawi się po porannej aktualizacji." else e.s("note").ifBlank { "Na dziś nie ma odcinka w planie." }, size = 13)
            return@CardBox
        }
        B(e.s("title"), 17)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            listOf(e.s("format"), if (e.s("goal").isNotBlank()) "cel: " + e.s("goal") else "", e.s("length")).filter { it.isNotBlank() }.forEach { Pill(it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeBox("TikTok", e.s("tiktok"), Modifier.weight(1f)); TimeBox("YouTube Shorts", e.s("youtube"), Modifier.weight(1f))
        }
        Labeled("Hak w 1. sekundzie: ", e.s("hook")); Labeled("Pytanie do widza: ", e.s("question")); Labeled("Przygotuj w grze: ", e.s("prepare"))
        Labeled("Trend: ", e.s("trend")); Labeled("Jutro: ", e.s("next"))
        pl?.let { LinkText("Otwórz plan tygodnia", it.optString("url")) }
    }
}

@Composable
fun TimeBox(label: String, v: String, modifier: Modifier) {
    val pal = LocalPal.current
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(if (pal.dark) Color(0x14FFFFFF) else Color(0x80FFFFFF)).border(1.dp, pal.border, RoundedCornerShape(14.dp)).padding(10.dp)) {
        Text(label, fontSize = 11.sp, color = Mute); Text(v, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

@Composable
fun GameCard(b: JSONObject) {
    val g = b.optJSONObject("game") ?: return
    if (!g.has("visits") || g.isNull("visits")) {
        CardBox("Wizard Tycoon: Elements", "Roblox") { P(g.s("note").ifBlank { "Statystyki gry pojawią się po porannej aktualizacji." }, size = 13) }
        return
    }
    StatGrid(listOf(
        StatItem("Gracze teraz", g.s("playing"), "online", "users", G_GREEN),
        StatItem("Wizyty łącznie", g.s("visits"), if (g.has("visitsChg") && !g.isNull("visitsChg")) "+" + g.s("visitsChg") + " od wczoraj" else "", "game", G_WINE),
        StatItem("Ulubione", g.s("favorites"), "", "trend", G_BTC),
        StatItem("Oceny", if (g.has("likePct") && !g.isNull("likePct")) g.s("likePct") + "%" else "–", g.s("likes") + " 👍 · " + g.s("dislikes") + " 👎", "users", G_RED)
    ))
}

/* ---------- RYNKI ---------- */
fun LazyListScope.marketsTab(b: JSONObject) {
    item { if (b.s("marketsNote").isNotBlank()) CardBox { P(b.s("marketsNote"), size = 13) } }
    b.optJSONObject("session")?.let { s -> if (!s.optBoolean("weekend")) item { SessionCard(s) } }
    item {
        val ms = b.optJSONArray("markets")
        val list = (0 until (ms?.length() ?: 0)).map { ms!!.getJSONObject(it) }
        StatGrid(list.map {
            val sym = it.s("sym")
            val (ic, g) = when (sym) { "ETH" -> "eth" to G_ETH; "BTC" -> "btc" to G_BTC; "SPY" -> "chart" to G_GREEN; else -> "wallet" to G_GREY }
            StatItem(it.s("name"), it.s("price"), if (chgOf(it) != null) "zmiana 24h" else "kurs", ic, g, chgOf(it))
        })
    }
    b.optJSONObject("portfolio")?.let { p ->
        item { PortfolioChartCard(p) }
        item { CardBox("Co wpływa na wynik") { ItemsList(p.optJSONArray("points"), { it.s("b") }, { it.s("p") }); LinkText("Otwórz panel portfela", p.s("link")) } }
    }
    b.optJSONObject("session")?.let { s -> if (s.optBoolean("weekend")) item { SessionCard(s) } }
    item { CardBox("Krypto: co się dzieje") { ItemsList(b.optJSONArray("crypto"), { it.s("title") }, { it.s("text") }, { it.src() }) } }
    item {
        CardBox("Kalendarz makro", "godziny polskie") {
            ItemsList(b.optJSONArray("macro"), { it.s("when") + ": " + it.s("title") + (if (it.optBoolean("inWindow")) " · w Twoim oknie" else "") }, { it.s("text") }, { it.src() })
            P(b.s("macroNote"), Mute, 12)
        }
    }
}

@Composable
fun PortfolioBars(h: JSONArray?) {
    if (h == null || h.length() < 2) return
    val vals = (0 until h.length()).map { h.getJSONObject(it).optDouble("v") }
    val mn = vals.min(); val mx = vals.max(); val lo = mn - (mx - mn) * .7; val hi = mx + (mx - mn) * .05 + 0.01
    val wine2 = Wine2; val wine = Wine
    Row(Modifier.fillMaxWidth().height(110.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        for (i in 0 until h.length()) {
            val x = h.getJSONObject(i)
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                val frac = ((x.optDouble("v") - lo) / (hi - lo)).toFloat().coerceIn(0.05f, 1f)
                Box(Modifier.fillMaxWidth().fillMaxHeight(frac * .82f).clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(Brush.verticalGradient(listOf(wine2, if (i == h.length() - 1) Color(0xFFC24A6A) else Color(0xFF7A1D36)))))
                Text(x.s("d"), fontSize = 9.sp, color = Soft, maxLines = 1)
            }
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
    item(key = "gym-results-$tick") { ResultsCard() }
    item(key = "gym-history-$tick") { HistoryCard() }
    item(key = "gym-weight-$tick") { WeightCard(changed) }
    item(key = "gym-plan") { GymPlanCard() }
    item(key = "gym-tips") {
        val plan = GymPlan.get(LocalContext.current)
        CardBox("Zasady") { plan.tips.forEach { t -> val p = t.split(" — ", limit = 2); Labeled(p[0] + " — ", p.getOrElse(1) { "" }) } }
    }
}

@Composable
fun GymWorkoutCard(changed: () -> Unit, compactTitle: Boolean = false) {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    val today = LocalDate.now()
    val tw = plan.workoutFor(today)
    val nx = if (tw != null) today to tw else plan.next(today.plusDays(1))
    var done by remember { mutableStateOf(Repo.isDone(ctx, today)) }
    CardBox(if (tw != null) "Trening na dziś" else "Następny trening", nx?.first?.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLL))) {
        if (nx == null) { P("Brak zaplanowanych treningów."); return@CardBox }
        val (day, w) = nx
        var ticks by remember(day) { mutableStateOf(w.ex.count { Repo.isExDone(ctx, day, it.n) }) }
        val shown = if (day == today && done) w.ex.size else ticks
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { B(w.name, 20); P(w.focus + " · " + w.time, size = 13) }
            if (day == today) Text("$shown/${w.ex.size}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (shown == w.ex.size) Up else Wine)
        }
        if (day == today) {
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(WineL)) {
                Box(Modifier.fillMaxWidth((shown.toFloat() / w.ex.size).coerceAtLeast(.02f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(if (shown == w.ex.size) Up else Wine2))
            }
            if (!compactTitle) P("Odhaczaj ćwiczenia kółkiem, wpisuj ciężar w polu kg.", Mute, 12)
        } else P("Dziś odpoczynek — poniżej podgląd następnego treningu.", Mute, 12)
        if (day == today) {
            Button(
                onClick = {
                    done = !done; Repo.setDone(ctx, today, done)
                    if (done) { w.ex.forEach { Repo.setExDone(ctx, today, it.n, true) }; ticks = w.ex.size }
                    changed()
                },
                colors = ButtonDefaults.buttonColors(containerColor = if (done) Up.copy(alpha = .18f) else Color(0xFF8E2443), contentColor = if (done) Up else Color.White),
                modifier = Modifier.padding(vertical = 8.dp)
            ) { Text(if (done) "Trening zrobiony ✓" else "Zrobiłem trening") }
        }
        if (compactTitle && day != today) return@CardBox
        w.ex.forEachIndexed { i, x ->
            ExerciseRow(i, x, day, changed, canTick = day == today) { on ->
                ticks = w.ex.count { Repo.isExDone(ctx, day, it.n) }
                if (ticks == w.ex.size && !done) { done = true; Repo.setDone(ctx, today, true) }
                if (!on && done && ticks < w.ex.size) { /* zostaw ręczny stan */ }
                changed()
            }
        }
    }
}

@Composable
fun ExerciseRow(i: Int, x: Exercise, day: LocalDate, changed: () -> Unit, canTick: Boolean = false, onTick: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val prev = remember(day, x.n) { Repo.lastKgBefore(ctx, day, x.n) }
    var txt by remember(day, x.n) { mutableStateOf(Repo.kg(ctx, day, x.n)?.let { fmtKg(it) } ?: "") }
    var edited by remember { mutableStateOf(false) }
    var ticked by remember(day, x.n) { mutableStateOf(Repo.isExDone(ctx, day, x.n) || (canTick && Repo.isDone(ctx, day))) }
    LaunchedEffect(txt) {
        if (!edited) return@LaunchedEffect
        delay(1200)
        Repo.setKg(ctx, day, x.n, txt.replace(',', '.').toDoubleOrNull())
        changed()
    }
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (pal.dark) Color(0x0FFFFFFF) else Color(0x80FFFFFF))
            .border(1.dp, pal.border, RoundedCornerShape(14.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (canTick) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(50)).background(if (ticked) Brush.linearGradient(G_GREEN) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                    .border(2.dp, if (ticked) Color(0xFF2E8B57) else Wine2.copy(alpha = .6f), RoundedCornerShape(50))
                    .clickable { ticked = !ticked; Repo.setExDone(ctx, day, x.n, ticked); onTick(ticked) },
                contentAlignment = Alignment.Center
            ) { if (ticked) Text("✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) else Text("${i + 1}", color = Wine, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        } else Num(i + 1)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(x.n, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (ticked) Soft else Ink)
            Text("${x.s} × ${x.r} · przerwa ${x.rest}", fontSize = 12.sp, color = Soft)
            x.alt?.let { Text("Zamiennik: $it", fontSize = 11.sp, color = Mute) }
            Text(prev?.let { "ostatnio: " + kgLabel(it) } ?: "pierwszy raz", fontSize = 11.sp, color = Mute)
        }
        OutlinedTextField(
            value = txt, onValueChange = { v -> if (v.length <= 6) { txt = v.filter { it.isDigit() || it == ',' || it == '.' }; edited = true } },
            singleLine = true, placeholder = { Text("kg") }, modifier = Modifier.width(86.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
    }
}

fun kgLabel(v: Double): String = if (v == 0.0) "masa ciała" else fmtKg(v) + " kg"
fun fmtKg(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(PLL, "%.1f", v)

@Composable
fun GymCalendarCard() {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val plan = remember { GymPlan.get(ctx) }
    val today = LocalDate.now()
    val done = Repo.doneDays(ctx)
    var mon = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val ahead = (0..6).any { val d = mon.plusDays(it.toLong()); !d.isBefore(today) && plan.workoutFor(d) != null && d !in done }
    val nextWk = !ahead && today.dayOfWeek == java.time.DayOfWeek.SUNDAY
    if (nextWk) mon = mon.plusWeeks(1)
    CardBox("Kalendarz treningów", "3 tygodnie") {
        Row { listOf("pn", "wt", "śr", "cz", "pt", "sb", "nd").forEach { Text(it, fontSize = 11.sp, color = Mute, modifier = Modifier.weight(1f), textAlign = TextAlign.Center) } }
        for (wk in 0 until 3) {
            Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until 7) {
                    val d = mon.plusDays((wk * 7 + i).toLong())
                    val w = plan.workoutFor(d); val isDone = d in done; val note = plan.notes[d]
                    val bg = when { w == null -> (if (pal.dark) Color(0x0DFFFFFF) else Color(0x59FFFFFF)); isDone -> Up.copy(alpha = .18f); d.isBefore(today) -> Down.copy(alpha = .10f); else -> WineL }
                    val fg = when { w == null -> Mute; isDone -> Up; d.isBefore(today) -> Down; else -> Wine }
                    Column(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(bg)
                            .then(if (d == today) Modifier.border(2.dp, Wine2, RoundedCornerShape(10.dp)) else if (note != null) Modifier.border(1.dp, Gold, RoundedCornerShape(10.dp)) else Modifier)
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
        Text(fmtKg(last) + " kg", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Ink)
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
                Text(fmtKg(v) + " kg", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink)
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
    for (i in 0 until 14) { val d = mon.plusDays(i.toLong()); if (d.isBefore(plan.from) && !d.isBefore(today)) plan.workoutFor(d)?.let { order.add(d.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLL)) to it) } }
    plan.workouts["A"]?.let { order.add("od 21.12, na zmianę z B" to it) }
    plan.workouts["B"]?.let { order.add("od 21.12, na zmianę z A" to it) }
    val wine = Wine; val ink = Ink
    CardBox("Cały plan") {
        order.forEach { (lab, w) ->
            val k = lab + w.id
            Column(Modifier.fillMaxWidth().clickable { open = if (open == k) null else k }.padding(vertical = 7.dp)) {
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = wine)) { append(if (open == k) "▾ " else "▸ ") }
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ink)) { append(w.name) }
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
            val y = b.optJSONObject("youtube")
            StatGrid(listOfNotNull(
                StatItem("Wyświetlenia TikTok", t.s("views"), t.s("videos") + " filmów · " + t.s("range"), "tt", G_DARK),
                StatItem("Średnio na film", t.s("avg"), "TikTok", "chart", G_WINE),
                StatItem("Obserwujący", t.s("followers"), (if (t.optInt("followersChg") >= 0) "+" else "") + t.s("followersChg") + " w 7 dni", "users", G_GREEN),
                y?.let { StatItem("Wyświetlenia YouTube", it.s("views"), it.s("range") + " · " + it.s("subs") + " subów", "play", G_RED) }
            ))
        }
        item {
            CardBox("Filmy z 7 dni", "wyświetlenia") {
                val l = t.optJSONArray("list")
                val mx = (0 until (l?.length() ?: 0)).maxOfOrNull { l!!.getJSONObject(it).optDouble("views") } ?: 1.0
                val cols = listOf(Color(0xFF7A1D36), Color(0xFFA3304F), Color(0xFFC2577A), Color(0xFFD98BA2), Color(0xFFC9A9B1), Color(0xFFB9A3A8))
                for (i in 0 until (l?.length() ?: 0)) {
                    val x = l!!.getJSONObject(i)
                    Column(Modifier.padding(vertical = 5.dp)) {
                        Row { Text(x.s("title"), fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(x.s("views"), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink) }
                        Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50)).background(WineL.copy(alpha = .5f))) {
                            Box(Modifier.fillMaxWidth((x.optDouble("views") / mx).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(cols[i % cols.size]))
                        }
                    }
                }
                P(t.s("note"), Mute, 12)
            }
        }
    }
    b.optJSONObject("youtube")?.let { y -> if (y.s("note").isNotBlank()) item { CardBox("YouTube · Duo Anvil Games", y.s("range")) { P(y.s("note"), size = 13) } } }
    item { GameCard(b) }
    b.optJSONObject("idea")?.let { idea ->
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(HeroBrush).padding(18.dp)) {
                Text("Pomysł dnia na grę", color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
                Text(idea.s("title"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
                Text(idea.s("text"), color = Color.White.copy(alpha = .9f), fontSize = 14.sp, lineHeight = 20.sp)
                Text(idea.s("why"), color = Color.White.copy(alpha = .7f), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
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
                                Box(Modifier.width(100.dp).height(6.dp).clip(RoundedCornerShape(50)).background(WineL.copy(alpha = .6f))) {
                                    Box(Modifier.fillMaxWidth((sc / 100f).coerceIn(0.03f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Wine2))
                                }
                                Text("  Zainteresowanie $sc/100", fontSize = 11.sp, color = Soft)
                            }
                        }
                        P(x.s("text"), size = 13)
                        if (x.s("how").isNotBlank()) Text("Jak wykorzystać: " + x.s("how"), fontSize = 13.sp, color = Ink, lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 4.dp).fillMaxWidth().background(Wine2.copy(alpha = .10f), RoundedCornerShape(10.dp)).padding(8.dp))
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
        CardBox("Odliczanie", "część praktyczna") {
            Text((days ?: 0).toString(), fontSize = 80.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 82.sp, color = Wine)
            P("dni do egzaminu INF.03 (12 stycznia 2027)", size = 13)
        }
    }
    ex.optJSONObject("task")?.let { t ->
        item {
            CardBox("Zadanie dnia", "JavaScript") {
                B(t.s("title"), 16); P(t.s("text"), size = 13)
                if (t.s("code").isNotBlank()) Text(t.s("code"), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color(0xFFF6E6EA), lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A1A1F)).padding(12.dp))
            }
        }
    }
    ex.optJSONArray("tips")?.let { a ->
        item { CardBox("Do zapamiętania") { for (i in 0 until a.length()) { val p = a.optString(i).split(" — ", limit = 2); Labeled(p[0] + " — ", p.getOrElse(1) { "" }) } } }
    }
}
