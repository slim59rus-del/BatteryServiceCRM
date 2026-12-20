package com.example.batterycrm

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.batterycrm.data.*
import com.example.batterycrm.pdf.PdfDocumentGenerator
import com.example.batterycrm.scanner.QrScannerScreen
import com.example.batterycrm.ui.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getDatabase(this)
        setContent {
            Theme39kWt {
                BatteryCrmApp(db)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryCrmApp(db: AppDatabase) {
    val orderDao = db.orderDao()
    val warehouseDao = db.warehouseDao()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pdfGen = remember { PdfDocumentGenerator(context) }

    var masterProfile by remember { mutableStateOf(MasterPreferences.getProfile(context)) }
    var isFirstSetup by rememberSaveable { mutableStateOf(!MasterPreferences.isConfigured(context)) }
    var showProfileDialog by rememberSaveable { mutableStateOf(!MasterPreferences.isConfigured(context)) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var showNewOrderDialog by rememberSaveable { mutableStateOf(false) }
    var showIncomeDialog by rememberSaveable { mutableStateOf(false) }
    var showWarehouseDialog by rememberSaveable { mutableStateOf(false) }
    var showBackupDialog by rememberSaveable { mutableStateOf(false) }

    var scannerTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var scannedSn by rememberSaveable { mutableStateOf("") }
    var scannedSticker by rememberSaveable { mutableStateOf("") }
    var scannedExtraSnIndex by rememberSaveable { mutableStateOf(-1) }
    var scannedExtraSnValue by rememberSaveable { mutableStateOf("") }
    var scannedSealForIssue by rememberSaveable { mutableStateOf("") }
    var createdOrderForPrint by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var orderForRepairedDialog by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var orderForReadyDialog by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var orderForIssueDialog by remember { mutableStateOf<RepairOrderEntity?>(null) }

    val allOrders by remember(searchQuery) {
        if (searchQuery.isBlank()) orderDao.getAllOrders()
        else orderDao.searchOrders(searchQuery.trim())
    }.collectAsState(initial = emptyList())

    val filteredOrders = remember(allOrders, selectedFilter) {
        when (selectedFilter) {
            "ACTIVE" -> allOrders.filter { it.status != OrderStatus.READY && it.status != OrderStatus.ISSUED }
            "READY" -> allOrders.filter { it.status == OrderStatus.READY }
            "ISSUED" -> allOrders.filter { it.status == OrderStatus.ISSUED }
            else -> allOrders
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                DatabaseBackup.importBackup(context, db, uri)
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(context, "Нужно разрешение на камеру", Toast.LENGTH_SHORT).show()
            scannerTarget = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = masterProfile.serviceBrand.ifBlank { "Сервис CRM" },
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                            if (masterProfile.address.isNotBlank()) {
                                Text(
                                    text = masterProfile.address,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { showWarehouseDialog = true }) {
                            Icon(Icons.Default.Inventory2, contentDescription = "Склад", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { showIncomeDialog = true }) {
                            Icon(Icons.Default.Payments, contentDescription = "Доход", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { showBackupDialog = true }) {
                            Icon(Icons.Default.CloudSync, contentDescription = "Бэкап", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            scannerTarget = "SEARCH"
                        }) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Поиск по QR")
                        }
                        IconButton(onClick = { showProfileDialog = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Реквизиты СЦ", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        scannedSn = ""
                        scannedSticker = ""
                        scannedExtraSnIndex = -1
                        scannedExtraSnValue = ""
                        showNewOrderDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Новый заказ")
                }
            }
        ) { padding ->
            Column(modifier = Modifier.padding(padding).padding(horizontal = 12.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Поиск: S/N, пломба, клиент, телефон...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить")
                            }
                        }
                    },
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(6.dp))

                val activeCount = allOrders.count { it.status != OrderStatus.READY && it.status != OrderStatus.ISSUED }
                val readyCount = allOrders.count { it.status == OrderStatus.READY }
                val issuedCount = allOrders.count { it.status == OrderStatus.ISSUED }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { FilterChip(selected = selectedFilter == "ALL", onClick = { selectedFilter = "ALL" }, label = { Text("Все (${allOrders.size})") }) }
                    item { FilterChip(selected = selectedFilter == "ACTIVE", onClick = { selectedFilter = "ACTIVE" }, label = { Text("В работе ($activeCount)") }) }
                    item { FilterChip(selected = selectedFilter == "READY", onClick = { selectedFilter = "READY" }, label = { Text("Готовы ($readyCount)") }) }
                    item { FilterChip(selected = selectedFilter == "ISSUED", onClick = { selectedFilter = "ISSUED" }, label = { Text("Выданы ($issuedCount)") }) }
                }
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filteredOrders, key = { it.id }) { order ->
                        OrderCardItem(
                            order = order,
                            onStatusChange = { newStatus ->
                                when (newStatus) {
                                    OrderStatus.REPAIRED -> orderForRepairedDialog = order
                                    OrderStatus.READY -> {
                                        val updated = order.copy(status = OrderStatus.READY)
                                        scope.launch { orderDao.updateOrder(updated) }
                                        orderForReadyDialog = updated
                                    }
                                    OrderStatus.ISSUED -> {
                                        scannedSealForIssue = ""
                                        orderForIssueDialog = order
                                    }
                                    else -> scope.launch { orderDao.updateOrder(order.copy(status = newStatus)) }
                                }
                            },
                            onPrintIntake = { pdfGen.printOrSharePdf(pdfGen.generateIntakeActPdf(order), "Акт приёма №${order.id}") },
                            onShareIntake = { pdfGen.sharePdfFile(pdfGen.generateIntakeActPdf(order)) },
                            onPrintCompletion = { pdfGen.printOrSharePdf(pdfGen.generateCompletionActPdf(order), "Акт работ №${order.id}") },
                            onShareCompletion = { pdfGen.sharePdfFile(pdfGen.generateCompletionActPdf(order)) },
                            onDelete = { scope.launch { orderDao.deleteOrder(order) } }
                        )
                    }
                }
            }
        }
        if (showProfileDialog) {
            MasterProfileDialog(
                initialProfile = masterProfile,
                isFirstSetup = isFirstSetup,
                onDismiss = { showProfileDialog = false },
                onSave = { updatedProfile ->
                    MasterPreferences.saveProfile(context, updatedProfile)
                    masterProfile = updatedProfile
                    isFirstSetup = false
                    showProfileDialog = false
                }
            )
        }

        if (showBackupDialog) {
            AlertDialog(
                onDismissRequest = { showBackupDialog = false },
                title = { Text("Резервная копия базы", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Сохраняйте копию в память телефона (Загрузки/39kWt_CRM) или в Telegram. Поддерживается восстановление из .json и старых .db файлов.")
                        Button(
                            onClick = {
                                scope.launch { DatabaseBackup.saveToPhoneDownloads(context, db) }
                                showBackupDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Сохранить в память телефона") }
                        FilledTonalButton(
                            onClick = {
                                scope.launch { DatabaseBackup.exportAndShareBackup(context, db) }
                                showBackupDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Отправить файл в Telegram") }
                        OutlinedButton(
                            onClick = {
                                restoreLauncher.launch(arrayOf("*/*"))
                                showBackupDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Восстановить из файла (.json / .db)") }
                    }
                },
                confirmButton = { TextButton(onClick = { showBackupDialog = false }) { Text("Закрыть") } }
            )
        }

        if (showWarehouseDialog) {
            WarehouseDialog(warehouseDao = warehouseDao, onDismiss = { showWarehouseDialog = false })
        }

        if (showIncomeDialog) {
            IncomeStatsDialog(orders = allOrders, onDismiss = { showIncomeDialog = false })
        }

        createdOrderForPrint?.let { created ->
            AlertDialog(
                onDismissRequest = { createdOrderForPrint = null },
                title = { Text("Заказ №${created.id} принят!", fontWeight = FontWeight.Bold) },
                text = { Text("Распечатать или отправить Акт приёма-передачи для ${created.clientName}?") },
                confirmButton = {
                    Button(onClick = {
                        pdfGen.printOrSharePdf(pdfGen.generateIntakeActPdf(created), "Акт приёма №${created.id}")
                        createdOrderForPrint = null
                    }) { Text("Печать") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            pdfGen.sharePdfFile(pdfGen.generateIntakeActPdf(created))
                            createdOrderForPrint = null
                        }) { Text("Отправить PDF") }
                        TextButton(onClick = { createdOrderForPrint = null }) { Text("Позже") }
                    }
                }
            )
        }

        orderForRepairedDialog?.let { target ->
            RepairedDialog(
                order = target,
                warehouseDao = warehouseDao,
                onDismiss = { orderForRepairedDialog = null },
                onSaveRepaired = { updated ->
                    scope.launch { orderDao.updateOrder(updated) }
                    orderForRepairedDialog = null
                }
            )
        }

        orderForReadyDialog?.let { target ->
            ReadyActionDialog(
                order = target,
                onDismiss = { orderForReadyDialog = null },
                onPrintCompletionAct = { ord -> pdfGen.printOrSharePdf(pdfGen.generateCompletionActPdf(ord), "Акт работ №${ord.id}") }
            )
        }

        orderForIssueDialog?.let { target ->
            IssuePaymentDialog(
                order = target,
                scannedSeal = scannedSealForIssue,
                onScanSealClick = {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    scannerTarget = "SEAL"
                },
                onDismiss = { orderForIssueDialog = null },
                onConfirmIssue = { updated, printNow ->
                    scope.launch { orderDao.updateOrder(updated) }
                    orderForIssueDialog = null
                    if (printNow) {
                        pdfGen.printOrSharePdf(pdfGen.generateCompletionActPdf(updated), "Акт работ №${updated.id}")
                    }
                }
            )
        }

        if (showNewOrderDialog) {
            NewOrderDialog(
                scannedSn = scannedSn,
                scannedSticker = scannedSticker,
                scannedExtraIndex = scannedExtraSnIndex,
                scannedExtraValue = scannedExtraSnValue,
                onScanSnClick = {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    scannerTarget = "SN"
                },
                onScanStickerClick = {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    scannerTarget = "STICKER"
                },
                onScanExtraClick = { idx ->
                    scannedExtraSnIndex = idx
                    scannedExtraSnValue = ""
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    scannerTarget = "EXTRA"
                },
                onDismiss = { showNewOrderDialog = false },
                onSave = { newOrder ->
                    scope.launch {
                        val newId = orderDao.insertOrder(newOrder)
                        showNewOrderDialog = false
                        createdOrderForPrint = newOrder.copy(id = newId)
                    }
                }
            )
        }

        if (scannerTarget != null) {
            Dialog(
                onDismissRequest = { scannerTarget = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    QrScannerScreen(
                        onCodeScanned = { code ->
                            when (scannerTarget) {
                                "SN" -> scannedSn = code
                                "STICKER" -> scannedSticker = code
                                "EXTRA" -> scannedExtraSnValue = code
                                "SEAL" -> scannedSealForIssue = code
                                "SEARCH" -> searchQuery = code
                            }
                            scannerTarget = null
                        },
                        onDismiss = { scannerTarget = null }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderCardItem(
    order: RepairOrderEntity,
    onStatusChange: (OrderStatus) -> Unit,
    onPrintIntake: () -> Unit,
    onShareIntake: () -> Unit,
    onPrintCompletion: () -> Unit,
    onShareCompletion: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy", Locale("ru")) }
    val headerDate = "Заказ №${order.id} • Принят ${dateFormat.format(Date(order.acceptedDate))}" +
        (order.issuedDate?.let { " • Выдан ${dateFormat.format(Date(it))}" } ?: "")

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(headerDate, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error)
                }
            }
            Text("${order.deviceType} ${order.deviceModel}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (!order.factorySerialNumber.isNullOrBlank()) Text("S/N: ${order.factorySerialNumber}", style = MaterialTheme.typography.bodySmall)
            if (!order.intakeStickerCode.isNullOrBlank()) Text("Стикер приёмки: ${order.intakeStickerCode}", style = MaterialTheme.typography.bodySmall)
            if (order.extraSerialsText.isNotBlank()) Text("Доп. S/N: ${order.extraSerialsText.replace("\n", "; ")}", style = MaterialTheme.typography.bodySmall)
            if (order.accessoriesNotes.isNotBlank()) Text("Комплект: ${order.accessoriesNotes}", style = MaterialTheme.typography.bodySmall)
            if (!order.warrantySealCode.isNullOrBlank()) Text("Гарант. пломба: ${order.warrantySealCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            if (!order.videoFileName.isNullOrBlank()) Text("Видео осмотра: ${order.videoFileName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)

            Text("Клиент: ${order.clientName}", style = MaterialTheme.typography.bodyMedium)
            if (order.clientPhone.isNotBlank()) {
                Text(
                    text = "Тел.: ${order.clientPhone}",
                    style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${order.clientPhone}")))
                    }
                )
            }

            if (order.clientDefectDescription.isNotBlank()) Text("Дефект: ${order.clientDefectDescription}", style = MaterialTheme.typography.bodySmall)
            if (order.workPerformed.isNotBlank()) Text("Работы: ${order.workPerformed}", style = MaterialTheme.typography.bodySmall)
            if (order.partsUsedSummary.isNotBlank()) Text(order.partsUsedSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (order.totalPrice > 0) {
                val payInfo = if (order.paymentMethod != null) " • Оплата: ${order.paymentMethod}${order.paymentBank?.let { " ($it)" } ?: ""}" else ""
                Text("Сумма: ${order.totalPrice} ₽$payInfo", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }

            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(OrderStatus.entries) { status ->
                    FilterChip(selected = order.status == status, onClick = { onStatusChange(status) }, label = { Text(status.title, style = MaterialTheme.typography.labelSmall) })
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onPrintIntake, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Акт приёма", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onShareIntake, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Share, contentDescription = "Отправить акт приёма", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                OutlinedButton(onClick = onPrintCompletion, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Акт работ", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onShareCompletion, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Share, contentDescription = "Отправить акт работ", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewOrderDialog(
    scannedSn: String,
    scannedSticker: String,
    scannedExtraIndex: Int,
    scannedExtraValue: String,
    onScanSnClick: () -> Unit,
    onScanStickerClick: () -> Unit,
    onScanExtraClick: (Int) -> Unit,
    onDismiss: () -> Unit,
    onSave: (RepairOrderEntity) -> Unit
) {
    val context = LocalContext.current
    var clientName by rememberSaveable { mutableStateOf("") }
    var clientPhone by rememberSaveable { mutableStateOf("") }
    var deviceType by rememberSaveable { mutableStateOf("") }
    var deviceModel by rememberSaveable { mutableStateOf("") }
    var serialNumber by rememberSaveable { mutableStateOf("") }
    var stickerCode by rememberSaveable { mutableStateOf("") }
    var extraCount by rememberSaveable { mutableStateOf(0) }
    var extraLabels by rememberSaveable { mutableStateOf(listOf("", "", "", "", "")) }
    var extraSerials by rememberSaveable { mutableStateOf(listOf("", "", "", "", "")) }
    var accessoriesNotes by rememberSaveable { mutableStateOf("") }
    var defect by rememberSaveable { mutableStateOf("") }
    var visualNotes by rememberSaveable { mutableStateOf("") }
    var recordedVideoName by rememberSaveable { mutableStateOf("") }
    var pendingVideoName by rememberSaveable { mutableStateOf("") }
    var voltage by rememberSaveable { mutableStateOf("") }
    var hasMoisture by rememberSaveable { mutableStateOf(false) }
    var wasOpened by rememberSaveable { mutableStateOf(false) }
    var isSwollen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(scannedSn) { if (scannedSn.isNotBlank()) serialNumber = scannedSn }
    LaunchedEffect(scannedSticker) { if (scannedSticker.isNotBlank()) stickerCode = scannedSticker }
    LaunchedEffect(scannedExtraIndex, scannedExtraValue) {
        if (scannedExtraIndex in 0..4 && scannedExtraValue.isNotBlank()) {
            extraSerials = extraSerials.toMutableList().also { it[scannedExtraIndex] = scannedExtraValue }
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { success ->
        if (success && pendingVideoName.isNotBlank()) {
            recordedVideoName = pendingVideoName
            if (visualNotes.isBlank()) visualNotes = "Видеофиксация: $pendingVideoName"
            Toast.makeText(context, "Видео сохранено: $pendingVideoName", Toast.LENGTH_LONG).show()
        }
    }

    fun startVideoRecording() {
        val safeOwner = clientName.trim().ifBlank { "БезИмени" }.replace(Regex("[^a-zA-Zа-яА-Я0-9_-]"), "_")
        val safeSn = (serialNumber.ifBlank { stickerCode }).trim().ifBlank { "БезSN" }.replace(Regex("[^a-zA-Zа-яА-Я0-9_-]"), "_")
        val stamp = SimpleDateFormat("ddMMyyyy_HHmm", Locale.getDefault()).format(Date())
        val fileName = "${safeOwner}_${safeSn}_${stamp}.mp4"
        pendingVideoName = fileName

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/39kWt_CRM")
        }
        val uri: Uri? = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        if (uri != null) videoLauncher.launch(uri)
        else Toast.makeText(context, "Не удалось создать видеофайл", Toast.LENGTH_SHORT).show()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Приёмка оборудования", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("ФИО клиента *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = clientPhone, onValueChange = { clientPhone = it }, label = { Text("Телефон *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = deviceType, onValueChange = { deviceType = it }, label = { Text("Тип техники (Пылесос / Самокат / АКБ)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = deviceModel, onValueChange = { deviceModel = it }, label = { Text("Модель (Dyson V10 / Ninebot Max) *") }, modifier = Modifier.fillMaxWidth())

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = serialNumber, onValueChange = { serialNumber = it }, label = { Text("Основной S/N") }, modifier = Modifier.weight(1f))
                    IconButton(onClick = onScanSnClick) { Icon(Icons.Default.QrCodeScanner, contentDescription = "Сканировать S/N") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = stickerCode, onValueChange = { stickerCode = it }, label = { Text("Стикер приёмки (QR)") }, modifier = Modifier.weight(1f))
                    IconButton(onClick = onScanStickerClick) { Icon(Icons.Default.QrCodeScanner, contentDescription = "Сканировать стикер") }
                }

                for (i in 0 until extraCount) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = extraLabels[i],
                                onValueChange = { v -> extraLabels = extraLabels.toMutableList().also { it[i] = v } },
                                label = { Text("Доп. узел №${i + 1} (База / ЗУ / Щётка)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = extraSerials[i],
                                    onValueChange = { v -> extraSerials = extraSerials.toMutableList().also { it[i] = v } },
                                    label = { Text("S/N узла №${i + 1}") },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onScanExtraClick(i) }) { Icon(Icons.Default.QrCodeScanner, contentDescription = "Сканировать доп. S/N") }
                            }
                        }
                    }
                }
                if (extraCount < 5) {
                    OutlinedButton(onClick = { extraCount++ }, modifier = Modifier.fillMaxWidth()) {
                        Text("+ Добавить доп. S/N (${extraCount}/5)")
                    }
                }

                OutlinedTextField(value = accessoriesNotes, onValueChange = { accessoriesNotes = it }, label = { Text("Комплектация (ЗУ, база, щётка, чехол...)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = defect, onValueChange = { defect = it }, label = { Text("Заявленный дефект") }, modifier = Modifier.fillMaxWidth())

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = visualNotes, onValueChange = { visualNotes = it }, label = { Text("Внешний вид / царапины") }, modifier = Modifier.weight(1f))
                    IconButton(onClick = { startVideoRecording() }) { Icon(Icons.Default.Videocam, contentDescription = "Снять видео осмотра", tint = MaterialTheme.colorScheme.primary) }
                }
                if (recordedVideoName.isNotBlank()) Text("Видео: $recordedVideoName", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)

                OutlinedTextField(value = voltage, onValueChange = { voltage = it }, label = { Text("Напряжение на клеммах (В)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())

                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = hasMoisture, onCheckedChange = { hasMoisture = it }); Text("Следы влаги / залития") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = wasOpened, onCheckedChange = { wasOpened = it }); Text("Следы вскрытия до СЦ") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = isSwollen, onCheckedChange = { isSwollen = it }); Text("Вздутие / деформация АКБ") }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (clientName.isNotBlank() && deviceModel.isNotBlank()) {
                    val extrasList = (0 until extraCount).mapNotNull { idx ->
                        val lbl = extraLabels[idx].trim()
                        val sn = extraSerials[idx].trim()
                        if (lbl.isNotBlank() || sn.isNotBlank()) "${lbl.ifBlank { "Узел №${idx + 1}" }}: ${sn.ifBlank { "б/н" }}" else null
                    }
                    onSave(RepairOrderEntity(
                        clientName = clientName.trim(), clientPhone = clientPhone.trim(),
                        deviceType = deviceType.trim().ifBlank { "АКБ / Техника" }, deviceModel = deviceModel.trim(),
                        factorySerialNumber = serialNumber.trim().ifBlank { null },
                        intakeStickerCode = stickerCode.trim().ifBlank { null },
                        extraSerialsText = extrasList.joinToString("\n"),
                        accessoriesNotes = accessoriesNotes.trim(),
                        clientDefectDescription = defect.trim(), visualConditionNotes = visualNotes.trim(),
                        videoFileName = recordedVideoName.ifBlank { null },
                        inputVoltage = voltage.replace(',', '.').toFloatOrNull(),
                        hasMoistureTraces = hasMoisture, wasOpenedBefore = wasOpened, isBatterySwollen = isSwollen
                    ))
                }
            }) { Text("Принять") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
