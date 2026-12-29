package pl.kacper.brief

import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
val PLL = Locale("pl", "PL")

object Nav { val req = mutableIntStateOf(-1) }

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getIntExtra("tab", -1).takeIf { it >= 0 }?.let { Nav.req.intValue = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        intent?.getIntExtra("tab", -1)?.takeIf { it >= 0 }?.let { Nav.req.intValue = it }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        RefreshWorker.schedule(this)
        SocialWorker.schedule(this)
        ReminderWorker.schedule(this)
        Notif.channels(this)
        if (android.os.Build.VERSION.SDK_INT >= 33 && !Notif.allowed(this)) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 77)
        setContent { Root() }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            Weather.refresh(this@MainActivity)
            Repo.refresh(this@MainActivity)
            Widgets.updateAll(this@MainActivity)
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
                var onboarded by remember { mutableStateOf(store.profile()?.onboarded == true) }
                if (!logged) LoginScreen { logged = true; onboarded = Store(ctx).profile()?.onboarded == true }
                else if (!onboarded) SetupScreen(wizard = true, onDone = { onboarded = true; (ctx as? ComponentActivity)?.lifecycleScope?.launch { Widgets.updateAll(ctx) } })
                else MainScreen(
                    theme = theme,
                    onTheme = { t ->
                        theme = t; store.theme = t
                        (ctx as? ComponentActivity)?.lifecycleScope?.launch { Widgets.updateAll(ctx) }
                    },
                    onLogout = { store.logout(); logged = false; onboarded = false }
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
    var forgot by remember { mutableStateOf(false) }
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(store.email) }
    var pass by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val pal = LocalPal.current
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Spacer(Modifier.height(40.dp))
        Text("PORANNY BRIEF", color = pal.onBg, letterSpacing = 5.sp, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(if (register) "Załóż konto" else "Zaloguj się", color = pal.onBg, fontSize = 34.sp, fontWeight = FontWeight.Bold, style = headShadow())
        Text(if (register) "Wpisz nick, e-mail i hasło — i gotowe." else "Twoje dane, Twój plan, Twoje wyniki.", color = pal.onBg.copy(alpha = .85f), fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))
        Glass {
            if (register) {
                OutlinedTextField(name, { name = it.take(20) }, label = { Text("Nick") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(email, { email = it.trim() }, label = { Text("E-mail") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(pass, { pass = it }, label = { Text(if (register) "Hasło (min. 8 znaków)" else "Hasło") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            err?.let { Text(it, color = Down, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    busy = true; err = null
                    scope.launch {
                        try {
                            if (register) Repo.signup(ctx, email, pass, code, name) else Repo.login(ctx, email, pass)
                            Repo.refresh(ctx); Widgets.updateAll(ctx); onDone()
                        } catch (e: Exception) { err = e.message ?: "Nie udało się" }
                        busy = false
                    }
                },
                enabled = !busy && email.isNotBlank() && pass.isNotBlank() && (!register || (name.trim().length >= 2 && pass.length >= 8)),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Chwila…" else if (register) "Załóż konto" else "Zaloguj") }
            TextButton(onClick = { register = !register; err = null }, modifier = Modifier.fillMaxWidth()) {
                Text(if (register) "Mam już konto — zaloguj" else "Nie masz konta? Załóż je")
            }
            if (!register) TextButton(onClick = { forgot = true }, modifier = Modifier.fillMaxWidth()) { Text("Nie pamiętam hasła", color = Mute) }
        }
    }
    if (forgot) ResetPasswordDialog(email) { forgot = false }
}

@Composable
fun ResetPasswordDialog(email0: String, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(email0) }
    var code by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Nowe hasło") },
        text = {
            Column {
                if (ok) { Text("✓ Hasło zmienione. Zaloguj się nowym hasłem.", color = Up); return@Column }
                Text("Wpisz kod odzyskiwania (12 znaków), który zapisałeś w Ustawieniach → Hasło i bezpieczeństwo.", fontSize = 13.sp, color = Soft)
                OutlinedTextField(email, { email = it.trim() }, singleLine = true, label = { Text("E-mail") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                OutlinedTextField(code, { code = it.uppercase().take(14) }, singleLine = true, label = { Text("Kod, np. ABCD-EFGH-JKLM") }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                OutlinedTextField(pass, { pass = it }, singleLine = true, label = { Text("Nowe hasło (min. 8 znaków)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                msg?.let { Text(it, color = Down, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                Text("Nie masz kodu? Poproś Kacpra — może ustawić Ci nowe hasło.", fontSize = 11.sp, color = Mute, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            if (ok) TextButton(onClick = onDismiss) { Text("OK") }
            else TextButton(enabled = !busy && email.contains("@") && code.filter { it.isLetterOrDigit() }.length == 12 && pass.length >= 8, onClick = {
                busy = true; scope.launch { msg = Repo.resetPassword(email, code, pass); ok = msg == null; busy = false }
            }) { Text(if (busy) "Chwila…" else "Ustaw hasło") }
        },
        dismissButton = { if (!ok) TextButton(onClick = onDismiss) { Text("Anuluj") } })
}

/** Na Starcie: przypomnienie o kodzie odzyskiwania, dopóki go nie ma. */
@Composable
fun SecureBanner(open: () -> Unit) {
    val ctx = LocalContext.current
    var has by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { has = Repo.hasRecoveryCode(ctx) }
    if (has != false) return
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Gold.copy(alpha = .2f)).clickable { open() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🔐", fontSize = 22.sp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("Zabezpiecz konto", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
            Text("Utwórz kod odzyskiwania — bez niego zapomnianego hasła nie da się odzyskać", fontSize = 12.sp, color = Soft)
        }
        Text("›", fontSize = 22.sp, color = Mute)
    }
}

private data class Tab(val key: String, val title: String, val icon: String, val subs: List<Pair<String, String>> = emptyList())

private fun buildTabs(p: Profile?): List<Tab> {
    val m = p?.modules ?: emptySet()
    val out = arrayListOf(Tab("start", "Start", "home"))
    val plan = listOfNotNull(if ("calendar" in m) "cal" to "Kalendarz" else null, if ("mail" in m) "mail" to "Poczta" else null)
    if (plan.isNotEmpty()) out.add(Tab("plan", "Plan", "cal", plan))
    if ("gym" in m) out.add(Tab("gym", "Siłownia", "dumb", listOf("train" to "Trening", "prog" to "Postępy", "rank" to "Znajomi")))
    val fin = listOfNotNull(if ("expenses" in m) "exp" to "Wydatki" else null, if ("markets" in m) "mkt" to "Rynki i portfel" else null)
    if (fin.isNotEmpty()) out.add(Tab("fin", "Finanse", "wallet", fin))
    val kan = listOfNotNull(if ("social" in m) "social" to "Wyniki" else null, if ("game" in m) "game" to "Gra" else null, if ("trends" in m) "trends" to "Trendy" else null)
    if (kan.isNotEmpty()) out.add(Tab("kanal", if (kan.size == 1 && kan[0].first == "trends") "Trendy" else "Kanał", if (kan.size == 1 && kan[0].first == "trends") "trend" else "play", kan))
    if ("exam" in m) out.add(Tab("nauka", "Nauka", "book"))
    return out
}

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
    var prof by remember { mutableStateOf(store.profile()) }
    var tabKey by rememberSaveable { mutableStateOf("start") }
    var subKey by rememberSaveable { mutableStateOf<String?>(null) }
    var gymTick by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    val tabs = buildTabs(prof)
    val curTab = tabs.firstOrNull { it.key == tabKey } ?: tabs.first()
    val sub = subKey?.takeIf { s -> curTab.subs.any { it.first == s } } ?: curTab.subs.firstOrNull()?.first
    /* przejście: "zakładka" albo "zakładka:podzakładka" */
    val go: (String) -> Unit = { v -> tabKey = v.substringBefore(":"); subKey = v.substringAfter(":", "").ifBlank { null } }
    val navReq = Nav.req.intValue
    LaunchedEffect(navReq) {
        if (navReq >= 0) { go(when (navReq) { 2 -> "gym"; 3 -> "fin:exp"; 4 -> "kanal:social"; 5 -> "nauka"; 6 -> "gym:rank"; 7 -> "gym:train"; else -> "start" }); Nav.req.intValue = -1 }
    }

    fun reload(force: Boolean) {
        busy = true
        scope.launch {
            wx = Weather.refresh(ctx, if (force) 0 else 15)
            msg = Repo.refresh(ctx)
            if (!store.loggedIn) { onLogout(); return@launch }
            Exp.sync(ctx)
            brief = store.brief(); prof = store.profile(); gymTick++; busy = false
            Widgets.updateAll(ctx)
        }
    }
    LaunchedEffect(Unit) { reload(false) }
    // pogoda odświeża się sama co 15 minut, gdy aplikacja jest otwarta
    LaunchedEffect(Unit) { while (true) { delay(15 * 60_000L); wx = Weather.refresh(ctx) } }

    ProfileNav.code.value?.let { c -> FriendProfileScreen(c) { ProfileNav.code.value = null } }
    val workoutAt = WorkoutNav.at.value
    if (workoutAt != null) {
        WorkoutScreen(workoutAt, WorkoutNav.day.value) { WorkoutNav.at.value = null; gymTick++; scope.launch { Repo.syncGym(ctx); Widgets.updateAll(ctx) } }
        return
    }
    if (showSettings) {
        SetupScreen(wizard = false, onDone = { showSettings = false; prof = store.profile(); brief = store.brief(); gymTick++; reload(true) }, onLogout = onLogout, theme = theme, onTheme = onTheme)
        return
    }
    Column(Modifier.fillMaxSize()) {
        /* nagłówek jak na komputerze: biały tytuł na tle + przyciski */
        Row(Modifier.statusBarsPadding().padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val title = if (curTab.key == "start") greet() + (prof?.name?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: "") else curTab.title
                Text(title, color = pal.onBg, fontSize = 28.sp, fontWeight = FontWeight.Bold, style = headShadow(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val d = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PLL)).replaceFirstChar { it.uppercase() }
                Text(d + (wx?.let { " · " + fmtT(it.temp) + "°C, " + Weather.desc(it.code).lowercase(PLL) } ?: ""), color = pal.onBg.copy(alpha = .88f), fontSize = 13.sp, style = headShadow())
            }
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = pal.onBg, strokeWidth = 2.dp)
            HeadButton(if (theme == "dark") "moon" else if (theme == "light") "sun" else "auto") {
                onTheme(when (theme) { "auto" -> "light"; "light" -> "dark"; else -> "auto" })
            }
            HeadButton("refresh") { reload(true) }
            HeadButton("gear") { showSettings = true }
        }
        Text(
            "Motyw: " + when (theme) { "dark" -> "ciemny"; "light" -> "jasny"; else -> "jak w telefonie" } + " · dane z " + (brief?.optString("asOf") ?: "–") + " · v" + (runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"),
            color = pal.onBg.copy(alpha = .75f), fontSize = 11.sp, style = headShadow(), modifier = Modifier.padding(start = 20.dp, bottom = 4.dp)
        )
        val b = brief
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            msg?.let { m -> item { Note(m) } }
            if (curTab.key == "start") item(key = "upd") { UpdateBanner() }
            if (curTab.key == "start" && prof?.has("gym") == true) item(key = "inv") { InviteBanner { go("gym:rank") } }
            if (curTab.key == "start") item(key = "sec") { SecureBanner { showSettings = true } }
            if (b == null && (curTab.key == "plan" || curTab.key == "kanal")) item { CardBox { P("Brak danych. Poranne zadanie zapisze tu brief po najbliższej aktualizacji (codziennie ok. 9:15).") } }
            val changed: () -> Unit = { gymTick++; scope.launch { Repo.syncGym(ctx); Widgets.updateAll(ctx) } }
            val expChanged: () -> Unit = { gymTick++; scope.launch { Exp.sync(ctx); Widgets.updateAll(ctx); gymTick++ } }
            if (curTab.subs.size > 1) item(key = "seg-${curTab.key}") {
                Segmented(curTab.subs.map { it.second }, curTab.subs.indexOfFirst { it.first == sub }.coerceAtLeast(0)) { subKey = curTab.subs[it].first }
            }
            when (curTab.key) {
                "start" -> startTab(b, wx, gymTick, changed, go, prof)
                "plan" -> if (sub == "mail") mailTab(b) else calendarTab(b)
                "gym" -> when (sub) { "prog" -> gymProgress(gymTick, changed); "rank" -> gymFriends(gymTick, changed); else -> gymTrain(gymTick, changed) { showSettings = true } }
                "fin" -> if (sub == "mkt") { if (b != null) marketsTab(b) } else expensesSection(gymTick, expChanged)
                "kanal" -> when (sub) { "game" -> gameSection(b); "trends" -> trendsSection(b); else -> socialTab(b) }
                "nauka" -> studyTab(b)
            }
        }
        /* dolne menu w stylu szklanego paska */
        Row(
            Modifier.fillMaxWidth().background(pal.nav).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tabs.forEach { t ->
                val on = curTab.key == t.key
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) (if (pal.dark) Color(0x22FFFFFF) else Color.White) else Color.Transparent)
                        .clickable { tabKey = t.key; subKey = null }.padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Ico.get(t.icon), t.title, tint = if (on) Wine else Soft, modifier = Modifier.size(22.dp))
                    Text(t.title, fontSize = 10.5.sp, color = if (on) Wine else Soft, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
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
            p?.takeIf { it.has("total") }?.let { StatItem("Wirtualny portfel", String.format(PLL, "%,.0f zł", it.optDouble("total")), "od startu 10 000 zł", "wallet", G_WINE, it.optDouble("pct")) }
        ))
    }
    item { GymTodayCard { go(2) } }
    item { GameCard(b) }
    item {
        val cal = b.optJSONArray("calendar"); val mail = b.optJSONArray("mail"); val macro = b.optJSONArray("macro")
        val ctx = LocalContext.current
        var sel by remember { mutableStateOf(LocalDate.now()) }
        var wk by remember { mutableIntStateOf(0) }
        CardBox("Kalendarz", "dotknij dnia") {
            WeekStrip(b, sel, wk, { sel = it }, { wk += it })
            Spacer(Modifier.height(8.dp))
            val t0 = LocalDate.now()
            Text(when (sel) { t0 -> "Dziś"; t0.plusDays(1) -> "Jutro"; t0.minusDays(1) -> "Wczoraj"; else -> sel.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PLL)).replaceFirstChar { it.uppercase() } },
                fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
            val its = dayItems(ctx, b, sel)
            if (its.isEmpty()) P(if (sel.isAfter(t0.plusDays(13))) "Brief zna wydarzenia na 2 tygodnie do przodu." else "Nic zaplanowanego.", size = 13)
            its.forEach { DayRow(it) }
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
fun WeekStrip(b: JSONObject, sel: LocalDate, wk: Int, onSel: (LocalDate) -> Unit, onWeek: (Int) -> Unit) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    val mon = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).plusWeeks(wk.toLong())
    val evDays = HashSet<String>()
    b.optJSONArray("calendar")?.let { for (i in 0 until it.length()) evDays.add(it.getJSONObject(i).s("date")) }
    b.optJSONArray("macro")?.let { for (i in 0 until it.length()) evDays.add(it.getJSONObject(i).s("date")) }
    val plan = remember { GymPlan.get(ctx) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("‹", fontSize = 22.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onWeek(-1); onSel(sel.minusWeeks(1)) }.padding(horizontal = 6.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until 7) {
            val d = mon.plusDays(i.toLong()); val on = d == today; val isSel = d == sel
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) HeroBrush else Brush.linearGradient(listOf(if (isSel) WineL else Color.Transparent, if (isSel) WineL else Color.Transparent)))
                    .then(if (isSel && !on) Modifier.border(1.dp, Wine2, RoundedCornerShape(12.dp)) else if (isSel) Modifier.border(2.dp, Gold, RoundedCornerShape(12.dp)) else Modifier)
                    .clickable { onSel(d) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(d.format(DateTimeFormatter.ofPattern("EEE", PLL)).replace(".", ""), fontSize = 11.sp, color = if (on) Color.White.copy(alpha = .85f) else Soft)
                Text(d.dayOfMonth.toString(), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(if (evDays.contains(d.toString())) (if (on) Color.White else Wine2) else Color.Transparent))
                    if (plan.workoutFor(d) != null || Repo.isDone(ctx, d)) Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(if (on) Color.White else if (Repo.isDone(ctx, d)) Up else Gold))
                }
            }
        }
        }
        Text("›", fontSize = 22.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onWeek(1); onSel(sel.plusWeeks(1)) }.padding(horizontal = 6.dp))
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

