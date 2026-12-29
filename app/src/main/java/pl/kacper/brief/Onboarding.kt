package pl.kacper.brief

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/* ---------- Moduły do wyboru ---------- */
class Module(val id: String, val title: String, val desc: String, val icon: String, val personal: Boolean = false)

object Modules {
    val all = listOf(
        Module("weather", "Pogoda", "Na żywo dla Twojego miasta, wykres na 24 h", "sun"),
        Module("gym", "Siłownia", "Plan, serie, rekordy, levele i ranking ze znajomymi", "dumb"),
        Module("expenses", "Wydatki", "Szybkie dopisywanie, podsumowanie miesiąca, widżet", "wallet"),
        Module("exam", "Odliczanie do egzaminu", "Licznik, który czerwienieje im bliżej terminu", "book"),
        Module("markets", "Rynki i krypto", "Kursy, newsy i kalendarz makro (codziennie rano)", "chart"),
        Module("trends", "Trendy na świecie", "Co dziś jest popularne w sieci", "trend"),
        Module("calendar", "Kalendarz", "Twoje wydarzenia z Google — przez Claude'a", "cal", personal = true),
        Module("mail", "Poczta", "Ważne maile — przez Claude'a", "mail", personal = true),
        Module("social", "TikTok i YouTube", "Wyniki Twojego kanału — przez Claude'a", "play", personal = true),
        Module("game", "Gra na Roblox", "Statystyki gry i pomysły — przez Claude'a", "game", personal = true)
    )
    /** Moduły, które wymagają osobistego briefu od Claude'a: pokazujemy je, gdy dane już spływają albo moduł jest włączony. */
    fun available(ctx: Context, p: Profile?): List<Module> {
        val b = Store(ctx).brief()
        val has = mapOf("calendar" to "calendar", "mail" to "mailRecent", "social" to "social", "game" to "game")
        return all.filter { !it.personal || (p?.has(it.id) == true) || (b?.has(has[it.id] ?: it.id) == true) }
    }
}

/* ---------- Wyszukiwanie miasta (Open-Meteo, bez klucza) ---------- */
class Place(val name: String, val region: String, val lat: Double, val lon: Double)

suspend fun geocode(q: String): List<Place> = withContext(Dispatchers.IO) {
    runCatching {
        val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", q).addQueryParameter("count", "6").addQueryParameter("language", "pl").addQueryParameter("format", "json").build()
        val txt = Supa.http.newCall(Request.Builder().url(url).get().build()).execute().use { it.body?.string() ?: "{}" }
        val a = JSONObject(txt).optJSONArray("results") ?: JSONArray()
        (0 until a.length()).map { val o = a.getJSONObject(it); Place(o.getString("name"), listOf(o.optString("admin1"), o.optString("country")).filter { s -> s.isNotBlank() }.joinToString(", "), o.getDouble("latitude"), o.getDouble("longitude")) }
    }.getOrDefault(emptyList())
}

/**
 * Kreator (wizard = true: krok po kroku, przy pierwszym logowaniu) albo Ustawienia (wizard = false: wszystko na jednej stronie).
 */
