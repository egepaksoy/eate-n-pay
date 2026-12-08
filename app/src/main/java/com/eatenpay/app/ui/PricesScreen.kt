package com.eatenpay.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.eatenpay.app.data.ApiSettings
import com.eatenpay.app.domain.CatalogItem
import com.eatenpay.app.domain.Offer
import com.eatenpay.app.domain.Physical
import com.eatenpay.app.domain.PriceAggregator
import com.eatenpay.app.domain.PriceBasis
import com.eatenpay.app.domain.PriceStrategy
import com.eatenpay.app.domain.formatQty
import com.eatenpay.app.domain.formatTl
import com.eatenpay.app.domain.trNorm
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun PricesScreen(state: UiState, vm: AppViewModel, modifier: Modifier) {
    var editing by remember { mutableStateOf<CatalogItem?>(null) }
    var creating by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fiyatlar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                IconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "Malzeme ekle") }
                IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Ayarlar") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PriceStrategy.entries.forEach { s ->
                    FilterChip(state.strategy == s, { vm.setStrategy(s) }, label = { Text(s.label) })
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { vm.refreshPrices(state.catalog.map { it.id }) },
                enabled = !state.refreshing, modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.refreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, null)
                Spacer(Modifier.width(6.dp)); Text("Tüm katalog fiyatlarını güncelle")
            }
        }
        item {
            OutlinedTextField(filter, { filter = it }, label = { Text("Ara") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
        }
        val f = filter.trNorm()
        items(state.catalog.filter { f.isEmpty() || it.name.trNorm().contains(f) }, key = { it.id }) { item ->
            val p = state.priceOf(item)
            Card(Modifier.fillMaxWidth().clickable { editing = item }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            p.source.label + (if (p.detail.isNotBlank()) " · ${p.detail}" else "") +
                                (if (p.updatedAt > 0) " · " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(p.updatedAt)) else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                        )
                    }
                    Text("${formatTl(p.price)}/${item.basis.label}", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    editing?.let { item -> ItemDialog(item, state, vm, onDismiss = { editing = null }) }
    if (creating) {
        val blank = remember { CatalogItem("custom_" + System.nanoTime(), "", "", PriceBasis.KG, Physical(1.0), 0.0, custom = true) }
        ItemDialog(blank, state, vm, isNew = true, onDismiss = { creating = false })
    }
    if (settings) SettingsDialog(state.apiSettings, onDismiss = { settings = false }) { vm.setApiSettings(it); settings = false }
}

@Composable
private fun ItemDialog(item: CatalogItem, state: UiState, vm: AppViewModel, isNew: Boolean = false, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(item.name) }
    var keyword by remember { mutableStateOf(item.keyword) }
    var basis by remember { mutableStateOf(item.basis) }
    var density by remember { mutableStateOf(formatQty(item.physical.densityGPerMl)) }
    var gpp by remember { mutableStateOf(item.physical.gramsPerPiece?.let { formatQty(it) } ?: "") }
    var priceText by remember { mutableStateOf(formatQty(Math.round(state.priceOf(item).price * 100) / 100.0)) }
    var offers by remember { mutableStateOf<List<Offer>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun current() = item.copy(
        name = name.trim(), keyword = keyword.trim().ifBlank { name.trim().lowercase() }, basis = basis,
        physical = Physical(parseAmount(density) ?: 1.0, parseAmount(gpp)),
        aliases = if (item.custom) (item.aliases + name.trNorm()).distinct() else item.aliases,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Yeni malzeme" else item.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Ad") }, singleLine = true)
                OutlinedTextField(keyword, { keyword = it }, label = { Text("Markette aranacak kelime") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PriceBasis.entries.forEach { b ->
                        FilterChip(basis == b, { basis = b }, label = { Text("₺/${b.label}") })
                    }
                }
                OutlinedTextField(
                    priceText, { priceText = it }, label = { Text("Fiyat (₺/${basis.label})") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        density, { density = it }, label = { Text("Yoğunluk g/ml") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        gpp, { gpp = it }, label = { Text("1 adet (g)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                }
                val d = parseAmount(density) ?: 1.0
                Text("1 su bardağı ≈ ${formatQty(Math.round(200 * d).toDouble())} g · 1 yemek kaşığı ≈ ${formatQty(Math.round(15 * d).toDouble())} g",
                    style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                OutlinedButton(
                    enabled = !loading && keyword.isNotBlank(),
                    onClick = {
                        loading = true; error = null
                        scope.launch {
                            vm.searchOffers(current())
                                .onSuccess { offers = it; if (it.isEmpty()) error = "Ürün bulunamadı" }
                                .onFailure { error = it.message ?: "Bağlantı hatası" }
                            loading = false
                        }
                    },
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Refresh, null)
                    Spacer(Modifier.width(6.dp)); Text("Marketlerde ara")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                offers?.let { list ->
                    val cur = current()
                    val agg = PriceAggregator.aggregate(list, cur, state.strategy)
                    agg?.let { (v, used) ->
                        TextButton(onClick = { priceText = formatQty(Math.round(v * 100) / 100.0) }) {
                            Text("${state.strategy.label}: ${formatTl(v)}/${cur.basis.label} (${used.size} ürün) — kullan")
                        }
                    }
                    Text("veya bir ürün seç:", style = MaterialTheme.typography.bodySmall)
                    Column(Modifier.heightIn(max = 280.dp)) {
                        list.sortedBy { PriceAggregator.unitPrice(it, cur) ?: Double.MAX_VALUE }.take(15).forEach { o ->
                            val up = PriceAggregator.unitPrice(o, cur)
                            Column(
                                Modifier.fillMaxWidth().clickable {
                                    up?.let { priceText = formatQty(Math.round(it * 100) / 100.0) }
                                }.padding(vertical = 6.dp),
                            ) {
                                Text(o.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                Text(
                                    "${o.market} · ${formatTl(o.price)} / ${formatQty(o.packAmount)} ${o.packUnit.label}" +
                                        (up?.let { " → ${formatTl(it)}/${cur.basis.label}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val updated = current()
                vm.upsertItem(updated)
                val newPrice = parseAmount(priceText)
                if (newPrice != null && newPrice != Math.round(state.priceOf(item).price * 100) / 100.0) {
                    vm.setManualPrice(updated.id, newPrice)
                }
                onDismiss()
            }) { Text("Kaydet") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = { vm.resetPrice(item.id); onDismiss() }) { Text("Fiyatı sıfırla") }
                TextButton(onClick = onDismiss) { Text("Vazgeç") }
            }
        },
    )
}

@Composable
private fun SettingsDialog(s: ApiSettings, onDismiss: () -> Unit, onSave: (ApiSettings) -> Unit) {
    var endpoint by remember { mutableStateOf(s.endpoint) }
    var lat by remember { mutableStateOf(s.latitude.toString()) }
    var lon by remember { mutableStateOf(s.longitude.toString()) }
    var dist by remember { mutableStateOf(s.distanceKm.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Market fiyat servisi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Fiyatlar konumuna yakın marketlerden (BİM, A101, ŞOK, Migros, CarrefourSA…) çekilir.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(lat, { lat = it }, label = { Text("Enlem") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(lon, { lon = it }, label = { Text("Boylam") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(dist, { dist = it }, label = { Text("Arama yarıçapı (km)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(endpoint, { endpoint = it }, label = { Text("API adresi") })
                TextButton(onClick = { endpoint = ApiSettings.DEFAULT_ENDPOINT }) { Text("Varsayılan adres") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    ApiSettings(
                        endpoint.trim().ifBlank { ApiSettings.DEFAULT_ENDPOINT },
                        parseAmount(lat) ?: s.latitude,
                        parseAmount(lon) ?: s.longitude,
                        dist.trim().toIntOrNull()?.coerceIn(1, 100) ?: s.distanceKm,
                    )
                )
            }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
