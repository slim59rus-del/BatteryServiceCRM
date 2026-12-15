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
    var editPart by remember { mutableStateOf<SparePartEntity?>(null) }

    var deleteCategoryConfirm by remember { mutableStateOf<PartCategoryEntity?>(null) }
    var deleteSubConfirm by remember { mutableStateOf<PartSubcategoryEntity?>(null) }
    var deletePartConfirm by remember { mutableStateOf<SparePartEntity?>(null) }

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
                Text("Склад пуст. Нажмите «+ Раздел», чтобы создать категорию.")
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
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = { addSubForCategory = cat },
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) {
                                            Text("+ Подраздел", style = MaterialTheme.typography.labelSmall)
                                        }
                                        IconButton(
                                            onClick = { deleteCategoryConfirm = cat },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Удалить раздел", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                if (catExpanded) {
                                    catSubs.forEach { sub ->
                                        val subExpanded = expandedSubIds.contains(sub.id)
                                        val subParts = parts.filter { it.subcategoryId == sub.id }

                                        Column(modifier = Modifier.padding(start = 12.dp, top = 6.dp)) {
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
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    TextButton(
                                                        onClick = { addPartForSub = sub },
                                                        contentPadding = PaddingValues(horizontal = 6.dp)
                                                    ) {
                                                        Text("+ Позиция", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                    IconButton(
                                                        onClick = { deleteSubConfirm = sub },
                                                        modifier = Modifier.size(24.dp)
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = "Удалить подраздел", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                                                    }
                                                }
                                            }

                                            if (subExpanded) {
                                                subParts.forEach { part ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 10.dp, top = 4.dp, bottom = 4.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(part.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                                            Text(
                                                                "Ост: ${part.quantity} шт. • ${part.price} ₽",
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
                                                                modifier = Modifier.size(26.dp)
                                                            ) { Text("-", fontWeight = FontWeight.Bold) }
                                                            IconButton(
                                                                onClick = {
                                                                    scope.launch { warehouseDao.updatePart(part.copy(quantity = part.quantity + 1)) }
                                                                },
                                                                modifier = Modifier.size(26.dp)
                                                            ) { Text("+", fontWeight = FontWeight.Bold) }
                                                            IconButton(
                                                                onClick = { editPart = part },
                                                                modifier = Modifier.size(26.dp)
                                                            ) {
                                                                Icon(Icons.Default.Edit, contentDescription = "Редактировать", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                                                            }
                                                            IconButton(
                                                                onClick = { deletePartConfirm = part },
                                                                modifier = Modifier.size(26.dp)
                                                            ) {
                                                                Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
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
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название раздела") }) },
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
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название подраздела") }) },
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
            title = { Text("Новая позиция в «${sub.name}»") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Наименование") })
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

    editPart?.let { target ->
        var name by remember { mutableStateOf(target.name) }
        var qty by remember { mutableStateOf(target.quantity.toString()) }
        var price by remember { mutableStateOf(target.price.toString()) }
        AlertDialog(
            onDismissRequest = { editPart = null },
            title = { Text("Редактировать позицию") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Наименование") })
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it.filter { c -> c.isDigit() } },
                        label = { Text("Остаток (шт.)") },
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
                            warehouseDao.updatePart(
                                target.copy(
                                    name = name.trim(),
                                    quantity = qty.toIntOrNull() ?: target.quantity,
                                    price = price.toIntOrNull() ?: target.price
                                )
                            )
                            editPart = null
                        }
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editPart = null }) { Text("Отмена") } }
        )
    }

    deletePartConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { deletePartConfirm = null },
            title = { Text("Удалить позицию?") },
            text = { Text("Удалить «${target.name}» со склада?") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch { warehouseDao.deletePart(target) }
                        deletePartConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deletePartConfirm = null }) { Text("Отмена") } }
        )
    }

    deleteSubConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteSubConfirm = null },
            title = { Text("Удалить подраздел?") },
            text = { Text("Подраздел «${target.name}» и все позиции внутри него будут удалены.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            warehouseDao.deletePartsBySubcategory(target.id)
                            warehouseDao.deleteSubcategory(target)
                        }
                        deleteSubConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteSubConfirm = null }) { Text("Отмена") } }
        )
    }

    deleteCategoryConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCategoryConfirm = null },
            title = { Text("Удалить раздел?") },
            text = { Text("Раздел «${target.name}» со всеми подразделами и запчастями будет удалён.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            subcategories.filter { it.categoryId == target.id }.forEach { sub ->
                                warehouseDao.deletePartsBySubcategory(sub.id)
                            }
                            warehouseDao.deleteSubcategoriesByCategory(target.id)
                            warehouseDao.deleteCategory(target)
                        }
                        deleteCategoryConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteCategoryConfirm = null }) { Text("Отмена") } }
        )
    }
}