/* ---------- SIŁOWNIA (pomocnicze; reszta w Gym2.kt) ---------- */
fun kgLabel(v: Double): String = if (v == 0.0) "masa ciała" else fmtKg(v) + " kg"
fun fmtKg(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(PLL, "%.1f", v)

@Composable
fun GymCalendarCard() {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var ver by remember { mutableIntStateOf(0) }
    val plan = remember(ver) { GymPlan.get(ctx) }
    val today = LocalDate.now()
    val done = remember(ver) { Repo.doneDays(ctx) }
    val logged = remember(ver) { Repo.history(ctx).values.flatMap { l -> l.map { it.first } }.toSet() }
    var shift by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf(today) }
    var moving by remember { mutableStateOf<LocalDate?>(null) }   // przenoszony trening
    var hover by remember { mutableStateOf<LocalDate?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    val bounds = remember { HashMap<LocalDate, androidx.compose.ui.geometry.Rect>() }
    if (plan.isEmpty && done.isEmpty() && logged.isEmpty()) return
    val mon = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).plusWeeks(shift.toLong() - 1)
    fun canMove(d: LocalDate) = !d.isBefore(today) && plan.workoutFor(d) != null && d !in done
    fun drop(from: LocalDate, to: LocalDate) {
        if (to == from) return
        if (to.isBefore(today)) { msg = "Nie da się przenieść treningu na dzień, który już minął"; return }
        if (to in done) { msg = "Ten dzień ma już zrobiony trening"; return }
        scope.launch {
            val n1 = plan.workoutFor(from)?.name; val n2 = plan.workoutFor(to)?.name
            val err = Repo.moveWorkout(ctx, from, to)
            msg = err ?: (n1 + " → " + to.format(DateTimeFormatter.ofPattern("EEEE d.MM", PLL)) + (n2?.let { " (zamiana z: $it)" } ?: ""))
            sel = to; ver++; Repo.syncGym(ctx)
        }
    }
    CardBox("Kalendarz treningów", if (moving != null) "wybierz nowy dzień" else "przytrzymaj, by przenieść") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹", fontSize = 22.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { shift -= 3 }.padding(horizontal = 10.dp))
            Text(mon.format(DateTimeFormatter.ofPattern("d.MM")) + " – " + mon.plusDays(20).format(DateTimeFormatter.ofPattern("d.MM")), fontSize = 13.sp, color = Soft, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            if (shift != 0) Text("dziś", fontSize = 12.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { shift = 0; sel = today }.padding(horizontal = 8.dp))
            Text("›", fontSize = 22.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { shift += 3 }.padding(horizontal = 10.dp))
        }
        moving?.let { m ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(Gold.copy(alpha = .18f)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Przenosisz: " + (plan.workoutFor(m)?.name ?: "") + " — dotknij nowego dnia", fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f))
                Text("Anuluj", color = Wine, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { moving = null; hover = null })
            }
        }
        Row { listOf("pn", "wt", "śr", "cz", "pt", "sb", "nd").forEach { Text(it, fontSize = 11.sp, color = Mute, modifier = Modifier.weight(1f), textAlign = TextAlign.Center) } }
        for (wk in 0 until 3) {
            Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until 7) {
                    val d = mon.plusDays((wk * 7 + i).toLong())
                    val w = plan.workoutFor(d); val isDone = d in done || (w == null && d in logged); val note = plan.notes[d]
                    val bg = when { d == moving -> Gold.copy(alpha = .35f); d == hover && moving != null -> Gold.copy(alpha = .22f); isDone -> Up.copy(alpha = .18f); w == null -> (if (pal.dark) Color(0x0DFFFFFF) else Color(0x59FFFFFF)); d.isBefore(today) -> Down.copy(alpha = .10f); else -> WineL }
                    val fg = when { isDone -> Up; w == null -> Mute; d.isBefore(today) -> Down; else -> Wine }
                    Column(
                        Modifier.weight(1f).heightIn(min = 48.dp)
                            .onGloballyPositioned { bounds[d] = it.boundsInRoot() }
                            .clip(RoundedCornerShape(10.dp)).background(bg)
                            .then(when { d == hover && moving != null -> Modifier.border(2.dp, Gold, RoundedCornerShape(10.dp)); d == sel -> Modifier.border(2.dp, Ink, RoundedCornerShape(10.dp)); d == today -> Modifier.border(2.dp, Wine2, RoundedCornerShape(10.dp)); note != null -> Modifier.border(1.dp, Gold, RoundedCornerShape(10.dp)); else -> Modifier })
                            .pointerInput(d, ver, shift) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        if (canMove(d)) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); moving = d; hover = d; msg = null }
                                        else msg = if (plan.workoutFor(d) == null) "Tego dnia nie ma treningu do przeniesienia" else "Można przenosić tylko treningi od dziś w przód, jeszcze nie zrobione"
                                    },
                                    onDrag = { change, _ ->
                                        if (moving == d) {
                                            val o = bounds[d]?.topLeft ?: return@detectDragGesturesAfterLongPress
                                            val p = o + change.position
                                            hover = bounds.entries.firstOrNull { it.value.contains(p) }?.key ?: hover
                                        }
                                    },
                                    onDragEnd = { val m = moving; val h = hover; if (m != null && m == d && h != null && h != d) { moving = null; hover = null; drop(m, h) } },
                                    onDragCancel = { }
                                )
                            }
                            .clickable {
                                val m = moving
                                if (m != null) { moving = null; hover = null; if (d != m) drop(m, d) } else sel = d
                            }.padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(d.dayOfMonth.toString(), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                        val lbl = w?.name?.replace("Całe ciało ", "")?.replace("Dół + brzuch", "Dół") ?: if (isDone) "dodatk." else null
                        if (lbl != null) Text((if (isDone) "✓" else "") + lbl, fontSize = 9.sp, color = fg, maxLines = 1)
                    }
                }
            }
        }
        msg?.let { P(it, if (it.contains("→")) Up else Down, 12) }
        val wkStart = GymStats.weekOf(today); var pl = 0; var got = 0
        for (i in 0 until 7) { val d = wkStart.plusDays(i.toLong()); if (plan.workoutFor(d) != null) { pl++; if (d in done) got++ } }
        Text("Ten tydzień: $got / $pl · razem ${done.size}", fontSize = 13.sp, color = Soft, modifier = Modifier.padding(top = 10.dp))
        P("Przytrzymaj zaplanowany trening i przeciągnij go na inny dzień — albo przytrzymaj, puść i dotknij nowego dnia.", Mute, 11)
        key(sel, ver) { GymDayDetail(sel) { ver++ } }
    }
}

