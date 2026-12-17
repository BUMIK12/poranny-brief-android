package pl.kacper.brief

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.time.LocalDateTime

/* ---------- Pogoda na żywo: Open-Meteo (bez klucza), miasto z profilu ---------- */
data class HourWx(val time: LocalDateTime, val temp: Double, val code: Int)
data class LiveWx(
    val temp: Double, val feels: Double, val code: Int, val wind: Double, val isDay: Boolean,
    val todayMax: Double?, val todayMin: Double?, val sunset: String?,
    val tomorrowMax: Double?, val tomorrowMin: Double?, val tomorrowCode: Int?,
    val hours: List<HourWx>, val fetchedAt: Long
)

object Weather {
    private fun url(lat: Double, lon: Double) = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
        "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
        "&hourly=temperature_2m,weather_code&forecast_hours=25" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunset&forecast_days=2" +
        "&timezone=auto&wind_speed_unit=kmh"

    /** Współrzędne z profilu (domyślnie Głogówek). */
    private fun coords(ctx: Context): Pair<Double, Double> {
        val p = Store(ctx).profile()
        return (p?.lat ?: 50.3537) to (p?.lon ?: 17.8616)
    }

    fun invalidate(ctx: Context) { ctx.getSharedPreferences("brief", Context.MODE_PRIVATE).edit().putLong("wxAt", 0).apply() }

    fun cached(ctx: Context): LiveWx? {
        val p = ctx.getSharedPreferences("brief", Context.MODE_PRIVATE)
        val raw = p.getString("wx", null) ?: return null
        return runCatching { parse(JSONObject(raw), p.getLong("wxAt", 0)) }.getOrNull()
    }

    /** Pobiera pogodę, jeśli zapis jest starszy niż [maxAgeMin] minut. */
    suspend fun refresh(ctx: Context, maxAgeMin: Int = 15): LiveWx? = withContext(Dispatchers.IO) {
        val p = ctx.getSharedPreferences("brief", Context.MODE_PRIVATE)
        val at = p.getLong("wxAt", 0)
        val (lat, lon) = coords(ctx)
        val loc = "$lat,$lon"
        if (p.getString("wxLoc", null) == loc && System.currentTimeMillis() - at < maxAgeMin * 60_000L) return@withContext cached(ctx)
        try {
            val txt = Supa.http.newCall(Request.Builder().url(url(lat, lon)).get().build()).execute().use { r ->
                if (!r.isSuccessful) return@withContext cached(ctx)
                r.body?.string() ?: return@withContext cached(ctx)
            }
            val now = System.currentTimeMillis()
            val parsed = parse(JSONObject(txt), now)
            p.edit().putString("wx", txt).putLong("wxAt", now).putString("wxLoc", loc).apply()
            parsed
        } catch (e: Exception) { cached(ctx) }
    }

    private fun parse(o: JSONObject, at: Long): LiveWx {
        val c = o.getJSONObject("current")
        val d = o.optJSONObject("daily")
        val h = o.optJSONObject("hourly")
        fun dv(k: String, i: Int): Double? = d?.optJSONArray(k)?.let { if (it.length() > i && !it.isNull(i)) it.getDouble(i) else null }
        val hours = ArrayList<HourWx>()
        if (h != null) {
            val t = h.getJSONArray("time"); val tt = h.getJSONArray("temperature_2m"); val cc = h.getJSONArray("weather_code")
            for (i in 0 until t.length()) hours.add(HourWx(LocalDateTime.parse(t.getString(i)), tt.getDouble(i), cc.getInt(i)))
        }
        return LiveWx(
            temp = c.getDouble("temperature_2m"), feels = c.optDouble("apparent_temperature", c.getDouble("temperature_2m")),
            code = c.optInt("weather_code"), wind = c.optDouble("wind_speed_10m", 0.0), isDay = c.optInt("is_day", 1) == 1,
            todayMax = dv("temperature_2m_max", 0), todayMin = dv("temperature_2m_min", 0),
            sunset = d?.optJSONArray("sunset")?.optString(0)?.takeLast(5),
            tomorrowMax = dv("temperature_2m_max", 1), tomorrowMin = dv("temperature_2m_min", 1),
            tomorrowCode = d?.optJSONArray("weather_code")?.let { if (it.length() > 1) it.getInt(1) else null },
            hours = hours, fetchedAt = at
        )
    }

