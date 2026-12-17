package pl.kacper.brief

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/* ===================== ZDJĘCIA PROFILOWE ===================== */
object Avatars {
    private val mem = LruCache<String, ImageBitmap>(30)
    suspend fun load(ctx: Context, url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        mem.get(url)?.let { return@withContext it }
        val f = File(ctx.cacheDir, "av_" + url.hashCode().toUInt().toString(16) + ".jpg")
        val bytes = if (f.exists()) f.readBytes() else runCatching {
            Supa.http.newCall(Request.Builder().url(url).build()).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
        }.getOrNull()?.also { f.writeBytes(it) }
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }?.also { mem.put(url, it) }
    }

    /** Kwadratowe 320×320 JPEG z wybranego zdjęcia (z obrotem z EXIF). */
    fun prepare(ctx: Context, uri: Uri): ByteArray? = runCatching {
        val cr = ctx.contentResolver
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (minOf(opts.outWidth, opts.outHeight) / (sample * 2) >= 320) sample *= 2
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val rot = cr.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
            }
        } ?: 0f
        val side = minOf(bmp.width, bmp.height)
        val m = Matrix().apply { postRotate(rot); val sc = 320f / side; postScale(sc, sc) }
        val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side, m, true)
        ByteArrayOutputStream().also { sq.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }.getOrNull()
}

@Composable
fun Avatar(url: String?, name: String, size: Dp = 44.dp, elite: Boolean = false) {
    val ctx = LocalContext.current
    var img by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) { if (url != null) img = Avatars.load(ctx, url) }
    Box(
        Modifier.size(size).clip(CircleShape).background(if (elite) Brush.linearGradient(ELITE) else HeroBrush)
            .then(if (elite) Modifier.border(2.dp, Color(0xFF63A9F2), CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val i = img
        if (i != null) Image(i, name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(name.trim().take(1).uppercase().ifBlank { "?" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
    }
}

/* ===================== ZAKŁADKA ZNAJOMI ===================== */
fun LazyListScope.gymFriends(tick: Int, changed: () -> Unit) {
    item(key = "f-me-$tick") { MyProfileCard(changed) }
    item(key = "f-add-$tick") { FriendsCard(tick) }
    item(key = "f-rank-$tick") { RankingCard(changed) }
}

@Composable
fun MyProfileCard(changed: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var prof by remember { mutableStateOf(Store(ctx).profile()) }
    var editing by remember { mutableStateOf(false) }
    var nick by remember { mutableStateOf(prof?.name ?: "") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { busy = true; msg = null
            scope.launch {
                val jpg = withContext(Dispatchers.IO) { Avatars.prepare(ctx, uri) }
                msg = if (jpg == null) "Nie udało się odczytać zdjęcia" else Repo.uploadAvatar(ctx, jpg)
                prof = Store(ctx).profile(); busy = false; changed()
            }
        }
    }
    val r = remember { GymStats.compute(ctx) }
    CardBox("Twój profil") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Avatar(prof?.avatar, prof?.name ?: "", 72.dp, r.elite)
                Box(Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(Wine2), contentAlignment = Alignment.Center) {
                    if (busy) CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp) else Text("📷", fontSize = 12.sp)
                }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                if (!editing) {
                    Text(prof?.name?.ifBlank { "Bez nicku" } ?: "Bez nicku", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                    Text((if (r.elite) "👑 " else "") + r.title + (r.level?.let { " · lvl " + fmtLv(it) } ?: ""), fontSize = 12.sp, color = Soft)
                    Text("Zmień nick", color = Wine, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp).clickable { nick = prof?.name ?: ""; editing = true })
                } else {
                    OutlinedTextField(nick, { nick = it.take(20) }, singleLine = true, label = { Text("Nick (2–20 znaków)") }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Zapisz", color = Wine, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                            if (nick.trim().length < 2) { msg = "Nick musi mieć co najmniej 2 znaki"; return@clickable }
                            scope.launch { msg = Repo.saveProfile(ctx, JSONObject().put("name", nick.trim())); prof = Store(ctx).profile(); editing = false; changed() }
                        })
                        Text("Anuluj", color = Mute, modifier = Modifier.clickable { editing = false })
                    }
                }
            }
        }
        if (!editing) P("Dotknij zdjęcia, żeby je zmienić. Widzą je tylko Twoi znajomi.", Mute, 11)
        msg?.let { P(it, Down, 12) }
    }
}