/** Co było (albo będzie) danego dnia: plan, zapisane serie, notatka. Przytrzymanie ćwiczenia zaznacza je do usunięcia. */
@Composable
fun GymDayDetail(d: LocalDate, onChanged: () -> Unit = {}) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    var ver by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf(setOf<String>()) }
    val plan = remember { GymPlan.get(ctx) }
    val w = plan.workoutFor(d)
    val hide = remember(ver) { Repo.hidden(ctx, d).toSet() }
    val ids = remember(ver) { ((w?.ex?.map { it.id }?.filter { it !in hide } ?: emptyList()) + Repo.extras(ctx, d) + Repo.history(ctx).filter { (_, l) -> l.any { it.first == d } }.keys).distinct() }
    val isDone = Repo.isDone(ctx, d)
    val editable = !d.isBefore(today)
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WineL.copy(alpha = if (LocalPal.current.dark) .18f else .45f)).padding(12.dp)) {
        Text(when (d) { today -> "Dziś"; today.plusDays(1) -> "Jutro"; today.minusDays(1) -> "Wczoraj"; else -> d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PLL)).replaceFirstChar { it.uppercase() } }
            + (w?.let { " · " + it.name } ?: ""), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink)
        plan.notes[d]?.let { P("📌 $it", Gold, 12) }
        Text(when { isDone -> "✓ Trening zrobiony"; w == null && ids.isEmpty() -> "Dzień wolny"; d.isBefore(today) && ids.none { Repo.sets(ctx, d, it).isNotEmpty() } -> "Trening opuszczony"; d.isAfter(today) -> "Zaplanowany" + (w?.time?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""); else -> "Do zrobienia" },
            fontSize = 12.sp, color = if (isDone) Up else Soft)
        if (sel.isNotEmpty()) { Spacer(Modifier.height(6.dp)); SelectionBar(sel.size, { sel = emptySet() }) { Repo.removeFromDay(ctx, d, sel); sel = emptySet(); ver++; onChanged() } }
        ids.forEachIndexed { i, id ->
            ExRow(id, d, w?.ex?.firstOrNull { it.id == id }, sel.isNotEmpty(), id in sel,
                onClick = { if (sel.isNotEmpty()) sel = if (id in sel) sel - id else sel + id else if (!d.isAfter(today)) WorkoutNav.open(todayIds(ctx, d).second.indexOf(id).coerceAtLeast(0), d) },
                onLong = { if (editable) sel = if (id in sel) sel - id else sel + id })
        }
        if (editable && hide.isNotEmpty()) Text("↺ Przywróć usunięte z planu (${hide.size})", color = Mute, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp).clickable { Repo.setHidden(ctx, d, emptyList()); ver++; onChanged() })
        if (sel.isEmpty() && d == today && ids.isNotEmpty()) Text("▶ Otwórz trening", color = Wine, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp).clickable { WorkoutNav.open(0) })
        if (sel.isEmpty() && d.isBefore(today)) Text(if (ids.any { Repo.sets(ctx, d, it).isNotEmpty() }) "✎ Edytuj ten trening" else "✎ Uzupełnij ten trening", color = Wine, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.padding(top = 8.dp).clickable { WorkoutNav.open(0, d) })
    }
}

