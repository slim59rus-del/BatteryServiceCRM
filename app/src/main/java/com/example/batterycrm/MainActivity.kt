package com.example.batterycrm

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.batterycrm.data.AppDatabase
import com.example.batterycrm.data.OrderStatus
import com.example.batterycrm.data.RepairOrderEntity
import com.example.batterycrm.pdf.PdfDocumentGenerator
import com.example.batterycrm.scanner.QrScannerScreen
import com.example.batterycrm.ui.IncomeStatsDialog
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getDatabase(this)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    BatteryCrmApp(db)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryCrmApp(db: AppDatabase) {
    val context = LocalContext.current
    val pdfGen = remember { PdfDocumentGenerator(context) }
    val dao = db.orderDao()
    val orders by dao.getAllOrders().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var showNewOrderDialog by remember { mutableStateOf(false) }
    var showIncomeDialog by remember { mutableStateOf(false) }
    var justCreatedOrder by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var readyActionOrder by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var issueOrderTarget by remember { mutableStateOf<RepairOrderEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Battery CRM") },
                actions = {
                    IconButton(onClick = { showIncomeDialog = true }) {
                        Icon(Icons.Default.Payments, contentDescription = "Доход")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showNewOrderDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Принять")
            }
        }
    ) { padding ->
        if (orders.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Нет заказов. Нажмите + для приёмки.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(orders) { order ->
                    OrderCard(
                        order = order,
                        onStatusChange = { newStatus ->
                            when (newStatus) {
                                OrderStatus.READY -> {
                                    val updated = order.copy(status = OrderStatus.READY)
                                    scope.launch { dao.updateOrder(updated) }
                                    readyActionOrder = updated
                                }
                                OrderStatus.ISSUED -> {
                                    issueOrderTarget = order
                                }
                                else -> {
                                    scope.launch { dao.updateOrder(order.copy(status = newStatus)) }
                                }
                            }
                        },
                        onPrintIntake = {
                            val file = pdfGen.generateIntakeActPdf(order)
                            pdfGen.printPdfFile(file, "Акт приёма №${order.id}")
                        },
                        onPrintCompletion = {
                            val file = pdfGen.generateCompletionActPdf(order)
                            pdfGen.printPdfFile(file, "Акт работ №${order.id}")
                        }
                    )
                }
            }
        }

        if (showNewOrderDialog) {
            NewOrderDialog(
                onDismiss = { showNewOrderDialog = false },
                onSave = { newOrder ->
                    scope.launch {
                        val id = dao.insertOrder(newOrder)
                        showNewOrderDialog = false
                        justCreatedOrder = newOrder.copy(id = id)
                    }
                }
            )
        }

        justCreatedOrder?.let { savedOrder ->
            AlertDialog(
                onDismissRequest = { justCreatedOrder = null },
                title = { Text("Заказ №${savedOrder.id} принят") },
                text = { Text("Оборудование внесено в базу. Распечатать Акт приёма-передачи?") },
                confirmButton = {
                    Button(onClick = {
                        val file = pdfGen.generateIntakeActPdf(savedOrder)
                        pdfGen.printPdfFile(file, "Акт приёма №${savedOrder.id}")
                        justCreatedOrder = null
                    }) { Text("Распечатать акт приёма") }
                },
                dismissButton = {
                    TextButton(onClick = { justCreatedOrder = null }) { Text("Позже") }
                }
            )
        }

        readyActionOrder?.let { readyOrder ->
            AlertDialog(
                onDismissRequest = { readyActionOrder = null },
                title = { Text("Заказ №${readyOrder.id} готов к выдаче") },
                text = { Text("Выберите дальнейшее действие для клиента ${readyOrder.clientName}:") },
                confirmButton = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${readyOrder.clientPhone}"))
                                context.startActivity(intent)
                            }
                        ) { Text("Позвонить клиенту (${readyOrder.clientPhone})") }

                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val file = pdfGen.generateCompletionActPdf(readyOrder)
                                pdfGen.printPdfFile(file, "Акт работ №${readyOrder.id}")
                                readyActionOrder = null
                            }
                        ) { Text("Распечатать Акт выполненных работ") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { readyActionOrder = null }) { Text("Закрыть") }
                }
            )
        }

        issueOrderTarget?.let { target ->
            IssuePaymentDialog(
                order = target,
                onDismiss = { issueOrderTarget = null },
                onConfirmIssue = { updatedOrder, shouldPrint ->
                    scope.launch {
                        dao.updateOrder(updatedOrder)
                        issueOrderTarget = null
                        if (shouldPrint) {
                            val file = pdfGen.generateCompletionActPdf(updatedOrder)
                            pdfGen.printPdfFile(file, "Акт работ №${updatedOrder.id}")
                        }
                    }
                }
            )
        }

        if (showIncomeDialog) {
            IncomeStatsDialog(orders = orders, onDismiss = { showIncomeDialog = false })
        }
    }
}

