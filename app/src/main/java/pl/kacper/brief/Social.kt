package pl.kacper.brief

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.util.Locale

private val PLX = Locale("pl", "PL")
val TT_COL = Color(0xFF2A1A1F)
val YT_COL = Color(0xFFD0444B)
fun n0(v: Number?): String = if (v == null) "–" else String.format(PLX, "%,d", v.toLong())
fun chgP(a: Int?, b: Int?): Double? = if (a == null || b == null || b == 0) null else ((a - b) * 100.0 / b).let { Math.round(it).toDouble() }
private fun JSONObject.i(k: String): Int? = if (has(k) && !isNull(k)) optInt(k) else null

/* ===================== KANAŁ: wyniki TikTok i YouTube ===================== */
fun LazyListScope.socialTab(b: JSONObject?) {
    val so = b?.optJSONObject("social")
    if (so == null) { item { CardBox("TikTok i YouTube") { P("Wyniki pojawią się po porannej aktualizacji.", size = 13) } }; return }
    val tot = so.optJSONObject("total") ?: JSONObject(); val wk = so.optJSONObject("week") ?: JSONObject(); val pv = wk.optJSONObject("prev") ?: JSONObject()
    item(key = "so-stats") {
        StatGrid(listOf(
            StatItem("Wyświetlenia łącznie", n0(tot.i("views")), "TikTok " + n0(tot.i("tiktok")) + " · YT " + n0(tot.i("youtube")), "play", G_WINE),
            StatItem("Ten tydzień", n0(wk.i("views")), wk.s("range") + " · razem", "chart", G_GREEN, chgP(wk.i("views"), pv.i("views"))),
            StatItem("TikTok · tydzień", n0(wk.i("tiktok")), wk.s("ttNote").ifBlank { wk.s("range") }, "tt", G_DARK, chgP(wk.i("tiktok"), pv.i("tiktok"))),
            StatItem("YouTube · tydzień", n0(wk.i("youtube")), wk.s("ytRange").ifBlank { wk.s("range") }, "play", G_RED, chgP(wk.i("youtube"), pv.i("youtube")))
        ))
    }
    so.optJSONArray("weeks")?.takeIf { it.length() > 0 }?.let { a ->
        item(key = "so-weeks") {
            val weeks = (maxOf(0, a.length() - 6) until a.length()).map { a.getJSONObject(it) }
            CardBox("Tydzień po tygodniu", "wyświetlenia") {
                WeeksChart(weeks)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { Dot(TT_COL, "TikTok"); Dot(YT_COL, "YouTube") }
                P("YouTube: wszystkie wyświetlenia kanału w tygodniu (z 2–3-dniowym opóźnieniem). TikTok: wyświetlenia filmów wrzuconych w danym tygodniu.", Mute, 11)
            }
        }
    }
    item(key = "so-split") {
        val f = so.optJSONObject("followers") ?: JSONObject()
        val tt = tot.i("tiktok") ?: 0; val yt = tot.i("youtube") ?: 0; val sum = (tt + yt).coerceAtLeast(1)
        CardBox("Według platformy", "łącznie") {
            Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50))) {
                Box(Modifier.weight((tt.toFloat() / sum).coerceAtLeast(.01f)).fillMaxHeight().background(TT_COL))
                Box(Modifier.weight((yt.toFloat() / sum).coerceAtLeast(.01f)).fillMaxHeight().background(YT_COL))
            }
            Row(Modifier.padding(top = 6.dp)) {
                Text("TikTok " + (tt * 100 / sum) + "%", fontSize = 12.sp, color = Soft, modifier = Modifier.weight(1f))
                Text("YouTube " + (yt * 100 / sum) + "%", fontSize = 12.sp, color = Soft)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeBox("Obserwujący TikTok", n0(f.i("tiktok")), Modifier.weight(1f))
                TimeBox("Subskrybenci YT", n0(f.i("youtube")), Modifier.weight(1f))
            }
        }
    }
    so.optJSONArray("top")?.takeIf { it.length() > 0 }?.let { a ->
        item(key = "so-top") {
            val ctx = LocalContext.current
            CardBox("Najpopularniejsze filmy", "od początku kanału") {
                val mx = (0 until a.length()).maxOf { a.getJSONObject(it).optDouble("views") }.coerceAtLeast(1.0)
                val cols = listOf(Color(0xFF7A1D36), Color(0xFFA3304F), Color(0xFFC2577A), Color(0xFFD98BA2))
                for (i in 0 until a.length()) {
                    val x = a.getJSONObject(i); val yt = x.s("platform") == "youtube"
                    Column(Modifier.padding(vertical = 5.dp).clickable { x.s("url").takeIf { it.startsWith("https://") }?.let { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (yt) "YT" else "TT", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(if (yt) YT_COL else TT_COL).padding(horizontal = 5.dp, vertical = 1.dp))
                            Text("  " + x.s("title"), fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(n0(x.i("views")), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink)
                        }
                        Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(WineL.copy(alpha = .5f))) {
                            Box(Modifier.fillMaxWidth((x.optDouble("views") / mx).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(if (yt) YT_COL else cols[i % cols.size]))
                        }
                    }
                }
                P(so.s("topNote"), Mute, 11)
            }
        }
    }
}