@Composable
fun SetupScreen(wizard: Boolean, onDone: () -> Unit, onLogout: (() -> Unit)? = null, theme: String = "auto", onTheme: ((String) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(ctx) }
    val p0 = remember { store.profile() }
    var name by remember { mutableStateOf(p0?.name ?: "") }
    var city by remember { mutableStateOf(p0?.city ?: "") }
    var lat by remember { mutableStateOf(p0?.lat) }
    var lon by remember { mutableStateOf(p0?.lon) }
    var mods by remember { mutableStateOf(p0?.modules?.takeIf { it.isNotEmpty() } ?: setOf("weather", "gym", "expenses")) }
    var examName by remember { mutableStateOf(p0?.exam?.optString("name") ?: "") }
    var examDate by remember { mutableStateOf(p0?.exam?.optString("date") ?: "") }
    val curPlan = remember { p0?.gym }
    val hasPlan = curPlan?.optJSONObject("workouts")?.length()?.let { it > 0 } == true
    var tpl by remember { mutableStateOf(if (hasPlan) "keep" else "fbw") }
    var weight by remember { mutableStateOf(p0?.weight?.let { fmtKg(it) } ?: "") }
    var keys by remember { mutableStateOf(p0?.keyLifts ?: emptyList()) }
    var step by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var pickKeys by remember { mutableStateOf(false) }

    val steps = buildList { add("start"); add("mods"); if ("exam" in mods) add("exam"); if ("gym" in mods) add("gym") }
    val cur = steps.getOrElse(step) { steps.last() }

    fun save() {
        busy = true; err = null
        val ch = JSONObject().put("name", name.trim()).put("modules", JSONArray(mods.toList())).put("onboarded", true)
        ch.put("city", if (city.isBlank()) JSONObject.NULL else city).put("lat", lat ?: JSONObject.NULL).put("lon", lon ?: JSONObject.NULL)
        if ("exam" in mods && examDate.isNotBlank()) ch.put("exam", JSONObject().put("name", examName.trim().ifBlank { "egzamin" }).put("date", examDate)) else if ("exam" !in mods) ch.put("exam", JSONObject.NULL)
        weight.replace(',', '.').toDoubleOrNull()?.let { ch.put("weight", it) }
        if ("gym" in mods) {
            val k = keys.ifEmpty { if (tpl != "keep") GymTemplates.defaultKey(ctx, tpl) else emptyList() }
            val gym = if (tpl == "keep" && curPlan != null) JSONObject(curPlan.toString()).put("key", JSONArray(k)) else GymTemplates.build(ctx, if (tpl == "keep") "fbw" else tpl, k)
            ch.put("gym", gym)
        }
        scope.launch {
            err = Repo.saveProfile(ctx, ch)
            Weather.invalidate(ctx)
            busy = false
            if (err == null || !wizard) onDone()
        }
    }

    val pal = LocalPal.current
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (wizard) "WITAJ W PORANNYM BRIEFIE" else "USTAWIENIA", color = pal.onBg, letterSpacing = 3.sp, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(if (wizard) when (cur) { "start" -> "Zacznijmy"; "mods" -> "Co chcesz widzieć?"; "exam" -> "Twój egzamin"; else -> "Siłownia" } else "Dopasuj aplikację",
                    color = pal.onBg, fontSize = 28.sp, fontWeight = FontWeight.Bold, style = headShadow())
            }
        }
        if (wizard) Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.indices.forEach { i -> Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(if (i <= step) pal.onBg else pal.onBg.copy(alpha = .3f))) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!wizard || cur == "start") {
                CardBox("O Tobie") {
                    OutlinedTextField(name, { name = it.take(30) }, label = { Text("Imię (widać je w powitaniu i rankingu)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    CityPicker(city) { pl -> city = pl.name; lat = pl.lat; lon = pl.lon }
                }
            }
            if (!wizard || cur == "mods") {
                CardBox("Moduły", "${mods.size} wybrane") {
                    P("Zaznacz, co ma być w aplikacji. Zmienisz to kiedy chcesz w Ustawieniach.", Mute, 12)
                    Modules.available(ctx, p0).forEach { m ->
                        val on = m.id in mods
                        Row(
                            Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (on) WineL.copy(alpha = if (pal.dark) .25f else .7f) else Color.Transparent)
                                .border(1.dp, if (on) Wine2 else pal.border, RoundedCornerShape(16.dp))
                                .clickable { mods = if (on) mods - m.id else mods + m.id }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(if (on) Wine2 else Mute.copy(alpha = .3f)), contentAlignment = Alignment.Center) {
                                Icon(Ico.get(m.icon), null, tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(m.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink)
                                Text(m.desc, fontSize = 12.sp, color = Soft)
                            }
                            Text(if (on) "✓" else "", color = Wine, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                    }
                    if (Modules.available(ctx, p0).none { it.personal }) P("Kalendarz, poczta i inne osobiste moduły pojawią się, gdy podłączysz swojego Claude'a (wkrótce).", Mute, 12)
                }
            }
            if ((!wizard && "exam" in mods) || cur == "exam") {
                CardBox("Egzamin") {
                    OutlinedTextField(examName, { examName = it.take(30) }, label = { Text("Nazwa (np. INF.03, matura, prawko)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    val d = runCatching { LocalDate.parse(examDate) }.getOrNull()
                    OutlinedButton(onClick = {
                        val base = d ?: LocalDate.now().plusMonths(1)
                        DatePickerDialog(ctx, { _, y, m, dd -> examDate = LocalDate.of(y, m + 1, dd).toString() }, base.year, base.monthValue - 1, base.dayOfMonth).show()
                    }, modifier = Modifier.fillMaxWidth()) { Text(d?.let { "Data: " + it.format(DateTimeFormatter.ofPattern("d MMMM yyyy", PLL)) } ?: "Wybierz datę egzaminu") }
                }
            }
            if ((!wizard && "gym" in mods) || cur == "gym") {
                CardBox("Plan treningowy") {
                    val t = remember { GymTemplates.all(ctx).getJSONObject("templates") }
                    val opts = buildList { if (hasPlan) add("keep" to ("Zostaw obecny plan" to "Bez zmian — " + (curPlan?.optJSONObject("workouts")?.length() ?: 0) + " treningów w planie")); t.keys().forEach { k -> val o = t.getJSONObject(k); add(k to (o.getString("name") to o.getString("desc"))) } }
                    var lastN = -2
                    opts.forEach { (id, nd) ->
                        val nDays = if (id == "keep") -1 else t.getJSONObject(id).optInt("n", 0)
                        if (nDays != lastN) {
                            lastN = nDays
                            if (nDays >= 0) Text(when (nDays) { 0 -> "Bez planu"; else -> "$nDays dni w tygodniu" }, fontSize = 12.sp, color = Mute, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                        }
                        val on = tpl == id
                        Row(
                            Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, if (on) Wine2 else pal.border, RoundedCornerShape(14.dp))
                                .background(if (on) WineL.copy(alpha = if (pal.dark) .25f else .7f) else Color.Transparent).clickable { tpl = id }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = on, onClick = { tpl = id })
                            Column { Text(nd.first, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink); Text(nd.second, fontSize = 12.sp, color = Soft) }
                        }
                    }
                    if (tpl != "keep" && hasPlan) P("Nowy plan zastąpi obecny od najbliższego poniedziałku. Twoje wyniki zostają.", Down, 12)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(weight, { v -> weight = v.filter { it.isDigit() || it == ',' || it == '.' }.take(5) }, label = { Text("Masa ciała (kg) — do leveli siły") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Text("Kluczowe ćwiczenia (do 5)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                    P(if (keys.isEmpty()) "Nie wybrane — dobierzemy z planu." else keys.joinToString(" · ") { Catalog.name(it) }, size = 13)
                    Text("Wybierz kluczowe ćwiczenia", color = Wine, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp).clickable { pickKeys = true })
                }
            }
            if (!wizard) {
                CardBox("Wygląd i konto") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("auto" to "Jak telefon", "light" to "Jasny", "dark" to "Ciemny").forEach { (k, l) ->
                            val on = theme == k
                            Text(l, fontSize = 13.sp, color = if (on) Color.White else Ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Wine2 else WineL.copy(alpha = .6f)).clickable { onTheme?.invoke(k) }.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                    P("Zalogowano jako " + store.email, Mute, 12)
                    if (onLogout != null) TextButton(onClick = onLogout) { Text("Wyloguj", color = Down) }
                    if (!wizard) DiagnoseRow()
                }
                Spacer(Modifier.height(12.dp))
                ReminderCard()
                Spacer(Modifier.height(12.dp))
                SecurityCard()
            }
            err?.let { Note(it) }
        }
        Row(Modifier.fillMaxWidth().background(pal.nav).navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (wizard && step > 0) OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f)) { Text("Wstecz") }
            if (!wizard) OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) { Text("Anuluj") }
            val last = !wizard || step >= steps.size - 1
            Button(
                onClick = { if (last) save() else step++ },
                enabled = !busy && name.isNotBlank() && (cur != "mods" || mods.isNotEmpty() || !wizard),
                modifier = Modifier.weight(2f)
            ) { Text(if (busy) "Zapisuję…" else if (last) (if (wizard) "Gotowe" else "Zapisz") else "Dalej", fontWeight = FontWeight.Bold) }
        }
    }
    if (pickKeys) ExercisePicker(initial = keys, max = 5, onDismiss = { pickKeys = false }, onMulti = { keys = it; pickKeys = false })
}

@Composable
fun CityPicker(city: String, onPick: (Place) -> Unit) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Place>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    Text("Miasto do pogody: " + city.ifBlank { "nie wybrane" }, fontSize = 13.sp, color = Soft)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        OutlinedTextField(q, { q = it.take(40) }, label = { Text("Szukaj miasta") }, singleLine = true, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Button(onClick = { busy = true; scope.launch { res = geocode(q.trim()); busy = false } }, enabled = q.trim().length >= 2 && !busy) { Text(if (busy) "…" else "Szukaj") }
    }
    res.forEach { pl ->
        Text(pl.name + if (pl.region.isNotBlank()) " · " + pl.region else "", fontSize = 14.sp, color = Ink,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(pl); res = emptyList(); q = "" }.padding(vertical = 9.dp, horizontal = 4.dp))
    }
}


