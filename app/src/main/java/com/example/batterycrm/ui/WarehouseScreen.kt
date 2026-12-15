package com.example.batterycrm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.batterycrm.data.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarehouseDialog(
    warehouseDao: WarehouseDao,
    onDismiss: () -> Unit
) {
    val categories by warehouseDao.getAllCategories().collectAsState(initial = emptyList())
    val subcategories by warehouseDao.getAllSubcategories().collectAsState(initial = emptyList())
    val parts by warehouseDao.getAllParts().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var expandedCategoryIds by remember { mutableStateOf(setOf<Long>()) }
    var expandedSubIds by remember { mutableStateOf(setOf<Long>()) }

    var showAddCategory by remember { mutableStateOf(false) }
    var addSubForCategory by remember { mutableStateOf<PartCategoryEntity?>(null) }
    var addPartForSub by remember { mutableStateOf<PartSubcategoryEntity?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Склад 39kWt", fontWeight = FontWeight.Bold)
                FilledTonalButton(
                    onClick = { showAddCategory = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Раздел", style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        text = {
            if (categories.isEmpty()) {
                Text("Склад пуст. Нажмите «+ Раздел», чтобы создать категорию (например, Аккумуляторы или Датчики Холла).")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories) { cat ->
                        val catExpanded = expandedCategoryIds.contains(cat.id)
                        val catSubs = subcategories.filter { it.categoryId == cat.id }

                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedCategoryIds = if (catExpanded) expandedCategoryIds - cat.id else expandedCategoryIds + cat.id
                                        },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            if (catExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = null
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(cat.name, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                    TextButton(onClick = { addSubForCategory = cat }) {
                                        Text("+ Подраздел", style = MaterialTheme.typography.labelSmall)
                                    }
                                }

                                if (catExpanded) {
                                    catSubs.forEach { sub ->
                                        val subExpanded = expandedSubIds.contains(sub.id)
                                        val subParts = parts.filter { it.subcategoryId == sub.id }

                                        Column(modifier = Modifier.padding(start = 14.dp, top = 6.dp)) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        expandedSubIds = if (subExpanded) expandedSubIds - sub.id else expandedSubIds + sub.id
                                                    },
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "${if (subExpanded) "▼" else "▶"} ${sub.name} (${subParts.size})",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(onClick = { addPartForSub = sub }) {
                                                    Text("+ Позиция", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }

                                            if (subExpanded) {
                                                subParts.forEach { part ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(part.name, style = MaterialTheme.typography.bodySmall)
                                                            Text(
                                                                "Остаток: ${part.quantity} шт. • ${part.price} ₽",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            IconButton(
                                                                onClick = {
                                                                    if (part.quantity > 0) {
                                                                        scope.launch { warehouseDao.updatePart(part.copy(quantity = part.quantity - 1)) }
                                                                    }
                                                                },
                                                                modifier = Modifier.size(28.dp)
                                                            ) { Text("-", fontWeight = FontWeight.Bold) }
                                                            IconButton(
                                                                onClick = {
                                                                    scope.launch { warehouseDao.updatePart(part.copy(quantity = part.quantity + 1)) }
                                                                },
                                                                modifier = Modifier.size(28.dp)
                                                            ) { Text("+", fontWeight = FontWeight.Bold) }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )

    if (showAddCategory) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCategory = false },
            title = { Text("Новый раздел склада") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Например: Датчики Холла / BMS / Ячейки") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            val newId = warehouseDao.insertCategory(PartCategoryEntity(name = name.trim()))
                            expandedCategoryIds = expandedCategoryIds + newId
                            showAddCategory = false
                        }
                    }
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { showAddCategory = false }) { Text("Отмена") } }
        )
    }

    addSubForCategory?.let { cat ->
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addSubForCategory = null },
            title = { Text("Подраздел в «${cat.name}»") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Например: 18650 / 21700 / 49E") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            val newId = warehouseDao.insertSubcategory(PartSubcategoryEntity(categoryId = cat.id, name = name.trim()))
                            expandedCategoryIds = expandedCategoryIds + cat.id
                            expandedSubIds = expandedSubIds + newId
                            addSubForCategory = null
                        }
                    }
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { addSubForCategory = null }) { Text("Отмена") } }
        )
    }

    addPartForSub?.let { sub ->
        var name by remember { mutableStateOf("") }
        var qty by remember { mutableStateOf("10") }
        var price by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addPartForSub = null },
            title = { Text("Добавить в «${sub.name}»") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название (напр. DMEGC 26E / 49E)") })
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it.filter { c -> c.isDigit() } },
                        label = { Text("Количество (шт.)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it.filter { c -> c.isDigit() } },
                        label = { Text("Цена за 1 шт. (₽)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            warehouseDao.insertPart(
                                SparePartEntity(
                                    subcategoryId = sub.id,
                                    name = name.trim(),
                                    quantity = qty.toIntOrNull() ?: 0,
                                    price = price.toIntOrNull() ?: 0
                                )
                            )
                            expandedSubIds = expandedSubIds + sub.id
                            addPartForSub = null
                        }
                    }
                }) { Text("Добавить") }
            },
            dismissButton = { TextButton(onClick = { addPartForSub = null }) { Text("Отмена") } }
        )
    }
}
