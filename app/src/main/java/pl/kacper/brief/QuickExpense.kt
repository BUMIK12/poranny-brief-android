package pl.kacper.brief

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Okienko „Szybki wydatek” otwierane z widżetu: kwota, gdzie, kategoria, zapisz. */
class QuickExpenseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        val preset = intent?.getStringExtra("cat")?.takeIf { it in Cats.list }
        val store = Store(this)
        val sysDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = when (store.theme) { "dark" -> true; "light" -> false; else -> sysDark }
        val pal = if (dark) DarkPal else LightPal
        val scheme = if (dark) darkColorScheme(primary = Color(0xFFC2486C), onPrimary = Color.White, surface = pal.field, onSurface = pal.ink, onSurfaceVariant = pal.soft)
        else lightColorScheme(primary = Color(0xFF7A1D36), onPrimary = Color.White, surface = Color.White, onSurface = pal.ink)
        setContent {
            CompositionLocalProvider(LocalPal provides pal) {
                MaterialTheme(colorScheme = scheme) {
                    Box(
                        Modifier.fillMaxSize().background(Color(0x99000000))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() },
                        contentAlignment = Alignment.BottomCenter
                    ) { Sheet(preset, dark) }
                }
            }
        }
    }

    @Composable
    private fun Sheet(preset: String?, dark: Boolean) {
        val pal = LocalPal.current
        var amt by remember { mutableStateOf("") }
        var what by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf(preset ?: "Inne") }
        var touched by remember { mutableStateOf(preset != null) }
        var err by remember { mutableStateOf<String?>(null) }
        val fr = remember { FocusRequester() }
        LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
        fun save() {
            val v = amt.replace(',', '.').toDoubleOrNull()
            if (v == null || v <= 0) { err = "Wpisz kwotę"; return }
            Exp.add(this, "m-" + System.currentTimeMillis().toString(36), System.currentTimeMillis(), v, "PLN", what.trim().ifBlank { cat }, cat, "manual")
            RefreshWorker.now(this)
            lifecycleScope.launch { Widgets.updateAll(this@QuickExpenseActivity); finish() }
        }
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(if (dark) Color(0xFF241619) else Color(0xFFFFFAF8))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp)
        ) {
            Text("Szybki wydatek", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = pal.ink)
            Text("zapisze się w aplikacji i na komputerze", fontSize = 12.sp, color = pal.soft)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                amt, { v -> amt = v.filter { it.isDigit() || it == ',' || it == '.' }.take(9); err = null },
                singleLine = true, label = { Text("Kwota") }, suffix = { Text("zł") }, isError = err != null,
                supportingText = if (err != null) { { Text(err ?: "") } } else null,
                textStyle = LocalTextStyle.current.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().focusRequester(fr)
            )
            OutlinedTextField(
                what, { what = it.take(60); if (!touched) cat = Cats.guess(it) }, singleLine = true, label = { Text("Gdzie / na co (opcjonalnie)") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Cats.list.forEach { c ->
                    val on = c == cat
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(if (on) catColor(c) else catColor(c).copy(alpha = .16f))
                            .clickable { cat = c; touched = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { Text(Cats.emoji(c) + " " + c, fontSize = 13.sp, color = if (on) Color.White else pal.ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
                }
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { finish() }, modifier = Modifier.weight(1f)) { Text("Anuluj") }
                Button(onClick = { save() }, modifier = Modifier.weight(2f)) { Text("Zapisz wydatek", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