@Composable
fun Dot(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c)); Text("  $t", fontSize = 12.sp, color = Soft)
}

@Composable
fun WeeksChart(weeks: List<JSONObject>) {
    val tm = rememberTextMeasurer()
    val soft = Soft; val ttc = if (LocalPal.current.dark) Color(0xFFCDB8BE) else TT_COL
    Canvas(Modifier.fillMaxWidth().height(170.dp)) {
        val mx = weeks.maxOf { maxOf(it.optDouble("tt"), it.optDouble("yt")) }.coerceAtLeast(1.0)
        val bottom = size.height - 18.dp.toPx(); val top = 16.dp.toPx()
        val slot = size.width / weeks.size; val bw = (slot * .28f).coerceAtMost(26.dp.toPx())
        val st = TextStyle(fontSize = 9.sp, color = soft); val stb = TextStyle(fontSize = 9.sp, color = soft, fontWeight = FontWeight.Bold)
        weeks.forEachIndexed { i, w ->
            val cx = slot * i + slot / 2
            listOf(Triple(w.optDouble("tt"), ttc, cx - bw - 2.dp.toPx()), Triple(w.optDouble("yt"), YT_COL, cx + 2.dp.toPx())).forEach { (v, c, x) ->
                val h = ((bottom - top) * (v / mx)).toFloat().coerceAtLeast(2f)
                drawRoundRect(c, Offset(x, bottom - h), Size(bw, h), CornerRadius(5.dp.toPx()))
                val lbl = tm.measure(n0(v.toLong()), stb)
                drawText(lbl, topLeft = Offset(x + bw / 2 - lbl.size.width / 2, bottom - h - lbl.size.height - 1))
            }
            val wl = tm.measure(w.s("w"), st)
            drawText(wl, topLeft = Offset(cx - wl.size.width / 2, bottom + 4.dp.toPx()))
        }
    }
}

/** Skrót na Start. */
@Composable
fun SocialMiniCard(b: JSONObject?, open: () -> Unit) {
    val so = b?.optJSONObject("social") ?: return
    val tot = so.optJSONObject("total") ?: JSONObject(); val wk = so.optJSONObject("week") ?: JSONObject()
    CardBox("TikTok i YouTube", "wyniki →") {
        Row(Modifier.clickable { open() }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeBox("Łącznie", n0(tot.i("views")), Modifier.weight(1f))
            TimeBox("TikTok · tydz.", n0(wk.i("tiktok")), Modifier.weight(1f))
            TimeBox("YouTube · tydz.", n0(wk.i("youtube")), Modifier.weight(1f))
        }
        so.optJSONArray("top")?.optJSONObject(0)?.let { P("Najpopularniejszy: " + it.s("title") + " · " + n0(it.optInt("views")), Mute, 12) }
    }
}
