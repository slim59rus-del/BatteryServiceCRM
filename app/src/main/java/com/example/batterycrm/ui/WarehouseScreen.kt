package com.example.batterycrm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
    val nodes by warehouseDao.getAllNodes().collectAsState(initial = emptyList())
    val parts by warehouseDao.getAllParts().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var expandedIds by remember { mutableStateOf(setOf<Long>()) }
    var addSubForNode by remember { mutableStateOf<Pair<Long?, Int>?>(null) } // parentId to newLevel
    var editNodeTarget by remember { mutableStateOf<WarehouseNodeEntity?>(null) }
    var deleteNodeTarget by remember { mutableStateOf<WarehouseNodeEntity?>(null) }
    var addPartForNode by remember { mutableStateOf<WarehouseNodeEntity?>(null) }
    var editPartTarget by remember { mutableStateOf<SparePartEntity?>(null) }

    suspend fun deleteNodeRecursive(node: WarehouseNodeEntity) {
        parts.filter { it.nodeId == node.id }.forEach { warehouseDao.deletePart(it) }
        nodes.filter { it.parentId == node.id }.forEach { child -> deleteNodeRecursive(child) }
        warehouseDao.deleteNode(node)
    }

    @Composable
    fun RenderNodeTree(parentId: Long?, depth: Int) {
        val children = nodes.filter { it.parentId == parentId }
        children.forEach { node ->
            val isExpanded = expandedIds.contains(node.id)
            val nodeParts = parts.filter { it.nodeId == node.id }
            val subNodes = nodes.filter { it.parentId == node.id }

            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (depth * 10).dp, top = 4.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedIds = if (isExpanded) expandedIds - node.id else expandedIds + node.id
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${node.name} [${node.level} ур.]",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { editNodeTarget = node }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Редактировать", modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = { deleteNodeTarget = node }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { addPartForNode = node },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("+ Позиция (${nodeParts.size})", style = MaterialTheme.typography.labelSmall)
                        }
                        if (node.level < 5) {
                            TextButton(
                                onClick = { addSubForNode = node.id to (node.level + 1) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("+ Подраздел (${subNodes.size})", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    if (isExpanded) {
                        nodeParts.forEach { part ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(part.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Ост.: ${part.quantity} шт. • ${part.price} ₽",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { if (part.quantity > 0) scope.launch { warehouseDao.updatePart(part.copy(quantity = part.quantity - 1)) } },
                                    modifier = Modifier.size(26.dp)
                                ) { Text("-", fontWeight = FontWeight.Bold) }
                                IconButton(
                                    onClick = { scope.launch { warehouseDao.updatePart(part.copy(quantity = part.quantity + 1)) } },
                                    modifier = Modifier.size(26.dp)
                                ) { Text("+", fontWeight = FontWeight.Bold) }
                                IconButton(onClick = { editPartTarget = part }, modifier = Modifier.size(26.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "Изм.", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        RenderNodeTree(parentId = node.id, depth = depth + 1)
                    }
                }
            }
        }
    }
       AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Склад", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                FilledTonalButton(
                    onClick = { addSubForNode = null to 1 },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Раздел", style = MaterialTheme.typography.labelMedium)
                }
            }
        },
           
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (nodes.isEmpty()) {
                    Text("Склад пуст. Нажмите «+ Раздел» для создания категории.")
                } else {
                    RenderNodeTree(parentId = null, depth = 0)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )

    addSubForNode?.let { (parentId, level) ->
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addSubForNode = null },
            title = { Text("Новый раздел (Уровень $level из 5)") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название раздела / подраздела") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            val newId = warehouseDao.insertNode(WarehouseNodeEntity(parentId = parentId, level = level, name = name.trim()))
                            if (parentId != null) expandedIds = expandedIds + parentId
                            expandedIds = expandedIds + newId
                            addSubForNode = null
                        }
                    }
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { addSubForNode = null }) { Text("Отмена") } }
        )
    }

    editNodeTarget?.let { node ->
        var name by remember { mutableStateOf(node.name) }
        AlertDialog(
            onDismissRequest = { editNodeTarget = null },
            title = { Text("Редактировать раздел [${node.level} ур.]") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название раздела") })
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            warehouseDao.updateNode(node.copy(name = name.trim()))
                            editNodeTarget = null
                        }
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editNodeTarget = null }) { Text("Отмена") } }
        )
    }

    deleteNodeTarget?.let { node ->
        AlertDialog(
            onDismissRequest = { deleteNodeTarget = null },
            title = { Text("Удалить «${node.name}»?") },
            text = { Text("Будут удалены также все вложенные подразделы и позиции внутри этого раздела.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            deleteNodeRecursive(node)
                            deleteNodeTarget = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteNodeTarget = null }) { Text("Отмена") } }
        )
    }

    addPartForNode?.let { node ->
        var name by remember { mutableStateOf("") }
        var qty by remember { mutableStateOf("10") }
        var price by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addPartForNode = null },
            title = { Text("Новая позиция в «${node.name}»") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Наименование (напр. 49E / DMEGC 26E)") })
                    OutlinedTextField(value = qty, onValueChange = { qty = it.filter { c -> c.isDigit() } }, label = { Text("Остаток (шт.)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = price, onValueChange = { price = it.filter { c -> c.isDigit() } }, label = { Text("Цена за 1 шт. (₽)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            warehouseDao.insertPart(SparePartEntity(nodeId = node.id, name = name.trim(), quantity = qty.toIntOrNull() ?: 0, price = price.toIntOrNull() ?: 0))
                            expandedIds = expandedIds + node.id
                            addPartForNode = null
                        }
                    }
                }) { Text("Добавить") }
            },
            dismissButton = { TextButton(onClick = { addPartForNode = null }) { Text("Отмена") } }
        )
    }

    editPartTarget?.let { part ->
        var name by remember { mutableStateOf(part.name) }
        var qty by remember { mutableStateOf(part.quantity.toString()) }
        var price by remember { mutableStateOf(part.price.toString()) }
        AlertDialog(
            onDismissRequest = { editPartTarget = null },
            title = { Text("Редактировать позицию") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Наименование") })
                    OutlinedTextField(value = qty, onValueChange = { qty = it.filter { c -> c.isDigit() } }, label = { Text("Остаток (шт.)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = price, onValueChange = { price = it.filter { c -> c.isDigit() } }, label = { Text("Цена за 1 шт. (₽)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            warehouseDao.updatePart(part.copy(name = name.trim(), quantity = qty.toIntOrNull() ?: 0, price = price.toIntOrNull() ?: 0))
                            editPartTarget = null
                        }
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        scope.launch {
                            warehouseDao.deletePart(part)
                            editPartTarget = null
                        }
                    }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { editPartTarget = null }) { Text("Отмена") }
                }
            }
        )
    }
}
