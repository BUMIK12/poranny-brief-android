package pl.kacper.brief

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PLE = Locale("pl", "PL")
fun zl(v: Double): String = String.format(PLE, "%,.2f zł", v)
fun zl0(v: Double): String = String.format(PLE, "%,.0f zł", v)
fun catColor(c: String) = Color(Cats.colors[c] ?: 0xFFB9A3A8L)

/* mała karta na Start */
@Composable
fun ExpensesMiniCard(open: () -> Unit) {
    val ctx = LocalContext.current
    val list = remember { Exp.all(ctx).filter { it.currency == "PLN" } }
    val today = LocalDate.now(); val ym = YearMonth.from(today)
    val todaySum = list.filter { it.date == today }.sumOf { it.amount }
    val month = list.filter { YearMonth.from(it.date) == ym }
    val monthSum = month.sumOf { it.amount }
    CardBox("Wydatki", "dodaj →") {
        Column(Modifier.clickable { open() }) {
            if (list.isEmpty()) { P("Dodawaj wydatki w Finanse → Wydatki albo widżetem „Szybki wydatek” na ekranie głównym.", size = 13); return@Column }
            Row {
                Column(Modifier.weight(1f)) { Text("Dziś", fontSize = 12.sp, color = Soft); Text(zl(todaySum), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink) }
                Column(Modifier.weight(1f)) { Text(ym.format(DateTimeFormatter.ofPattern("LLLL", PLE)).replaceFirstChar { it.uppercase() }, fontSize = 12.sp, color = Soft); Text(zl0(monthSum), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink) }
            }
            if (monthSum > 0) { Spacer(Modifier.height(10.dp)); CatBar(month) }
            list.firstOrNull()?.let { P("Ostatnio: " + it.merchant + " · " + zl(it.amount), Mute, 12) }
        }
    }
}

@Composable
fun CatBar(items: List<Expense>) {
    val by = items.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.toList().sortedByDescending { it.second }
    val total = by.sumOf { it.second }.coerceAtLeast(0.01)
    Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))) {
        by.forEach { (c, v) -> Box(Modifier.weight((v / total).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(catColor(c))) }
    }
}

/* pełna sekcja w Finanse → Wydatki */
fun LazyListScope.expensesSection(tick: Int, changed: () -> Unit) {
    item(key = "exp-month-$tick") { ExpMonthCard() }
    item(key = "exp-add-$tick") { ExpAddCard(changed) }
    item(key = "exp-list-$tick") { ExpListCard(changed) }
}

@Composable
fun ExpMonthCard() {
    val ctx = LocalContext.current
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val all = remember { Exp.all(ctx).filter { it.currency == "PLN" } }
    val month = all.filter { YearMonth.from(it.date) == ym }
    val prev = all.filter { YearMonth.from(it.date) == ym.minusMonths(1) }.sumOf { it.amount }
    val total = month.sumOf { it.amount }
    Glass {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹", fontSize = 24.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { ym = ym.minusMonths(1) }.padding(horizontal = 12.dp))
            Text(ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", PLE)).replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("›", fontSize = 24.sp, color = Wine, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { if (ym < YearMonth.now()) ym = ym.plusMonths(1) }.padding(horizontal = 12.dp))
        }
        Text(zl(total), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(top = 6.dp))
        if (prev > 0) { val d = total - prev; P((if (d >= 0) "+" else "−") + zl0(kotlin.math.abs(d)) + " względem poprzedniego miesiąca · " + month.size + " płatności", size = 12) }
        else P("${month.size} płatności", size = 12)
        if (month.isEmpty()) return@Glass
        Spacer(Modifier.height(10.dp))
        DailyBars(ym, month)
        Spacer(Modifier.height(12.dp))
        val by = month.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.toList().sortedByDescending { it.second }
        CatBar(month)
        by.forEach { (c, v) ->
            Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(catColor(c)))
                Text("  $c", fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f))
                Text(String.format(PLE, "%.0f%%  ", v / total * 100), fontSize = 12.sp, color = Soft)
                Text(zl0(v), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }
    }
}

