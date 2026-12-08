package com.eatenpay.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eatenpay.app.domain.CatalogItem
import com.eatenpay.app.domain.Converter
import com.eatenpay.app.domain.LineCost
import com.eatenpay.app.domain.MeasureUnit
import com.eatenpay.app.domain.MenuLine
import com.eatenpay.app.domain.PriceSource
import com.eatenpay.app.domain.formatQty
import com.eatenpay.app.domain.formatTl
import com.eatenpay.app.domain.trNorm

@Composable
fun MenuScreen(state: UiState, vm: AppViewModel, modifier: Modifier) {
    val cost = state.cost
    var editing by remember { mutableStateOf<MenuLine?>(null) }
    var adding by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Yemek Maliyeti", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    state.draft.name, vm::setMenuName, Modifier.weight(1f),
                    label = { Text("Menü adı") }, singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                ServingsStepper(state.draft.servings, vm::setServings)
            }
        }
        item { SummaryCard(cost.total, cost.perServing, state.draft.servings, cost.missing) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.refreshPrices() },
                    enabled = !state.refreshing && state.draft.lines.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    if (state.refreshing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp)); Text("Çekiliyor…")
                    } else {
                        Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Market fiyatlarını çek")
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { adding = true }, Modifier.weight(1f)) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Malzeme")
                }
                FilledTonalButton(onClick = { quick = true }, Modifier.weight(1f)) { Text("Hızlı yaz") }
            }
        }
        if (state.draft.lines.isEmpty()) {
            item {
                Text(
                    "Henüz malzeme yok. \"Hızlı yaz\" ile örneğin\n250 gr pirinç, 200 gr tavuk, 2 yemek kaşığı yağ\nyazabilirsin.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
        items(cost.lines, key = { it.line.id }) { lc ->
            LineRow(lc, state.catalogById[lc.line.catalogId], state, onClick = { editing = lc.line }, onDelete = { vm.removeLine(lc.line.id) })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = vm::saveDraftAsMenu, Modifier.weight(1f)) { Text("Menüyü kaydet") }
                OutlinedButton(onClick = vm::newDraft, Modifier.weight(1f)) { Text("Yeni menü") }
            }
        }
    }

    if (adding) {
        LineDialog(null, state, onDismiss = { adding = false }) { name, amount, unit, itemId ->
            vm.addLine(name, amount, unit, itemId); adding = false
        }
    }
    editing?.let { line ->
        LineDialog(line, state, onDismiss = { editing = null }) { name, amount, unit, itemId ->
            vm.editLine(line.id, name, amount, unit, itemId)
            editing = null
        }
    }
    if (quick) {
        QuickAddDialog(onDismiss = { quick = false }) { text ->
            val n = vm.quickAdd(text)
            quick = false
            if (n > 0) vm.refreshPrices()
        }
    }
}

@Composable
private fun ServingsStepper(value: Int, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Porsiyon", style = MaterialTheme.typography.labelSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onChange(value - 1) }, Modifier.width(40.dp)) { Text("−") }
            Text("$value", fontWeight = FontWeight.Bold)
            TextButton(onClick = { onChange(value + 1) }, Modifier.width(40.dp)) { Text("+") }
        }
    }
}

@Composable
private fun SummaryCard(total: Double, perServing: Double, servings: Int, missing: Int) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Toplam maliyet", style = MaterialTheme.typography.labelLarge)
            Text(formatTl(total), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            if (servings > 1) Text("Porsiyon başı: ${formatTl(perServing)}  ($servings porsiyon)", style = MaterialTheme.typography.titleMedium)
            if (missing > 0) Text(
                "$missing malzemenin fiyatı/ölçüsü eksik — satıra dokunup düzelt.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun LineRow(lc: LineCost, item: CatalogItem?, state: UiState, onClick: () -> Unit, onDelete: () -> Unit) {
    val line = lc.line
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(line.displayName, fontWeight = FontWeight.SemiBold)
                val grams = item?.let { Converter.toGrams(line.amount, line.unit, it.physical) }
                val qty = "${formatQty(line.amount)} ${line.unit.label}" +
                    if (grams != null && line.unit != MeasureUnit.GRAM) " ≈ ${formatQty(Math.round(grams).toDouble())} g" else ""
                Text(qty, style = MaterialTheme.typography.bodyMedium)
                if (item != null) {
                    val p = state.priceOf(item)
                    val src = when (p.source) {
                        PriceSource.MARKET -> "market"
                        PriceSource.MANUAL -> "elle"
                        PriceSource.DEFAULT -> "tahmini"
                    }
                    Text(
                        "${item.name} · ${formatTl(p.price)}/${item.basis.label} ($src)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                lc.cost?.let { formatTl(it) } ?: "—",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            )
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Sil") }
        }
    }
}

@Composable
fun UnitPicker(unit: MeasureUnit, onPick: (MeasureUnit) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(unit.label) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            MeasureUnit.entries.forEach { u ->
                val hint = if (u.dimension == com.eatenpay.app.domain.Dimension.VOLUME && u.factor > 1.0 && u != MeasureUnit.LITER)
                    " (${formatQty(u.factor)} ml)" else ""
                DropdownMenuItem(text = { Text(u.label + hint) }, onClick = { onPick(u); open = false })
            }
        }
    }
}

