package com.eatenpay.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eatenpay.app.domain.formatTl

@Composable
fun SavedScreen(state: UiState, vm: AppViewModel, modifier: Modifier, onOpen: () -> Unit) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("Kayıtlı menüler", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        if (state.menus.isEmpty()) {
            item {
                Text("Henüz kayıtlı menü yok. Menü sekmesinde \"Menüyü kaydet\"e bas.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(state.menus.sortedByDescending { it.id }, key = { it.id }) { menu ->
            val c = vm.costOf(menu)
            Card(Modifier.fillMaxWidth().clickable { vm.openMenu(menu); onOpen() }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(menu.name, fontWeight = FontWeight.SemiBold)
                        Text("${menu.lines.size} malzeme · ${menu.servings} porsiyon",
                            style = MaterialTheme.typography.bodySmall)
                        Text(menu.lines.joinToString(", ") { it.displayName },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(formatTl(c.total), fontWeight = FontWeight.Bold)
                        if (menu.servings > 1) Text("${formatTl(c.perServing)}/porsiyon", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { vm.duplicateMenu(menu); onOpen() }) { Icon(Icons.Default.Add, "Kopyala") }
                    IconButton(onClick = { vm.deleteMenu(menu) }) { Icon(Icons.Default.Delete, "Sil") }
                }
            }
        }
        item {
            Text("Tutarlar, Fiyatlar sekmesindeki güncel fiyatlarla yeniden hesaplanır.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