@Composable
fun DailyBars(ym: YearMonth, month: List<Expense>) {
    val days = ym.lengthOfMonth()
    val per = DoubleArray(days); month.forEach { per[it.date.dayOfMonth - 1] += it.amount }
    val mx = (per.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val tm = rememberTextMeasurer(); val wine2 = Wine2; val soft = Soft; val today = LocalDate.now()
    Canvas(Modifier.fillMaxWidth().height(90.dp)) {
        val bottom = size.height - 14.dp.toPx(); val w = size.width / days
        for (i in 0 until days) {
            val h = (per[i] / mx * (bottom - 4.dp.toPx())).toFloat()
            val isToday = ym == YearMonth.from(today) && i + 1 == today.dayOfMonth
            if (h > 0) drawRoundRect(if (isToday) Color(0xFFC24A6A) else wine2.copy(alpha = .85f), Offset(i * w + w * .15f, bottom - h), Size(w * .7f, h), CornerRadius(3.dp.toPx()))
            else drawRoundRect(soft.copy(alpha = .15f), Offset(i * w + w * .15f, bottom - 2.dp.toPx()), Size(w * .7f, 2.dp.toPx()), CornerRadius(1f))
            if (i == 0 || (i + 1) % 5 == 0) { val t = tm.measure("${i + 1}", TextStyle(fontSize = 9.sp, color = soft)); drawText(t, topLeft = Offset(i * w + w / 2 - t.size.width / 2f, size.height - t.size.height)) }
        }
    }
}

@Composable
fun ExpAddCard(changed: () -> Unit) {
    val ctx = LocalContext.current
    var amt by remember { mutableStateOf("") }
    var what by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Inne") }
    var catTouched by remember { mutableStateOf(false) }
    CardBox("Dodaj wydatek ręcznie", "karta, internet, gotówka") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(amt, { v -> amt = v.filter { it.isDigit() || it == ',' || it == '.' }.take(9) }, singleLine = true, label = { Text("Kwota zł") },
                modifier = Modifier.width(120.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(what, { what = it.take(60); if (!catTouched) cat = Cats.guess(it) }, singleLine = true, label = { Text("Gdzie / na co") }, modifier = Modifier.weight(1f))
        }
        CatPicker(cat) { cat = it; catTouched = true }
        Button(onClick = {
            val v = amt.replace(',', '.').toDoubleOrNull()
            if (v != null && v > 0) {
                Exp.add(ctx, "m-" + System.currentTimeMillis().toString(36), System.currentTimeMillis(), v, "PLN", what.ifBlank { "Wydatek" }, cat, "manual")
                amt = ""; what = ""; cat = "Inne"; catTouched = false; changed()
            }
        }, modifier = Modifier.padding(top = 8.dp)) { Text("Zapisz wydatek") }
    }
}

@Composable
fun CatPicker(cur: String, pick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(top = 8.dp)) {
        Row(Modifier.clip(RoundedCornerShape(50)).background(catColor(cur).copy(alpha = .18f)).clickable { open = true }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(catColor(cur)))
            Text("  $cur ▾", fontSize = 12.sp, color = Ink, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Cats.list.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { open = false; pick(c) }, leadingIcon = { Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(catColor(c))) }) }
        }
    }
}

@Composable
fun ExpListCard(changed: () -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalPal.current
    var list by remember { mutableStateOf(Exp.all(ctx).take(60)) }
    var confirm by remember { mutableStateOf<String?>(null) }
    CardBox("Ostatnie wydatki", if (list.isEmpty()) null else "dotknij kategorii, żeby zmienić") {
        if (list.isEmpty()) { P("Na razie pusto. Zapłać telefonem albo dodaj wydatek ręcznie.", size = 13); return@CardBox }
        var lastDay: LocalDate? = null
        list.forEach { e ->
            if (e.date != lastDay) {
                lastDay = e.date
                Text(e.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PLE)).replaceFirstChar { it.uppercase() }, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Wine, modifier = Modifier.padding(top = 10.dp))
            }
            Row(Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (pal.dark) Color(0x12FFFFFF) else Color(0x8CFFFFFF)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.merchant, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    CatPicker(e.category) { c -> Exp.setCategory(ctx, e.id, c); list = Exp.all(ctx).take(60); changed() }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text((if (e.currency == "PLN") zl(e.amount) else String.format(PLE, "%.2f %s", e.amount, e.currency)), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Ink)
                    Text(java.time.Instant.ofEpochMilli(e.ts).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) + if (e.source == "manual") " · ręcznie" else " · telefon", fontSize = 11.sp, color = Mute)
                    Text(if (confirm == e.id) "Usunąć?" else "usuń", fontSize = 11.sp, color = Down, modifier = Modifier.clickable {
                        if (confirm == e.id) { Exp.delete(ctx, e.id); list = Exp.all(ctx).take(60); confirm = null; changed() } else confirm = e.id
                    }.padding(top = 2.dp))
                }
            }
        }
    }
}
