package com.example.batterycrm.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.batterycrm.data.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepairedDialog(
    order: RepairOrderEntity,
    warehouseDao: WarehouseDao,
    onDismiss: () -> Unit,
    onSaveRepaired: (RepairOrderEntity) -> Unit
) {
    val categories by warehouseDao.getAllCategories().collectAsState(initial = emptyList())
    val subcategories by warehouseDao.getAllSubcategories().collectAsState(initial = emptyList())
    val parts by warehouseDao.getAllParts().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var workText by remember { mutableStateOf(order.workPerformed) }
    var priceText by remember { mutableStateOf(if (order.totalPrice > 0) order.totalPrice.toString() else "") }
    var selectedPartCounts by remember { mutableStateOf(mapOf<Long, Int>()) }
    var showPartsPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Заказ №${order.id} отремонтирован", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = workText,
                    onValueChange = { workText = it },
                    label = { Text("Что сделано (перечень работ)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { c -> c.isDigit() } },
                    label = { Text("Итоговая сумма ремонта (₽)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(
                    onClick = { showPartsPicker = !showPartsPicker },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (showPartsPicker) "Скрыть склад запчастей" else "+ Добавить запчасти со склада")
                }

                if (showPartsPicker) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            parts.filter { it.quantity > 0 }.forEach { part ->
                                val subName = subcategories.find { it.id == part.subcategoryId }?.name ?: ""
                                val catName = categories.find { c -> c.id == subcategories.find { it.id == part.subcategoryId }?.categoryId }?.name ?: ""
                                val count = selectedPartCounts[part.id] ?: 0
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${part.name} ($subName)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text("$catName • Ост: ${part.quantity} шт. • ${part.price} ₽", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            if (count > 0) selectedPartCounts = selectedPartCounts + (part.id to (count - 1))
                                        }, modifier = Modifier.size(28.dp)) { Text("-") }
                                        Text("$count", fontWeight = FontWeight.Bold)
                                        IconButton(onClick = {
                                            if (count < part.quantity) selectedPartCounts = selectedPartCounts + (part.id to (count + 1))
                                        }, modifier = Modifier.size(28.dp)) { Text("+") }
                                    }
                                }
                            }
                        }
                    }
                }

                val chosen = selectedPartCounts.filter { it.value > 0 }
                if (chosen.isNotEmpty()) {
                    Text("Выбрано со склада:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    chosen.forEach { (partId, qty) ->
                        parts.find { it.id == partId }?.let { p ->
                            Text("• ${p.name} — $qty шт.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                scope.launch {
                    val summaryLines = mutableListOf<String>()
                    selectedPartCounts.filter { it.value > 0 }.forEach { (partId, qty) ->
                        parts.find { it.id == partId }?.let { p ->
                            summaryLines.add("Запчасть: ${p.name} ($qty шт.)")
                            warehouseDao.updatePart(p.copy(quantity = (p.quantity - qty).coerceAtLeast(0)))
                        }
                    }
                    val combinedParts = listOf(order.partsUsedSummary, summaryLines.joinToString("\n"))
                        .filter { it.isNotBlank() }.joinToString("\n")

                    onSaveRepaired(
                        order.copy(
                            status = OrderStatus.REPAIRED,
                            workPerformed = workText.trim().ifBlank { "Диагностика и ремонт аккумуляторной техники" },
                            partsUsedSummary = combinedParts,
                            totalPrice = priceText.toIntOrNull() ?: order.totalPrice
                        )
                    )
                }
            }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
fun ReadyActionDialog(
    order: RepairOrderEntity,
    onDismiss: () -> Unit,
    onPrintCompletionAct: (RepairOrderEntity) -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Заказ №${order.id} готов к выдаче", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Клиент: ${order.clientName}")
                if (order.totalPrice > 0) {
                    Text("Сумма ремонта: ${order.totalPrice} ₽", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Button(
                    onClick = {
                        val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${order.clientPhone}"))
                        context.startActivity(dial)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Позвонить (${order.clientPhone})")
                }
                OutlinedButton(
                    onClick = { onPrintCompletionAct(order) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Распечатать Акт работ")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssuePaymentDialog(
    order: RepairOrderEntity,
    scannedSeal: String?,
    onScanSealClick: () -> Unit,
    onDismiss: () -> Unit,
    onConfirmIssue: (RepairOrderEntity, Boolean) -> Unit
) {
    var workText by remember { mutableStateOf(order.workPerformed.ifBlank { "Ремонт аккумуляторной техники" }) }
    var priceText by remember { mutableStateOf(if (order.totalPrice > 0) order.totalPrice.toString() else "") }
    var sealCode by remember { mutableStateOf(order.warrantySealCode ?: "") }
    var wWork by remember { mutableStateOf(order.warrantyWorkDays.toString()) }
    var wParts by remember { mutableStateOf(order.warrantyPartsDays.toString()) }
    var payMethod by remember { mutableStateOf("Карта") }
    var bankName by remember { mutableStateOf("Т-Банк") }

    LaunchedEffect(scannedSeal) {
        if (!scannedSeal.isNullOrBlank()) sealCode = scannedSeal
    }

    val banks = listOf("Т-Банк", "Сбер", "Альфа", "ВТБ", "Озон")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Выдача и оплата (Заказ №${order.id})", fontWeight = FontWeight.Bold)
                if (order.totalPrice > 0) {
                    Text(
                        "К оплате: ${order.totalPrice} ₽",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = workText,
                    onValueChange = { workText = it },
                    label = { Text("Выполненные работы") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { c -> c.isDigit() } },
                    label = { Text("Сумма к оплате (₽)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = sealCode,
                        onValueChange = { sealCode = it },
                        label = { Text("Гарантийная пломба №") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onScanSealClick) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Сканировать пломбу")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wWork,
                        onValueChange = { wWork = it.filter { c -> c.isDigit() } },
                        label = { Text("Гар. работы (дн)") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wParts,
                        onValueChange = { wParts = it.filter { c -> c.isDigit() } },
                        label = { Text("Гар. запчасти (дн)") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Способ оплаты:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = payMethod == "Наличные", onClick = { payMethod = "Наличные" }, label = { Text("Наличные") })
                    FilterChip(selected = payMethod == "Карта", onClick = { payMethod = "Карта" }, label = { Text("Карта / Перевод") })
                }
                if (payMethod == "Карта") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        banks.take(3).forEach { b ->
                            FilterChip(selected = bankName == b, onClick = { bankName = b }, label = { Text(b) })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        banks.drop(3).forEach { b ->
                            FilterChip(selected = bankName == b, onClick = { bankName = b }, label = { Text(b) })
                        }
                    }
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Банк получателя") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Button(
                    onClick = {
                        val updated = order.copy(
                            status = OrderStatus.ISSUED,
                            issuedDate = System.currentTimeMillis(),
                            workPerformed = workText.trim(),
                            totalPrice = priceText.toIntOrNull() ?: order.totalPrice,
                            warrantySealCode = sealCode.trim().ifBlank { null },
                            warrantyWorkDays = wWork.toIntOrNull() ?: 30,
                            warrantyPartsDays = wParts.toIntOrNull() ?: 30,
                            paymentMethod = payMethod,
                            paymentBank = if (payMethod == "Карта") bankName.trim() else null
                        )
                        onConfirmIssue(updated, true)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Выдать и распечатать Акт") }

                OutlinedButton(
                    onClick = {
                        val updated = order.copy(
                            status = OrderStatus.ISSUED,
                            issuedDate = System.currentTimeMillis(),
                            workPerformed = workText.trim(),
                            totalPrice = priceText.toIntOrNull() ?: order.totalPrice,
                            warrantySealCode = sealCode.trim().ifBlank { null },
                            warrantyWorkDays = wWork.toIntOrNull() ?: 30,
                            warrantyPartsDays = wParts.toIntOrNull() ?: 30,
                            paymentMethod = payMethod,
                            paymentBank = if (payMethod == "Карта") bankName.trim() else null
                        )
                        onConfirmIssue(updated, false)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Выдать без печати") }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