@Composable
fun DiagnoseRow() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var res by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        TextButton(onClick = { busy = true; res = null; scope.launch { res = Repo.diagnose(ctx); busy = false } }, enabled = !busy) {
            Text(if (busy) "Sprawdzam połączenie…" else "Sprawdź połączenie z serwerem")
        }
        val v = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
        Text("Wersja aplikacji: v$v", fontSize = 12.sp, color = Mute)
        res?.let { Text(it, fontSize = 12.sp, color = if (it.contains("BŁĄD")) Down else Soft, modifier = Modifier.padding(top = 4.dp)) }
    }
}


@Composable
fun ReminderCard() {
    val ctx = LocalContext.current
    val st = remember { Store(ctx) }
    var on by remember { mutableStateOf(st.remindOn) }
    var min by remember { mutableIntStateOf(st.remindMin) }
    fun save() { st.remindOn = on; st.remindMin = min; ReminderWorker.schedule(ctx) }
    CardBox("Przypomnienie o treningu") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Powiadomienie w dni treningowe", fontSize = 14.sp, color = Ink, fontWeight = FontWeight.SemiBold)
                Text("Tylko gdy trening na dziś nie jest jeszcze zrobiony", fontSize = 11.sp, color = Soft)
            }
            Switch(checked = on, onCheckedChange = { on = it; save() })
        }
        if (on) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Godzina:", fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
            Text("−", fontSize = 24.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { min = (min - 15 + 1440) % 1440; save() }.padding(horizontal = 14.dp))
            Text(String.format("%02d:%02d", min / 60, min % 60), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("+", fontSize = 24.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { min = (min + 15) % 1440; save() }.padding(horizontal = 14.dp))
        }
        if (!Notif.allowed(ctx)) P("Powiadomienia są wyłączone dla aplikacji — włącz je w ustawieniach telefonu.", Down, 12)
    }
}

