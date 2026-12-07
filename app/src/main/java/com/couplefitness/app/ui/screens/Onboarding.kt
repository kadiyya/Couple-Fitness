package com.couplefitness.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.couplefitness.app.data.*
import com.couplefitness.app.domain.calcTargets
import com.couplefitness.app.ui.MascotBox
import com.couplefitness.app.ui.pixel.MascotPalette
import com.couplefitness.app.ui.theme.PixelPanel
import com.couplefitness.app.ui.theme.Retro

@Composable
fun OnboardingScreen(onDone: (Profile) -> Unit) {
    var name by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(Gender.FEMALE) }
    var age by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var activity by remember { mutableStateOf(ActivityLevel.MODERATE) }
    var goal by remember { mutableStateOf(Goal.MAINTAIN) }
    var look by remember { mutableStateOf(MascotLook(hairStyle = 1)) }

    val a = age.toIntOrNull(); val h = height.toIntOrNull(); val w = weight.replace(',', '.').toDoubleOrNull()
    val valid = name.isNotBlank() && a in 10..100 && h in 120..230 && w != null && w in 30.0..300.0
    val targets = if (valid) calcTargets(gender, a!!, h!!, w!!, activity, goal) else null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("FIT PALS", style = MaterialTheme.typography.headlineSmall, color = Retro.gold)
        Text("Önce seni tanıyalım. Bu bilgilerle günlük kalori hedefini hesaplayacağız.", color = Retro.dim)

        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(16) }, label = { Text("Adın") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Cinsiyet")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(gender == Gender.FEMALE, { gender = Gender.FEMALE; look = look.copy(hairStyle = 1) }, { Text("Kadın") })
                    FilterChip(gender == Gender.MALE, { gender = Gender.MALE; look = look.copy(hairStyle = 0) }, { Text("Erkek") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Yaş", age, Modifier.weight(1f)) { age = it }
                    NumField("Boy (cm)", height, Modifier.weight(1f)) { height = it }
                    NumField("Kilo (kg)", weight, Modifier.weight(1f), decimal = true) { weight = it }
                }
                Text("Hareket seviyesi")
                ChipRow(ActivityLevel.entries, activity, { it.label }) { activity = it }
                Text("Hedef")
                ChipRow(Goal.entries, goal, { it.label }) { goal = it }
            }
        }

        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Maskotunu tasarla", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MascotBox(look, null, 2, name.ifBlank { "Sen" }, 110.dp)
                    Spacer(Modifier.width(12.dp))
                    LookEditor(look, Modifier.weight(1f)) { look = it }
                }
            }
        }

        if (targets != null) {
            PixelPanel(Modifier.fillMaxWidth(), color = Retro.panel2) {
                Column {
                    Text("Günlük hedefin: ${targets.kcal} kcal", color = Retro.gold, style = MaterialTheme.typography.titleMedium)
                    Text("Protein ${targets.protein}g · Karbonhidrat ${targets.carbs}g · Yağ ${targets.fat}g", color = Retro.dim)
                    Text("Profil sayfasından istediğin zaman değiştirebilirsin.", color = Retro.dim, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Button(
            onClick = {
                val t = targets ?: return@Button
                onDone(Profile(name.trim(), gender, a!!, h!!, w!!, activity, goal, t.kcal, t.protein, t.carbs, t.fat, look))
            },
            enabled = valid,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("BAŞLA!") }
    }
}

@Composable
fun NumField(label: String, value: String, modifier: Modifier = Modifier, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { v -> onChange(v.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.take(5)) },
        label = { Text(label) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
    )
}

@Composable
fun <T> ChipRow(items: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) }
    }
}

@Composable
fun LookEditor(
    look: MascotLook,
    modifier: Modifier = Modifier,
    /** Owned hat / glasses indexes (0 = none); the rows only show once something is owned. */
    hats: List<Int> = listOf(0),
    glasses: List<Int> = listOf(0),
    onChange: (MascotLook) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Cycler("Ten", look.skin, MascotPalette.skins.size) { onChange(look.copy(skin = it)) }
        Cycler("Saç rengi", look.hair, MascotPalette.hairs.size) { onChange(look.copy(hair = it)) }
        Cycler("Saç: ${MascotPalette.hairStyles[look.hairStyle]}", look.hairStyle, MascotPalette.hairStyles.size) { onChange(look.copy(hairStyle = it)) }
        Cycler("Tişört", look.shirt, MascotPalette.shirts.size) { onChange(look.copy(shirt = it)) }
        if (hats.size > 1) OptionCycler("Şapka", look.hat, hats) { onChange(look.copy(hat = it)) }
        if (glasses.size > 1) OptionCycler("Gözlük", look.glasses, glasses) { onChange(look.copy(glasses = it)) }
    }
}

@Composable
private fun OptionCycler(label: String, value: Int, options: List<Int>, onChange: (Int) -> Unit) {
    val i = options.indexOf(value).coerceAtLeast(0)
    Cycler(if (value == 0) "$label: yok" else label, i, options.size) { onChange(options[it]) }
}

@Composable
private fun Cycler(label: String, value: Int, count: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton({ onChange((value - 1).mod(count)) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(32.dp)) { Text("◀") }
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        TextButton({ onChange((value + 1).mod(count)) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(32.dp)) { Text("▶") }
    }
}