fun parseAmount(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

@Composable
private fun LineDialog(
    initial: MenuLine?,
    state: UiState,
    onDismiss: () -> Unit,
    onConfirm: (name: String, amount: Double, unit: MeasureUnit, catalogId: String?) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.displayName ?: "") }
    var amountText by remember { mutableStateOf(initial?.amount?.let { formatQty(it) } ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: MeasureUnit.GRAM) }
    var pickedId by remember { mutableStateOf(initial?.catalogId) }

    val matched: CatalogItem? = pickedId?.let { state.catalogById[it] }
        ?: com.eatenpay.app.domain.IngredientMatcher.match(name, state.catalog)
    val suggestions = remember(name) {
        val n = name.trNorm()
        if (n.length < 2) emptyList()
        else state.catalog.filter { c -> c.name.trNorm().contains(n) || c.aliases.any { it.trNorm().startsWith(n) } }.take(5)
    }
    val amount = parseAmount(amountText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Malzeme ekle" else "Malzemeyi düzenle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it; pickedId = null }, label = { Text("Malzeme (ör. pirinç)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (suggestions.isNotEmpty() && suggestions.none { it.id == pickedId }) {
                    Column {
                        suggestions.forEach { s ->
                            Text(
                                "→ ${s.name}",
                                Modifier.fillMaxWidth().clickable { name = s.name; pickedId = s.id }.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        amountText, { amountText = it }, label = { Text("Miktar") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    UnitPicker(unit, { unit = it }, Modifier.weight(1f))
                }
                HorizontalDivider()
                if (matched != null && amount != null) {
                    val grams = Converter.toGrams(amount, unit, matched.physical)
                    val qty = Converter.toBasis(amount, unit, matched.basis, matched.physical)
                    val price = state.priceOf(matched).price
                    Text("Eşleşen: ${matched.name}", style = MaterialTheme.typography.bodyMedium)
                    grams?.let { Text("≈ ${formatQty(Math.round(it).toDouble())} gram", style = MaterialTheme.typography.bodySmall) }
                    if (qty != null) Text("Tahmini tutar: ${formatTl(qty * price)}", fontWeight = FontWeight.Bold)
                    else Text("Bu malzeme için \"adet\" ağırlığı tanımlı değil; Fiyatlar sekmesinden ekleyebilirsin.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                } else if (name.isNotBlank()) {
                    Text("Katalogda yok: yeni malzeme olarak eklenecek, fiyatı marketten çekilecek.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && amount != null && amount > 0,
                onClick = { onConfirm(name.trim(), amount!!, unit, pickedId ?: matched?.id) },
            ) { Text("Tamam") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun QuickAddDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val preview = remember(text) { com.eatenpay.app.domain.QuickParser.parse(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hızlı yaz") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Her satıra veya virgülle ayırarak yaz:", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    text, { text = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    placeholder = { Text("250 gr pirinç\n200 gr tavuk göğüs\n2 yemek kaşığı sıvı yağ\n1 su bardağı süt") },
                )
                preview.forEach {
                    Text("• ${formatQty(it.amount)} ${it.unit.label} — ${it.name}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = preview.isNotEmpty(), onClick = { onConfirm(text) }) { Text("Ekle ve fiyatla") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