@Composable
fun FriendsCard(tick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val code = remember { Store(ctx).profile()?.code ?: "" }
    var list by remember { mutableStateOf<JSONArray?>(null) }
    var ver by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(ver, tick) { list = Repo.friends(ctx) }
    CardBox("Znajomi", list?.let { "${it.length()}" }) {
        /* mój kod */
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(HeroBrush).padding(14.dp)) {
            Text("TWÓJ KOD ZNAJOMEGO", color = Color.White.copy(alpha = .75f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(code.ifBlank { "…" }, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp, modifier = Modifier.weight(1f).clickable {
                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("kod", code))
                    Toast.makeText(ctx, "Skopiowano kod", Toast.LENGTH_SHORT).show()
                })
                Text("Wyślij", color = Wine, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).clickable {
                        val t = "Dodaj mnie w Porannym Briefie 💪 Mój kod: $code\n(Siłownia → Znajomi → wpisz kod)"
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Wyślij kod"))
                    }.padding(horizontal = 16.dp, vertical = 10.dp))
            }
            Text("Wyślij kod kumplowi albo wpisz jego kod poniżej — wystarczy, że zrobi to jedna osoba.", color = Color.White.copy(alpha = .8f), fontSize = 11.sp)
        }
        /* dodawanie */
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { v -> input = v.uppercase().filter { it.isLetterOrDigit() }.take(6) }, singleLine = true, placeholder = { Text("Kod znajomego") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                busy = true
                scope.launch { val res = Repo.addFriend(ctx, input); msg = res; busy = false; if (res.first) { input = ""; ver++ } }
            }, enabled = input.length == 6 && !busy, modifier = Modifier.height(54.dp), shape = RoundedCornerShape(14.dp)) { Text("Dodaj") }
        }
        msg?.let { (ok, t) -> P((if (ok) "✓ " else "") + t, if (ok) Up else Down, 12) }
        /* lista */
        val a = list
        if (a == null) P("Ładuję…", Mute, 12)
        else if (a.length() == 0) P("Nie masz jeszcze znajomych. Wymieńcie się kodami — potem zobaczycie się nawzajem w rankingu.", size = 13)
        else for (i in 0 until a.length()) {
            val o = a.getJSONObject(i); val st = o.optJSONObject("stats")
            val lv = st?.let { if (it.has("level") && !it.isNull("level")) it.optDouble("level") else null }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(o.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }, o.optString("name"), 42.dp, (lv ?: 0.0) >= 10)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(o.optString("name").ifBlank { "Bez nicku" }, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                    Text(if (o.optBoolean("share_gym") && st != null) st.optString("title", "Bez wyników") + " · ${st.optInt("workouts30")} treningów / 30 dni" else "nie pokazuje wyników siłowni",
                        fontSize = 11.sp, color = Soft)
                }
                if (lv != null) LevelChip(lv, small = true)
                Text("⋯", color = Mute, fontSize = 20.sp, modifier = Modifier.clip(CircleShape).clickable { removing = o }.padding(horizontal = 8.dp))
            }
        }
    }
    removing?.let { o ->
        AlertDialog(onDismissRequest = { removing = null },
            title = { Text("Usunąć " + o.optString("name") + " ze znajomych?") },
            text = { Text("Przestaniecie się widzieć w rankingu. Zawsze możecie dodać się ponownie kodem.") },
            confirmButton = { TextButton(onClick = { scope.launch { Repo.removeFriend(ctx, o.optString("friend_code")); removing = null; ver++ } }) { Text("Usuń") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Anuluj") } })
    }
}

/* ===================== AKTUALIZACJE APLIKACJI ===================== */
object Updates {
    const val REPO = "BUMIK12/poranny-brief-android"
    /** Zwraca (wersja, link do APK), jeśli na GitHubie jest nowsza wersja niż zainstalowana. */
    suspend fun check(ctx: Context): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val cur = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: return@runCatching null
            val o = Supa.http.newCall(Request.Builder().url("https://api.github.com/repos/$REPO/releases/latest").header("Accept", "application/vnd.github+json").build())
                .execute().use { r -> if (r.isSuccessful) JSONObject(r.body!!.string()) else null } ?: return@runCatching null
            val tag = o.optString("tag_name").removePrefix("v")
            fun n(v: String) = v.split('.').map { it.toIntOrNull() ?: 0 }
            val newer = n(tag).zip(n(cur)).firstOrNull { it.first != it.second }?.let { it.first > it.second } ?: false
            if (!newer) null else tag to (o.optJSONArray("assets")?.optJSONObject(0)?.optString("browser_download_url") ?: "https://github.com/$REPO/releases/latest")
        }.getOrNull()
    }
}

@Composable
fun UpdateBanner() {
    val ctx = LocalContext.current
    var upd by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(Unit) { upd = Updates.check(ctx) }
    val u = upd ?: return
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Color(0xFF2E8B57), Color(0xFF3FAF73))))
        .clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.second))) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Nowa wersja ${u.first}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Dotknij, pobierz i zainstaluj — dane zostają", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
        }
        Text("⬇", color = Color.White, fontSize = 22.sp, textAlign = TextAlign.Center)
    }
}
