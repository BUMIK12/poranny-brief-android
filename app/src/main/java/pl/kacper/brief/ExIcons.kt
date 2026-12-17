package pl.kacper.brief

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* Wygenerowane z icons.py — piktogramy ćwiczeń w układzie 100×100.
   H głowa · L kończyny · G/T szare elementy · R szary prostokąt · B sztanga · P talerz · D hantla · C linka · O bloczek · K uchwyt · S/Y złote elementy */
object ExIcons {
    val spec: Map<String, String> = mapOf(
        "bench" to "R14,66,60,6;G20,72,20,86;G68,72,68,86;B16,60,24;H20,57;L28,60,60,62,76,64,80,84;L34,60,36,42,38,27",
        "db_bench" to "R14,66,60,6;G20,72,20,86;G68,72,68,86;D37,24,0;H20,57;L28,60,60,62,76,64,80,84;L34,60,36,42,37,28",
        "incline_bench" to "T25,56,47,77;T47,77,62,77;G54,80,54,90;B16,64,20;H25,40;L50,70,30,50;L50,70,68,72,72,88;L32,52,36,36,40,24",
        "incline_db" to "T25,56,47,77;T47,77,62,77;G54,80,54,90;D40,22,0;H25,40;L50,70,30,50;L50,70,68,72,72,88;L32,52,36,36,40,26",
        "chest_press" to "T28,38,28,74;T28,78,52,78;G82,24,82,90;K72,38,6,14;H36,28;L36,38,36,72,56,72,58,90;L38,44,56,46,72,45",
        "fly_machine" to "G14,20,86,20;G14,20,14,90;G86,20,86,90;K10,28,7,16;K83,28,7,16;R34,62,32,6;H50,24;L50,32,50,60,38,64,38,88;L50,60,62,64,62,88;L44,38,26,40,14,36;L56,38,74,40,86,36",
        "cable_fly" to "O12,10,4;O88,10,4;C12,10,24,48;C88,10,76,48;H50,20;L50,30,50,58,42,86;L50,58,58,86;L46,36,32,42,24,48;L54,36,68,42,76,48",
        "pushup" to "G12,77,88,77;H20,47;L28,52,82,68;L32,54,32,74",
        "dips" to "G18,46,82,46;G24,46,24,90;G76,46,76,90;H48,18;L48,28,48,54,56,70,46,80;L53,30,57,46",
        "deadlift" to "G12,90,88,90;P40,75,12;H25,35;L34,40,58,48,52,66,56,86;L36,42,40,72",
        "row" to "G12,90,88,90;P42,66,11;H24,39;L34,44,62,47,60,66,64,86;L62,47,70,66,72,86;L36,46,42,62",
        "tbar_row" to "G12,90,88,90;Y44,66,84,88;P44,64,10;H24,39;L34,44,62,47,60,66,64,86;L62,47,70,66,72,86;L36,46,44,60",
        "lat_pulldown" to "O52,4,3;C52,4,52,14;Y28,14,76,14;T26,78,56,78;R52,60,14,6;H34,30;L36,40,36,74,56,72,58,90;L38,42,50,30,52,15",
        "db_row" to "R14,62,50,6;G20,68,20,88;G58,68,58,88;H22,36;L30,40,60,42,56,60;L60,42,70,64,74,88;L30,42,26,60;L34,44,46,34,44,52;D44,55,0",
        "seated_row" to "R16,76,32,5;G76,58,76,88;O88,54,4;C56,54,88,54;K52,49,5,10;H24,32;L30,74,26,42;L30,74,52,62,72,72;L28,48,42,58,52,54",
        "pullup" to "G14,14,86,14;H50,27;L36,16,40,30,46,36;L64,16,60,30,54,36;L50,37,50,62,44,84;L50,62,56,84",
        "chinup" to "G14,14,86,14;H50,25;L40,15,32,30,44,36;L60,15,68,30,56,36;L50,34,50,56,58,70,50,82",
        "muscle_up" to "G10,52,90,52;G20,52,20,90;G80,52,80,90;H50,16;L50,26,50,52,46,74,52,88;L44,30,36,42,40,52;L56,30,64,42,60,52",
        "shrug" to "B18,82,60;H50,20;L50,30,50,58,42,86;L50,58,58,86;L44,34,38,58;L56,34,62,58;G20,26,26,18,32,26;G26,18,26,34;G68,26,74,18,80,26;G74,18,74,34",
        "hyperext" to "T58,66,76,80;G66,76,62,90;G82,84,90,90;K80,78,8,8;H28,30;L36,38,62,58,84,82;L38,40,46,48",
        "squat" to "G18,88,82,88;P44,31,12;H48,20;L47,30,54,52,36,62,44,84;L54,52,42,64,50,84;L48,33,36,32",
        "front_squat" to "G18,88,82,88;P58,33,10;H46,20;L46,30,52,52,36,62,44,84;L52,52,42,64,50,84;L47,34,56,40,60,32",
        "goblet" to "G18,88,82,88;H46,20;L46,30,52,52,36,62,44,84;L52,52,42,64,50,84;L47,34,56,44,58,36;D60,36,1",
        "hack_squat" to "T24,26,50,78;G66,90,92,82;K32,22,12,6;H28,20;L34,30,52,66,72,58,76,84",
        "leg_press" to "T18,60,40,78;S74,32,82,60;G82,60,92,82;G30,80,30,90;H14,48;L20,56,40,72,54,50,74,46",
        "rdl" to "G12,90,88,90;P42,70,11;H26,40;L35,44,60,46,58,66,60,86;L60,46,64,66,66,86;L37,46,42,68",
        "hip_thrust" to "R6,54,22,6;G12,60,12,88;G24,60,24,88;G6,88,94,88;P56,39,10;H18,46;L28,52,56,48,72,50,72,86",
        "bulgarian" to "R66,62,26,6;G70,68,70,90;G88,68,88,90;G10,90,60,90;H36,18;L36,28,40,54,26,66,28,88;L40,54,56,72,72,62;L37,32,38,54;D38,58,1",
        "lunges" to "G12,90,88,90;H44,18;L44,28,46,54,30,64,30,88;L46,54,62,74,76,86;L45,32,46,54;D46,58,1",
        "leg_curl" to "R10,58,62,6;G16,64,16,88;G66,64,66,88;K62,28,9,9;H16,50;L24,53,56,55,72,53,66,34;L28,56,24,64",
        "leg_curl_seated" to "T24,28,24,62;T24,68,54,68;G40,72,40,90;K50,78,10,9;H30,22;L30,32,30,62,58,62,54,82",
        "leg_ext" to "T24,28,24,62;T24,68,54,68;G40,72,40,90;K78,48,9,9;H30,22;L30,32,30,62,58,62,80,52",
        "calf" to "R38,82,34,8;H50,18;L50,26,50,54,48,70,52,80;L49,30,44,52;D44,56,1;G78,44,78,24;G72,30,78,24,84,30",
        "calf_seated" to "R18,62,32,6;G24,68,24,90;K44,50,16,6;H28,22;L28,32,30,58,54,58,56,80;G78,56,78,36;G72,42,78,36,84,42",
        "pistol" to "G12,90,88,90;H56,32;L52,42,44,72,60,58,54,88;L44,72,88,70;L52,46,76,44",
        "nordic" to "G6,90,94,90;K6,78,8,8;H66,38;L30,84,12,84;L30,84,60,46;L58,50,74,60",
        "ohp" to "B16,84,12;H50,35;L44,46,38,30,34,16;L56,46,62,30,66,16;L50,44,50,66,42,88;L50,66,58,88",
        "db_ohp" to "R34,62,32,6;D30,12,0;D70,12,0;H50,24;L50,32,50,60,38,64,38,88;L50,60,62,64,62,88;L44,36,32,32,30,16;L56,36,68,32,70,16",
        "arnold" to "R34,62,32,6;D34,34,1;D66,34,1;H50,24;L50,32,50,60,38,64,38,88;L50,60,62,64,62,88;L44,36,32,50,34,38;L56,36,68,50,66,38",
        "lateral" to "H50,20;L50,30,50,58,42,86;L50,58,58,86;L44,36,22,38;L56,36,78,38;D18,38,1;D82,38,1",
        "cable_lateral" to "O18,88,4;C18,88,78,40;H50,20;L50,30,50,58,42,86;L50,58,58,86;L56,36,78,40;L44,36,38,48,44,56",
        "face_pull" to "O88,24,4;C54,24,88,24;Y52,20,52,30;H40,20;L40,28,40,58,32,86;L40,58,50,86;L41,33,54,30,52,24",
        "rear_delt" to "G12,90,88,90;H26,40;L35,44,60,46,58,66,60,86;L60,46,64,66,66,86;L38,46,40,26;D40,23,0",
        "hspu" to "G14,88,86,88;H50,74;L50,63,50,34,46,10;L50,34,54,10;L48,63,38,74,44,87;L52,63,62,74,56,87",
        "bb_curl" to "P64,40,10;H46,18;L46,28,46,58,40,86;L46,58,54,86;L46,32,48,54,62,40",
        "db_curl" to "H50,22;L50,30,50,58,42,86;L50,58,58,86;L44,34,38,58;D38,62,0;L56,34,60,52,66,38;D66,36,0",
        "hammer" to "H46,18;L46,28,46,58,40,86;L46,58,54,86;L46,32,48,54,60,40;D62,37,1",
        "preacher" to "T46,46,60,60;R24,62,22,6;G34,68,34,90;P70,32,9;H34,20;L34,28,36,60,52,62,54,86;L38,32,56,50,68,34",
        "cable_curl" to "O86,86,4;C62,42,86,86;K58,37,6,9;H46,18;L46,28,46,58,40,86;L46,58,54,86;L46,32,48,54,60,42",
        "pushdown" to "O72,8,4;C72,8,60,62;K56,62,8,6;H46,18;L46,28,46,58,40,86;L46,58,54,86;L46,32,48,52,58,62",
        "french_cable" to "O12,82,4;C12,82,62,10;H50,22;L50,30,50,58,42,86;L50,58,58,86;L48,30,44,12,62,8",
        "skull" to "R14,66,60,6;G20,72,20,86;G68,72,68,86;P24,40,9;H20,57;L28,60,60,62,76,64,80,84;L34,60,38,36,26,40",
        "close_bench" to "R14,66,60,6;G20,72,20,86;G68,72,68,86;B26,50,24;H20,57;L28,60,60,62,76,64,80,84;L34,60,36,42,38,27",
        "diamond" to "G12,77,88,77;G26,74,32,68,38,74,32,80,26,74;H20,47;L28,52,82,68;L32,54,32,72",
        "plank" to "G12,76,88,76;H20,50;L28,55,84,66;L30,58,30,71,44,71",
        "side_plank" to "G12,84,90,84;H26,48;L34,56,84,80;L34,58,34,82;L36,56,42,34",
        "hanging_leg" to "G14,14,86,14;H50,28;L38,16,46,38;L62,16,54,38;L50,38,50,62,78,62;L50,62,76,56",
        "crunch" to "G10,84,90,84;H26,58;L34,66,42,76,54,80,66,62,78,82;L36,62,30,54",
        "cable_crunch" to "O74,8,4;C74,8,66,58;G6,90,94,90;H70,66;L40,86,20,86;L40,86,40,60,62,60;L58,60,66,56",
        "ab_wheel" to "G6,90,94,90;P70,82,7;H74,56;L24,86,10,86;L24,86,64,62;L64,64,70,78",
        "lsit" to "G24,82,44,82;G28,82,28,90;G40,82,40,90;H42,38;L42,48,42,76,84,76;L38,50,34,80",
        "dragon_flag" to "R10,68,60,6;G16,74,16,90;G64,74,64,90;H16,60;L24,64,86,22;L24,62,12,56,8,66",
        "woodchop" to "O14,10,4;C14,10,72,58;Y68,54,76,62;H54,20;L54,28,52,56,40,86;L52,56,66,86;L53,32,72,56;L55,32,68,58",
        "bike" to "R34,46,14,4;G41,50,52,80;G52,80,68,80;G72,42,66,76;O66,78,10;H68,22;L40,46,60,30;L58,32,72,42;L40,46,52,66,46,80;L40,46,56,60,62,72",
        "treadmill" to "R8,88,74,5;G80,90,88,52;G70,52,90,52;H56,20;L55,28,48,52,62,64,58,84;L48,52,38,66,24,64;L55,32,64,42,72,34;L55,32,43,40,37,50",
        "rowing" to "G8,86,92,86;G86,64,86,86;O86,64,6;R34,78,14,4;C50,48,86,64;K46,44,6,8;H28,36;L40,76,34,46;L40,76,82,74;L35,50,50,56,48,48",
        "jump_rope" to "Y34,52,26,72,30,86,40,93,50,94,60,93,70,86,74,72,66,52;H50,22;L50,32,50,56,44,76;L50,56,56,76;L45,36,34,52;L55,36,66,52"
    )
    private val parsed = HashMap<String, List<Pair<Char, FloatArray>>>()
    fun get(id: String): List<Pair<Char, FloatArray>>? {
        parsed[id]?.let { return it }
        val s = spec[id] ?: spec[Catalog.get(id)?.id ?: return null] ?: return null
        return s.split(';').map { c -> c[0] to c.substring(1).split(',').map { it.toFloat() }.toFloatArray() }.also { parsed[id] = it }
    }
}