@Composable
fun WeightCard(changed: () -> Unit) {
    val ctx = LocalContext.current
    val plan = remember { GymPlan.get(ctx) }
    var list by remember { mutableStateOf(Repo.weights(ctx)) }
    var txt by remember { mutableStateOf("") }
    CardBox("Waga", "raz w tygodniu, rano") {
        val w0 = if (plan.weight0 > 0) plan.weight0 else list.firstOrNull()?.second ?: 0.0
        val last = list.lastOrNull()?.second ?: w0
        Text(if (last > 0) fmtKg(last) + " kg" else "–", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Ink)
        val ch = Math.round((last - w0) * 10) / 10.0
        P(if (list.isEmpty()) (if (w0 > 0) "Start: ${fmtKg(w0)} kg. " else "") + "Zapisuj wagę raz w tygodniu — liczy się do leveli siły." else (if (ch >= 0) "+" else "−") + fmtKg(kotlin.math.abs(ch)) + " kg od startu (${fmtKg(w0)} kg)", size = 13)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            OutlinedTextField(txt, { v -> txt = v.filter { it.isDigit() || it == ',' || it == '.' }.take(5) }, singleLine = true, placeholder = { Text("kg") },
                modifier = Modifier.width(100.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Spacer(Modifier.width(10.dp))
            Button(onClick = {
                val v = txt.replace(',', '.').toDoubleOrNull()
                if (v != null && v in 30.0..250.0) { Repo.setWeight(ctx, LocalDate.now(), v); list = Repo.weights(ctx); txt = ""; changed() }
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

/* ---------- KANAŁ: gra i trendy ---------- */
fun LazyListScope.gameSection(b0: JSONObject?) {
    val b = b0 ?: return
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
}

fun LazyListScope.trendsSection(b0: JSONObject?) {
    val b = b0 ?: return
    if (b.optJSONObject("trends") == null) item { CardBox("Trendy na świecie") { P("Trendy pojawią się po porannej aktualizacji.", size = 13) } }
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

/* ---------- przełącznik podzakładek ---------- */
@Composable
fun Segmented(names: List<String>, sel: Int, pick: (Int) -> Unit) {
    val pal = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (pal.dark) Color(0x33000000) else Color(0x40FFFFFF)).padding(4.dp)) {
        names.forEachIndexed { i, n ->
            val on = i == sel
            Text(n, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Wine else pal.onBg, textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) (if (pal.dark) pal.card else Color.White) else Color.Transparent).clickable { pick(i) }.padding(vertical = 9.dp))
        }
    }
}