@Composable
fun SecurityCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var has by remember { mutableStateOf<Boolean?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { has = Repo.hasRecoveryCode(ctx) }
    CardBox("Hasło i bezpieczeństwo") {
        Text("Kod odzyskiwania", fontSize = 14.sp, color = Ink, fontWeight = FontWeight.SemiBold)
        P(when (has) { true -> "Masz ustawiony kod. Jeśli go zgubisz, wygeneruj nowy — stary przestanie działać."; false -> "Nie masz jeszcze kodu. Bez niego zapomnianego hasła nie da się odzyskać."; else -> "Sprawdzam…" }, if (has == false) Down else Soft, 12)
        code?.let { c ->
            Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(Gold.copy(alpha = .18f)).padding(12.dp)) {
                Text(c, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Ink, letterSpacing = 2.sp)
                P("Zapisz go teraz (zrób zrzut ekranu albo przepisz). Pokazuję go tylko raz.", Ink, 12)
                Text("Kopiuj", color = Wine, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp).clickable {
                    (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("kod", c))
                    android.widget.Toast.makeText(ctx, "Skopiowano", android.widget.Toast.LENGTH_SHORT).show()
                })
            }
        }
        TextButton(onClick = { busy = true; scope.launch { val (c, e) = Repo.newRecoveryCode(ctx); code = c; msg = e; if (c != null) has = true; busy = false } }, enabled = !busy) {
            Text(if (has == true) "Wygeneruj nowy kod" else "Utwórz kod odzyskiwania")
        }
        Text("Zmień hasło", fontSize = 14.sp, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        OutlinedTextField(pass, { pass = it }, singleLine = true, label = { Text("Nowe hasło (min. 8 znaków)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        TextButton(onClick = { busy = true; scope.launch { msg = Repo.changePassword(ctx, pass) ?: "✓ Hasło zmienione"; if (msg!!.startsWith("✓")) pass = ""; busy = false } }, enabled = !busy && pass.length >= 8) { Text("Zapisz nowe hasło") }
        msg?.let { P(it, if (it.startsWith("✓")) Up else Down, 12) }
    }
}