private val GOLD = Color(0xFFD9A441)
private val GREY = Color(0xFFC9A3AD)
private val CABLE = Color(0xFFA08890)

@Composable
fun ExIcon(id: String, size: Dp = 44.dp, elite: Boolean = false) {
    val pal = LocalPal.current
    val tile = when { elite -> Color(0xFFDCE8FF); pal.dark -> Color(0xFF3A2129); else -> Color(0xFFF6E7EA) }
    val body = when { elite -> Color(0xFF1D3F8F); pal.dark -> Color(0xFFF3C7D2); else -> Color(0xFF6E1830) }
    val cmds = remember(id) { ExIcons.get(id) }
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 100f
        drawRoundRect(tile, cornerRadius = CornerRadius(22f * k, 22f * k))
        cmds?.forEach { (t, v) -> drawCmd(t, v, k, body, tile) }
            ?: drawCircle(body, 10f * k, Offset(50f * k, 50f * k))
    }
}

private fun DrawScope.poly(v: FloatArray, k: Float, c: Color, w: Float) {
    if (v.size < 4) return
    val p = Path(); p.moveTo(v[0] * k, v[1] * k)
    var i = 2; while (i + 1 < v.size) { p.lineTo(v[i] * k, v[i + 1] * k); i += 2 }
    drawPath(p, c, style = Stroke(w * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.rr(x: Float, y: Float, w: Float, h: Float, k: Float, c: Color, r: Float = 2f) =
    drawRoundRect(c, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k, r * k))

private fun DrawScope.drawCmd(t: Char, v: FloatArray, k: Float, body: Color, tile: Color) {
    when (t) {
        'H' -> drawCircle(body, 7f * k, Offset(v[0] * k, v[1] * k))
        'L' -> poly(v, k, body, 7f)
        'G' -> poly(v, k, GREY, 4f)
        'T' -> poly(v, k, GREY, 7f)
        'C' -> poly(v, k, CABLE, 2f)
        'Y' -> poly(v, k, GOLD, 3f)
        'S' -> poly(v, k, GOLD, 7f)
        'R' -> rr(v[0], v[1], v[2], v[3], k, GREY, 3f)
        'K' -> rr(v[0], v[1], v[2], v[3], k, GOLD)
        'O' -> drawCircle(GREY, v[2] * k, Offset(v[0] * k, v[1] * k), style = Stroke(3f * k))
        'P' -> { drawCircle(GOLD, v[2] * k, Offset(v[0] * k, v[1] * k)); drawCircle(tile, 3f * k, Offset(v[0] * k, v[1] * k)) }
        'B' -> {
            val (x1, x2, y) = Triple(v[0], v[1], v[2])
            drawLine(GOLD, Offset(x1 * k, y * k), Offset(x2 * k, y * k), 4f * k, StrokeCap.Round)
            rr(x1 - 4f, y - 10f, 7f, 20f, k, GOLD); rr(x2 - 3f, y - 10f, 7f, 20f, k, GOLD)
        }
        'D' -> {
            val x = v[0]; val y = v[1]
            if (v[2] == 0f) { rr(x - 8f, y - 2.5f, 16f, 5f, k, GOLD); rr(x - 11f, y - 6.5f, 5f, 13f, k, GOLD); rr(x + 6f, y - 6.5f, 5f, 13f, k, GOLD) }
            else { rr(x - 2.5f, y - 8f, 5f, 16f, k, GOLD); rr(x - 6.5f, y - 11f, 13f, 5f, k, GOLD); rr(x - 6.5f, y + 6f, 13f, 5f, k, GOLD) }
        }
    }
}