@Composable
fun OrderCard(
    order: RepairOrderEntity,
    onStatusChange: (OrderStatus) -> Unit,
    onPrintIntake: () -> Unit,
    onPrintCompletion: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("dd.MM.yyyy", Locale("ru")) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Заказ №${order.id} • ${sdf.format(Date(order.acceptedDate))}", fontWeight = FontWeight.Bold)
                if (order.totalPrice > 0) {
                    Text("${order.totalPrice} ₽", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text("${order.deviceType} ${order.deviceModel}", style = MaterialTheme.typography.titleMedium)
            val idText = order.factorySerialNumber ?: order.intakeStickerCode?.let { "Стикер №$it" } ?: "Без S/N"
            Text("S/N: $idText", style = MaterialTheme.typography.bodySmall)
            Text("Клиент: ${order.clientName} (${order.clientPhone})", style = MaterialTheme.typography.bodyMedium)
            if (order.clientDefectDescription.isNotBlank()) {
                Text("Дефект: ${order.clientDefectDescription}", style = MaterialTheme.typography.bodySmall)
            }
            if (!order.videoFileName.isNullOrBlank()) {
                Text("Видео: ${order.videoFileName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
            if (order.status == OrderStatus.ISSUED && !order.paymentMethod.isNullOrBlank()) {
                val payInfo = if (order.paymentMethod == "Карта" && !order.paymentBank.isNullOrBlank()) {
                    "Оплата: Карта (${order.paymentBank})"
                } else {
                    "Оплата: ${order.paymentMethod}"
                }
                Text(payInfo, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(OrderStatus.values()) { st ->
                    FilterChip(
                        selected = order.status == st,
                        onClick = { if (order.status != st) onStatusChange(st) },
                        label = { Text(st.title) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPrintIntake) { Text("Акт приёма") }
                OutlinedButton(onClick = onPrintCompletion) { Text("Акт работ") }
            }
        }
    }
}

@Composable
fun NewOrderDialog(
    onDismiss: () -> Unit,
    onSave: (RepairOrderEntity) -> Unit
) {
    val context = LocalContext.current
    var clientName by rememberSaveable { mutableStateOf("") }
    var clientPhone by rememberSaveable { mutableStateOf("") }
    var deviceType by rememberSaveable { mutableStateOf("") }
    var deviceModel by rememberSaveable { mutableStateOf("") }
    var serialNumber by rememberSaveable { mutableStateOf("") }
    var isInternalSticker by rememberSaveable { mutableStateOf(false) }
    var defect by rememberSaveable { mutableStateOf("") }
    var condition by rememberSaveable { mutableStateOf("") }
    var savedVideoName by rememberSaveable { mutableStateOf("") }
    var pendingVideoName by rememberSaveable { mutableStateOf("") }
    var voltage by rememberSaveable { mutableStateOf("") }
    var hasCharger by rememberSaveable { mutableStateOf(false) }
    var hasMoisture by rememberSaveable { mutableStateOf(false) }
    var wasOpened by rememberSaveable { mutableStateOf(false) }
    var isSwollen by rememberSaveable { mutableStateOf(false) }

    var showScanner by rememberSaveable { mutableStateOf(false) }

    val videoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo()
    ) { success ->
        if (success && pendingVideoName.isNotBlank()) {
            savedVideoName = pendingVideoName
            Toast.makeText(context, "Видео сохранено: $pendingVideoName", Toast.LENGTH_SHORT).show()
        }
    }

    fun startVideoRecording() {
        val safeOwner = clientName.trim().ifBlank { "Client" }.replace(Regex("[^a-zA-Zа-яА-Я0-9]"), "_")
        val safeSn = serialNumber.trim().ifBlank { "NoSN" }.replace(Regex("[^a-zA-Zа-яА-Я0-9]"), "_")
        val stamp = SimpleDateFormat("ddMMyyyy_HHmm", Locale("ru")).format(Date())
        val fileName = "${safeOwner}_${safeSn}_${stamp}.mp4"
        pendingVideoName = fileName

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/BatteryCRM")
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        if (uri != null) {
            videoLauncher.launch(uri)
        }
    }

    val qrPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) showScanner = true }

    val videoPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) startVideoRecording() }

    if (showScanner) {
        QrScannerScreen(
            onCodeScanned = { code ->
                serialNumber = code
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Приёмка оборудования") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Клиент (ФИО / ООО)") })
                OutlinedTextField(
                    value = clientPhone,
                    onValueChange = { clientPhone = it },
                    label = { Text("Телефон") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                OutlinedTextField(value = deviceType, onValueChange = { deviceType = it }, label = { Text("Тип (Самокат, АКБ, Пылесос)") })
                OutlinedTextField(value = deviceModel, onValueChange = { deviceModel = it }, label = { Text("Производитель / Модель") })

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = serialNumber,
                        onValueChange = { serialNumber = it },
                        label = { Text("S/N или стикер") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (granted) showScanner = true else qrPermLauncher.launch(Manifest.permission.CAMERA)
                    }) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Сканировать QR")
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isInternalSticker, onCheckedChange = { isInternalSticker = it })
                    Text("Заводской S/N отсутствует (наклеен стикер)")
                }

                OutlinedTextField(value = defect, onValueChange = { defect = it }, label = { Text("Дефект со слов клиента") })

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = condition,
                        onValueChange = { condition = it },
                        label = { Text("Внешний вид / царапины") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (granted) startVideoRecording() else videoPermLauncher.launch(Manifest.permission.CAMERA)
                    }) {
                        Icon(Icons.Default.Videocam, contentDescription = "Снять видео")
                    }
                }
                if (savedVideoName.isNotBlank()) {
                    Text("Видео записано: $savedVideoName", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }

                OutlinedTextField(
                    value = voltage,
                    onValueChange = { voltage = it },
                    label = { Text("Напряжение АКБ на входе (В)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = hasCharger, onCheckedChange = { hasCharger = it })
                    Text("Сдано с зарядным устройством (ЗУ)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = hasMoisture, onCheckedChange = { hasMoisture = it })
                    Text("Следы влаги / коррозии")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = wasOpened, onCheckedChange = { wasOpened = it })
                    Text("Следы вскрытия до сервиса")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isSwollen, onCheckedChange = { isSwollen = it })
                    Text("Вздутие / деформация АКБ")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (clientName.isNotBlank() && deviceModel.isNotBlank()) {
                    onSave(
                        RepairOrderEntity(
                            clientName = clientName.trim(),
                            clientPhone = clientPhone.trim(),
                            deviceType = deviceType.trim(),
                            deviceModel = deviceModel.trim(),
                            factorySerialNumber = if (!isInternalSticker && serialNumber.isNotBlank()) serialNumber.trim() else null,
                            intakeStickerCode = if (isInternalSticker && serialNumber.isNotBlank()) serialNumber.trim() else null,
                            clientDefectDescription = defect.trim(),
                            visualConditionNotes = condition.trim(),
                            videoFileName = savedVideoName.ifBlank { null },
                            inputVoltage = voltage.replace(',', '.').toFloatOrNull(),
                            hasCharger = hasCharger,
                            hasMoistureTraces = hasMoisture,
                            wasOpenedBefore = wasOpened,
                            isBatterySwollen = isSwollen
                        )
                    )
                }
            }) { Text("Принять") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssuePaymentDialog(
    order: RepairOrderEntity,
    onDismiss: () -> Unit,
    onConfirmIssue: (RepairOrderEntity, Boolean) -> Unit
) {
    val context = LocalContext.current
    var workPerformed by rememberSaveable { mutableStateOf(order.workPerformed) }
    var totalPrice by rememberSaveable { mutableStateOf(if (order.totalPrice > 0) order.totalPrice.toString() else "") }
    var warrantySeal by rememberSaveable { mutableStateOf(order.warrantySealCode ?: "") }
    var warrantyWorkDays by rememberSaveable { mutableStateOf(order.warrantyWorkDays.toString()) }
    var warrantyPartsDays by rememberSaveable { mutableStateOf(order.warrantyPartsDays.toString()) }
    var paymentMethod by rememberSaveable { mutableStateOf("Карта") }
    var selectedBank by rememberSaveable { mutableStateOf("Т-Банк") }
    var customBank by rememberSaveable { mutableStateOf("") }
    var showSealScanner by rememberSaveable { mutableStateOf(false) }

    val banks = listOf("Т-Банк", "Сбер", "Альфа", "ВТБ", "Озон", "Другой")

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) showSealScanner = true }

    if (showSealScanner) {
        QrScannerScreen(
            title = "Сканируйте гарантийную пломбу",
            onCodeScanned = { code ->
                warrantySeal = code
                showSealScanner = false
            },
            onDismiss = { showSealScanner = false }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выдача и оплата (Заказ №${order.id})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = workPerformed,
                    onValueChange = { workPerformed = it },
                    label = { Text("Выполненные работы и запчасти") },
                    minLines = 2
                )
                OutlinedTextField(
                    value = totalPrice,
                    onValueChange = { totalPrice = it },
                    label = { Text("Сумма к оплате (₽)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = warrantySeal,
                        onValueChange = { warrantySeal = it },
                        label = { Text("Гарантийная пломба №") },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (granted) showSealScanner = true else permLauncher.launch(Manifest.permission.CAMERA)
                    }) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Сканировать пломбу")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = warrantyWorkDays,
                        onValueChange = { warrantyWorkDays = it },
                        label = { Text("Гарантия работы (дн)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = warrantyPartsDays,
                        onValueChange = { warrantyPartsDays = it },
                        label = { Text("Гарантия запчасти (дн)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Способ оплаты:", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paymentMethod == "Наличные",
                        onClick = { paymentMethod = "Наличные" },
                        label = { Text("Наличные") }
                    )
                    FilterChip(
                        selected = paymentMethod == "Карта",
                        onClick = { paymentMethod = "Карта" },
                        label = { Text("Карта / Перевод") }
                    )
                }

                if (paymentMethod == "Карта") {
                    Text("Банк получателя:", style = MaterialTheme.typography.bodySmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(banks) { bank ->
                            FilterChip(
                                selected = selectedBank == bank,
                                onClick = { selectedBank = bank },
                                label = { Text(bank) }
                            )
                        }
                    }
                    if (selectedBank == "Другой") {
                        OutlinedTextField(
                            value = customBank,
                            onValueChange = { customBank = it },
                            label = { Text("Название банка") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val finalBank = if (paymentMethod == "Карта") {
                            if (selectedBank == "Другой") customBank.trim() else selectedBank
                        } else null

                        val updated = order.copy(
                            status = OrderStatus.ISSUED,
                            issuedDate = System.currentTimeMillis(),
                            workPerformed = workPerformed.trim(),
                            totalPrice = totalPrice.toIntOrNull() ?: 0,
                            warrantySealCode = warrantySeal.trim().ifBlank { null },
                            warrantyWorkDays = warrantyWorkDays.toIntOrNull() ?: 30,
                            warrantyPartsDays = warrantyPartsDays.toIntOrNull() ?: 30,
                            paymentMethod = paymentMethod,
                            paymentBank = finalBank
                        )
                        onConfirmIssue(updated, true)
                    }
                ) { Text("Выдать и распечатать Акт") }

                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val finalBank = if (paymentMethod == "Карта") {
                            if (selectedBank == "Другой") customBank.trim() else selectedBank
                        } else null

                        val updated = order.copy(
                            status = OrderStatus.ISSUED,
                            issuedDate = System.currentTimeMillis(),
                            workPerformed = workPerformed.trim(),
                            totalPrice = totalPrice.toIntOrNull() ?: 0,
                            warrantySealCode = warrantySeal.trim().ifBlank { null },
                            warrantyWorkDays = warrantyWorkDays.toIntOrNull() ?: 30,
                            warrantyPartsDays = warrantyPartsDays.toIntOrNull() ?: 30,
                            paymentMethod = paymentMethod,
                            paymentBank = finalBank
                        )
                        onConfirmIssue(updated, false)
                    }
                ) { Text("Выдать без печати") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