    fun desc(code: Int): String = when (code) {
        0 -> "Bezchmurnie"
        1 -> "Przeważnie pogodnie"
        2 -> "Częściowe zachmurzenie"
        3 -> "Pochmurno"
        45, 48 -> "Mgła"
        51, 53, 55 -> "Mżawka"
        56, 57 -> "Marznąca mżawka"
        61, 63 -> "Deszcz"
        65 -> "Ulewa"
        66, 67 -> "Marznący deszcz"
        71, 73 -> "Śnieg"
        75 -> "Intensywny śnieg"
        77 -> "Ziarna śniegu"
        80, 81, 82 -> "Przelotny deszcz"
        85, 86 -> "Przelotny śnieg"
        95 -> "Burza"
        96, 99 -> "Burza z gradem"
        else -> "—"
    }

    fun icon(code: Int): String = when (code) {
        0, 1 -> "sun"
        2, 3 -> "cloud"
        45, 48 -> "fog"
        71, 73, 75, 77, 85, 86 -> "snow"
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99 -> "rain"
        else -> "cloud"
    }

    fun emoji(code: Int): String = when (icon(code)) { "sun" -> "☀"; "fog" -> "🌫"; "snow" -> "❄"; "rain" -> "🌧"; else -> "☁" }
}

fun fmtT(t: Double): String = Math.round(t).toString().replace("-", "−")

/* ---------- Ikony liniowe jak na komputerze ---------- */
object Ico {
    private val P = mapOf(
        "home" to "M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z",
        "chart" to "M4 20V10M10 20V4M16 20v-7M22 20H2",
        "book" to "M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2zM4 21V5",
        "play" to "M6 5h12a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z|M10 9l5 3-5 3z",
        "dumb" to "M6 7v10M3 9.5v5M18 7v10M21 9.5v5M6 12h12",
        "eth" to "M12 2l7 10-7 4-7-4zM5 13.5l7 8.5 7-8.5-7 4z",
        "btc" to "M8 4v16M11 4v2M11 18v2M8 6h6a3 3 0 0 1 0 6H8h7a3 3 0 0 1 0 6H8",
        "wallet" to "M6 6h12a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z|M3 10h18M16 15h2",
        "tt" to "M14 3v11a4 4 0 1 1-4-4M14 3c0 3 2 5 5 5",
        "snow" to "M12 2v20M3.3 7l17.4 10M3.3 17L20.7 7M9.5 3.5L12 6l2.5-2.5M9.5 20.5L12 18l2.5 2.5",
        "sun" to "M7.5 12a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0 -9 0|M12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M4.9 19.1l1.8-1.8M17.3 6.7l1.8-1.8",
        "cloud" to "M7 18a5 5 0 1 1 1-9.9A6 6 0 0 1 19.5 10 4 4 0 0 1 18 18z",
        "rain" to "M7 15a5 5 0 1 1 1-9.9A6 6 0 0 1 19.5 7 4 4 0 0 1 18 15zM8 18l-1 3M12 18l-1 3M16 18l-1 3",
        "fog" to "M3 9h18M5 13h14M3 17h18",
        "trend" to "M3 17l6-6 4 4 8-8M15 7h6v6",
        "game" to "M7 7h10a5 5 0 0 1 5 5v1a5 5 0 0 1-5 5H7a5 5 0 0 1-5-5v-1a5 5 0 0 1 5-5z|M7 11v3M5.5 12.5h3M16 12h.01M18 14h.01",
        "refresh" to "M20 11a8 8 0 1 0-2.3 5.7M20 4v7h-7",
        "moon" to "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z",
        "auto" to "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z|M12 3v18",
        "users" to "M9 4.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z|M2.5 20a6.5 6.5 0 0 1 13 0M16 4.5a3.5 3.5 0 0 1 0 7M18 14a6 6 0 0 1 3.5 6",
        "cal" to "M6 5h12a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z|M3 10h18M8 3v4M16 3v4",
        "mail" to "M6 5h12a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z|M3 7l9 6 9-6",
        "gear" to "M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z|M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
        "wind" to "M3 8h11a3 3 0 1 0-3-3M3 12h16a3 3 0 1 1-3 3M3 16h8"
    )
    private val cache = HashMap<String, ImageVector>()

    fun get(name: String): ImageVector = cache.getOrPut(name) {
        val b = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        (P[name] ?: P.getValue("cloud")).split("|").forEach { d ->
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        b.build()
    }
}
