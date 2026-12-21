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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.batterycrm.data.*
import com.example.batterycrm.pdf.LabelPrinterHelper
import com.example.batterycrm.pdf.PdfDocumentGenerator
import com.example.batterycrm.scanner.QrScannerScreen
import com.example.batterycrm.ui.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun RepairOrderEntity.isCurrentlyWaitingZip(): Boolean {
    if (status == OrderStatus.READY || status == OrderStatus.ISSUED) return false
    val lastZipEvent = getStatusLogs().lastOrNull {
        it.note.contains("Ожидание ЗИП", ignoreCase = true) ||
            it.note.contains("ЗИП получен", ignoreCase = true)
    } ?: return false
    return lastZipEvent.note.contains("Ожидание ЗИП", ignoreCase = true) &&
        !lastZipEvent.note.contains("ЗИП получен", ignoreCase = true)
}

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
    val folderDao = db.folderDao()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pdfGen = remember { PdfDocumentGenerator(context) }

    var masterProfile by remember { mutableStateOf(MasterPreferences.getProfile(context)) }
    var isFirstSetup by rememberSaveable { mutableStateOf(!MasterPreferences.isConfigured(context)) }
    var showProfileDialog by rememberSaveable { mutableStateOf(!MasterPreferences.isConfigured(context)) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var selectedFolderFilter by rememberSaveable { mutableStateOf(-1L) }

    var showNewOrderDialog by rememberSaveable { mutableStateOf(false) }
    var resumeDraftMode by rememberSaveable { mutableStateOf(false) }
    var activeDraft by remember { mutableStateOf(DraftOrderPreferences.getDraft(context)) }

    var showIncomeDialog by rememberSaveable { mutableStateOf(false) }
    var showWarehouseDialog by rememberSaveable { mutableStateOf(false) }
    var showBackupDialog by rememberSaveable { mutableStateOf(false) }
    var showFolderManagerDialog by rememberSaveable { mutableStateOf(false) }
    var showPeriodReportDialog by rememberSaveable { mutableStateOf(false) }

    var scannerTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var scannedSn by rememberSaveable { mutableStateOf("") }
    var scannedSticker by rememberSaveable { mutableStateOf("") }
    var scannedExtraSnIndex by rememberSaveable { mutableStateOf(-1) }
    var scannedExtraSnValue by rememberSaveable { mutableStateOf("") }
    var scannedSealForIssue by rememberSaveable { mutableStateOf("") }

    var createdOrderForPrint by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var orderForEditDialog by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var orderForApprovedDialog by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var orderForRepairedDialog by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var orderForReadyDialog by remember { mutableStateOf<RepairOrderEntity?>(null) }
    var orderForIssueDialog by remember { mutableStateOf<RepairOrderEntity?>(null) }

    val folders by folderDao.getAllFolders().collectAsState(initial = emptyList())
    val allOrders by remember(searchQuery) {
        if (searchQuery.isBlank()) orderDao.getAllOrders()
        else orderDao.searchOrders(searchQuery.trim())
    }.collectAsState(initial = emptyList())

    val folderScopedOrders = remember(allOrders, selectedFolderFilter) {
        if (selectedFolderFilter == -1L) allOrders
        else allOrders.filter { it.folderId == selectedFolderFilter }
    }

    val filteredOrders = remember(folderScopedOrders, selectedFilter) {
        when (selectedFilter) {
            "ACTIVE" -> folderScopedOrders.filter { it.status != OrderStatus.READY && it.status != OrderStatus.ISSUED }
            "WAITING_ZIP" -> folderScopedOrders.filter { it.isCurrentlyWaitingZip() }
            "READY" -> folderScopedOrders.filter { it.status == OrderStatus.READY }
            "ISSUED" -> folderScopedOrders.filter { it.status == OrderStatus.ISSUED }
            else -> folderScopedOrders
        }
    }

    val currentFolderTitle = remember(selectedFolderFilter, folders) {
        when (selectedFolderFilter) {
            -1L -> "Все разделы"
            0L -> "Общий раздел (Частные)"
            else -> folders.find { it.id == selectedFolderFilter }?.name ?: "Общий раздел"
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
                        resumeDraftMode = false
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
                if (activeDraft != null && !showNewOrderDialog) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1F2937)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Предыдущая карта приёма не заполнена до конца. Продолжить?",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00E5A0)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scannedSn = ""
                                        scannedSticker = ""
                                        scannedExtraSnIndex = -1
                                        scannedExtraSnValue = ""
                                        resumeDraftMode = true
                                        showNewOrderDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                                ) { Text("Да") }
                                OutlinedButton(
                                    onClick = {
                                        DraftOrderPreferences.clearDraft(context)
                                        activeDraft = null
                                    },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                                ) { Text("Нет") }
                            }
                        }
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        FilterChip(
                            selected = selectedFolderFilter == -1L,
                            onClick = { selectedFolderFilter = -1L },
                            label = { Text("Все разделы") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedFolderFilter == 0L,
                            onClick = { selectedFolderFilter = 0L },
                            label = { Text("Общий") }
                        )
                    }
                    items(folders, key = { it.id }) { folder ->
                        FilterChip(
                            selected = selectedFolderFilter == folder.id,
                            onClick = { selectedFolderFilter = folder.id },
                            label = { Text(folder.name) }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { showFolderManagerDialog = true },
                            label = { Text("+ Раздел") },
                            leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { showPeriodReportDialog = true },
                            label = { Text("Отчёт PDF") },
                            leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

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

                val activeCount = folderScopedOrders.count { it.status != OrderStatus.READY && it.status != OrderStatus.ISSUED }
                val waitingZipCount = folderScopedOrders.count { it.isCurrentlyWaitingZip() }
                val readyCount = folderScopedOrders.count { it.status == OrderStatus.READY }
                val issuedCount = folderScopedOrders.count { it.status == OrderStatus.ISSUED }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { FilterChip(selected = selectedFilter == "ALL", onClick = { selectedFilter = "ALL" }, label = { Text("Все (${folderScopedOrders.size})") }) }
                    item { FilterChip(selected = selectedFilter == "ACTIVE", onClick = { selectedFilter = "ACTIVE" }, label = { Text("В работе ($activeCount)") }) }
                    if (waitingZipCount > 0 || selectedFilter == "WAITING_ZIP") {
                        item { FilterChip(selected = selectedFilter == "WAITING_ZIP", onClick = { selectedFilter = "WAITING_ZIP" }, label = { Text("Ожидание ЗИП ($waitingZipCount)") }) }
                    }
                    item { FilterChip(selected = selectedFilter == "READY", onClick = { selectedFilter = "READY" }, label = { Text("Готовы ($readyCount)") }) }
                    item { FilterChip(selected = selectedFilter == "ISSUED", onClick = { selectedFilter = "ISSUED" }, label = { Text("Выданы ($issuedCount)") }) }
                }
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filteredOrders, key = { it.id }) { order ->
                        val folderLabel = if (order.folderId == 0L) ""
                        else folders.find { it.id == order.folderId }?.name ?: ""

                        OrderCardItem(
                            order = order,
                            folderName = folderLabel,
                            onClearWaitingZip = {
                                val updated = order.copy(
                                    statusHistoryJson = order.appendStatusLog(
                                        order.status,
                                        "ЗИП получен на склад (ожидание снято)"
                                    )
                                )
                                scope.launch { orderDao.updateOrder(updated) }
                                Toast.makeText(context, "Пометка «Ожидание ЗИП» снята", Toast.LENGTH_SHORT).show()
                            },
                            onStatusChange = { newStatus ->
                                if (!order.status.canTransitionTo(newStatus)) {
                                    val nextTitle = order.status.nextStatus()?.title ?: "завершён"
                                    Toast.makeText(
                                        context,
                                        "Нельзя перескакивать этапы. Следующий статус: $nextTitle",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    return@OrderCardItem
                                }
                                when (newStatus) {
                                    OrderStatus.APPROVED -> orderForApprovedDialog = order
                                    OrderStatus.REPAIRED -> orderForRepairedDialog = order
                                    OrderStatus.READY -> {
                                        val updated = order.copy(
                                            status = OrderStatus.READY,
                                            statusHistoryJson = order.appendStatusLog(OrderStatus.READY, "Готов к выдаче клиенту")
                                        )
                                        scope.launch { orderDao.updateOrder(updated) }
                                        orderForReadyDialog = updated
                                    }
                                    OrderStatus.ISSUED -> {
                                        scannedSealForIssue = ""
                                        orderForIssueDialog = order
                                    }
                                    else -> {
                                        val note = if (newStatus == OrderStatus.IN_PROGRESS && order.isCurrentlyWaitingZip()) {
                                            "ЗИП получен, передано в работу"
                                        } else {
                                            ""
                                        }
                                        val updated = order.copy(
                                            status = newStatus,
                                            statusHistoryJson = order.appendStatusLog(newStatus, note)
                                        )
                                        scope.launch { orderDao.updateOrder(updated) }
                                    }
                                }
                            },
                            onPrintLabel = { LabelPrinterHelper.generateAndShareIntakeLabel(context, order) },
                            onEditOrder = { orderForEditDialog = order },
                            onPrintHistory = {
                                val file = pdfGen.generateRepairHistoryPdf(order, folderLabel)
                                pdfGen.printOrSharePdf(file, "История ремонта №${order.id}")
                            },
                            onPrintIntake = { pdfGen.printOrSharePdf(pdfGen.generateIntakeActPdf(order), "Акт приёма №${order.id}") },
                            onShareIntake = { pdfGen.sharePdfToMessenger(pdfGen.generateIntakeActPdf(order), "Акт приёма №${order.id}") },
                            onPrintCompletion = { pdfGen.printOrSharePdf(pdfGen.generateCompletionActPdf(order), "Акт работ №${order.id}") },
                            onShareCompletion = { pdfGen.sharePdfToMessenger(pdfGen.generateCompletionActPdf(order), "Акт работ №${order.id}") },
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

        if (showFolderManagerDialog) {
            FolderManagerDialog(
                folders = folders,
                onDismiss = { showFolderManagerDialog = false },
                onCreateFolder = { name ->
                    scope.launch { folderDao.insertFolder(ClientFolderEntity(name = name)) }
                },
                onRenameFolder = { folder, newName ->
                    scope.launch { folderDao.updateFolder(folder.copy(name = newName)) }
                },
                onDeleteFolder = { folder ->
                    scope.launch {
                        orderDao.moveOrdersToDefaultFolder(folder.id)
                        folderDao.deleteFolder(folder)
                        if (selectedFolderFilter == folder.id) selectedFolderFilter = -1L
                    }
                }
            )
        }

        if (showPeriodReportDialog) {
            PeriodReportDialog(
                folderName = currentFolderTitle,
                onDismiss = { showPeriodReportDialog = false },
                onGeneratePdf = { fromMillis, toMillis, shareToMessenger ->
                    scope.launch {
                        val reportOrders = if (selectedFolderFilter == -1L) {
                            orderDao.getAllOrdersByPeriod(fromMillis, toMillis)
                        } else {
                            orderDao.getOrdersByFolderAndPeriod(selectedFolderFilter, fromMillis, toMillis)
                        }
                        if (reportOrders.isEmpty()) {
                            Toast.makeText(context, "За выбранный период записей не найдено", Toast.LENGTH_SHORT).show()
                        } else {
                            val file = pdfGen.generateFolderReportPdf(currentFolderTitle, reportOrders, fromMillis, toMillis)
                            if (shareToMessenger) {
                                pdfGen.sharePdfToMessenger(file, "Отчёт: $currentFolderTitle")
                            } else {
                                pdfGen.printOrSharePdf(file, "Отчёт: $currentFolderTitle")
                            }
                            showPeriodReportDialog = false
                        }
                    }
                }
            )
        }

        orderForEditDialog?.let { target ->
            EditOrderDialog(
                order = target,
                folders = folders,
                onDismiss = { orderForEditDialog = null },
                onSave = { updated ->
                    scope.launch { orderDao.updateOrder(updated) }
                    orderForEditDialog = null
                    Toast.makeText(context, "Карточка №${updated.id} обновлена", Toast.LENGTH_SHORT).show()
                }
            )
        }

        orderForApprovedDialog?.let { target ->
            ApprovedDetailsDialog(
                order = target,
                onDismiss = { orderForApprovedDialog = null },
                onConfirmApproved = { approvedText, agreedPrice, waitingZip, zipPartName ->
                    val summaryNote = buildString {
                        append("Согласовано: ${approvedText.replace("\n", "; ")}")
                        if (agreedPrice > 0) append(" • Сумма: $agreedPrice ₽")
                        if (waitingZip) {
                            append(" • Ожидание ЗИП")
                            if (zipPartName.isNotBlank()) append(" ($zipPartName)")
                        }
                    }
                    val updated = target.copy(
                        status = OrderStatus.APPROVED,
                        workPerformed = approvedText,
                        totalPrice = agreedPrice,
                        statusHistoryJson = target.appendStatusLog(OrderStatus.APPROVED, summaryNote)
                    )
                    scope.launch { orderDao.updateOrder(updated) }
                    orderForApprovedDialog = null
                    Toast.makeText(context, "Согласование по заказу №${target.id} сохранено", Toast.LENGTH_SHORT).show()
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
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Распечатать этикетку 57×25 мм (Funprint) или Акт приёма-передачи для ${created.clientName}?")
                        Button(
                            onClick = {
                                LabelPrinterHelper.generateAndShareIntakeLabel(context, created)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A0), contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Label, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Печать этикетки 57×25 мм", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                pdfGen.printOrSharePdf(pdfGen.generateIntakeActPdf(created), "Акт приёма №${created.id}")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Печать Акта приёма (А4)")
                        }
                        TextButton(
                            onClick = {
                                pdfGen.sharePdfToMessenger(pdfGen.generateIntakeActPdf(created), "Акт приёма №${created.id}")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Отправить Акт в мессенджер")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { createdOrderForPrint = null }) { Text("Готово") }
                }
            )
        }

        orderForRepairedDialog?.let { target ->
            RepairedDialog(
                order = target,
                warehouseDao = warehouseDao,
                onDismiss = { orderForRepairedDialog = null },
                onSaveRepaired = { updated ->
                    val withLog = updated.copy(
                        status = OrderStatus.REPAIRED,
                        statusHistoryJson = target.appendStatusLog(
                            OrderStatus.REPAIRED,
                            "Работы: ${updated.workPerformed.replace("\n", "; ")} (${updated.totalPrice} ₽)"
                        )
                    )
                    scope.launch { orderDao.updateOrder(withLog) }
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
                    val withLog = updated.copy(
                        status = OrderStatus.ISSUED,
                        statusHistoryJson = target.appendStatusLog(
                            OrderStatus.ISSUED,
                            "Выдано клиенту. Оплата: ${updated.paymentMethod ?: "—"} (${updated.totalPrice} ₽)"
                        )
                    )
                    scope.launch { orderDao.updateOrder(withLog) }
                    orderForIssueDialog = null
                    if (printNow) {
                        pdfGen.printOrSharePdf(pdfGen.generateCompletionActPdf(withLog), "Акт работ №${withLog.id}")
                    }
                }
            )
        }

        if (showNewOrderDialog) {
            NewOrderDialog(
                folders = folders,
                initialFolderId = if (selectedFolderFilter > 0L) selectedFolderFilter else 0L,
                initialDraft = if (resumeDraftMode) activeDraft else null,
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
                onDismiss = {
                    activeDraft = DraftOrderPreferences.getDraft(context)
                    showNewOrderDialog = false
                },
                onSave = { newOrder ->
                    scope.launch {
                        val orderWithInitialLog = newOrder.copy(
                            statusHistoryJson = newOrder.appendStatusLog(
                                OrderStatus.ACCEPTED,
                                "Приёмка оборудования",
                                newOrder.acceptedDate
                            )
                        )
                        val newId = orderDao.insertOrder(orderWithInitialLog)
                        DraftOrderPreferences.clearDraft(context)
                        activeDraft = null
                        showNewOrderDialog = false
                        createdOrderForPrint = orderWithInitialLog.copy(id = newId)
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

@Composable
fun ApprovedDetailsDialog(
    order: RepairOrderEntity,
    onDismiss: () -> Unit,
    onConfirmApproved: (approvedText: String, agreedPrice: Int, waitingZip: Boolean, zipPartName: String) -> Unit
) {
    var approvedScope by remember { mutableStateOf(order.workPerformed) }
    var agreedPriceText by remember {
        mutableStateOf(if (order.totalPrice > 0) order.totalPrice.toString() else "")
    }
    var waitingZip by remember { mutableStateOf(false) }
    var zipPartName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B22),
        title = {
            Text(
                text = "Согласование по заказу №${order.id}",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Клиент: ${order.clientName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.LightGray
                )
                OutlinedTextField(
                    value = approvedScope,
                    onValueChange = { approvedScope = it },
                    label = { Text("Какой ремонт согласован *") },
                    placeholder = { Text("Например: Переборка АКБ 21700, замена BMS") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = agreedPriceText,
                    onValueChange = { agreedPriceText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Согласованная сумма, ₽ *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { waitingZip = !waitingZip }
                ) {
                    Checkbox(
                        checked = waitingZip,
                        onCheckedChange = { waitingZip = it }
                    )
                    Text(
                        text = "Запчасти нет в наличии — Ожидание ЗИП",
                        color = if (waitingZip) Color(0xFFFFB74D) else Color.White,
                        fontWeight = if (waitingZip) FontWeight.Bold else FontWeight.Normal
                    )
                }
                if (waitingZip) {
                    OutlinedTextField(
                        value = zipPartName,
                        onValueChange = { zipPartName = it },
                        label = { Text("Какая запчасть заказана (ЗИП)") },
                        placeholder = { Text("Например: Плата BMS 10S или элементы 21700") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val price = agreedPriceText.toIntOrNull() ?: 0
                    if (approvedScope.isNotBlank() && price > 0) {
                        onConfirmApproved(approvedScope.trim(), price, waitingZip, zipPartName.trim())
                    }
                },
                enabled = approvedScope.isNotBlank() && (agreedPriceText.toIntOrNull() ?: 0) > 0,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A0), contentColor = Color.Black)
            ) {
                Text("Подтвердить", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = Color.Gray)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderCardItem(
    order: RepairOrderEntity,
    folderName: String,
    onClearWaitingZip: () -> Unit,
    onStatusChange: (OrderStatus) -> Unit,
    onPrintLabel: () -> Unit,
    onEditOrder: () -> Unit,
    onPrintHistory: () -> Unit,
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
    val nextAllowedStatus = order.status.nextStatus()

    val approvedLogNote = remember(order.statusHistoryJson) {
        order.getStatusLogs()
            .lastOrNull { it.statusName == OrderStatus.APPROVED.name && it.note.isNotBlank() }
            ?.note
    }
    val isWaitingZip = remember(order.statusHistoryJson, order.status) {
        order.isCurrentlyWaitingZip()
    }
    val zipArrivedNote = remember(order.statusHistoryJson, isWaitingZip) {
        if (isWaitingZip) null
        else order.getStatusLogs()
            .lastOrNull { it.note.contains("ЗИП получен", ignoreCase = true) }
            ?.note
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(headerDate, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onPrintLabel, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Label, contentDescription = "Печать этикетки 57×25", tint = Color(0xFF00E5A0), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onPrintHistory, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.History, contentDescription = "История этапов PDF", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onEditOrder, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Редактировать карточку", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }

            if (folderName.isNotBlank()) {
                Text("Раздел: $folderName", style = MaterialTheme.typography.labelSmall, color = Color(0xFF00E5A0), fontWeight = FontWeight.SemiBold)
            }
            if (isWaitingZip) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "⏳ ОЖИДАНИЕ ЗИП",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFB74D),
                        fontWeight = FontWeight.ExtraBold
                    )
                    OutlinedButton(
                        onClick = onClearWaitingZip,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("✓ ЗИП пришёл", style = MaterialTheme.typography.labelSmall, color = Color(0xFF00E5A0))
                    }
                }
            } else if (!zipArrivedNote.isNullOrBlank() && order.status == OrderStatus.APPROVED) {
                Text(
                    text = "✓ $zipArrivedNote",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF00E5A0),
                    fontWeight = FontWeight.SemiBold
                )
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
            if (!approvedLogNote.isNullOrBlank()) {
                Text(
                    text = approvedLogNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isWaitingZip) Color(0xFFFFB74D) else Color(0xFF00E5A0),
                    fontWeight = FontWeight.Medium
                )
            }
            if (order.workPerformed.isNotBlank() && order.status.ordinal >= OrderStatus.REPAIRED.ordinal) {
                Text("Работы: ${order.workPerformed}", style = MaterialTheme.typography.bodySmall)
            }
            if (order.partsUsedSummary.isNotBlank()) Text(order.partsUsedSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (order.totalPrice > 0) {
                val payInfo = if (order.paymentMethod != null) " • Оплата: ${order.paymentMethod}${order.paymentBank?.let { " ($it)" } ?: ""}" else ""
                Text("Сумма: ${order.totalPrice} ₽$payInfo", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }

            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(OrderStatus.entries) { status ->
                    val isCurrent = order.status == status
                    val isNext = status == nextAllowedStatus
                    FilterChip(
                        selected = isCurrent,
                        enabled = isCurrent || isNext,
                        onClick = { if (isNext) onStatusChange(status) },
                        label = {
                            Text(
                                text = if (isNext) "→ ${status.title}" else status.title,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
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
    folders: List<ClientFolderEntity>,
    initialFolderId: Long,
    initialDraft: OrderDraft?,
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
    var selectedFolderId by rememberSaveable { mutableStateOf(initialDraft?.folderId ?: initialFolderId) }
    var folderExpanded by remember { mutableStateOf(false) }

    var clientName by rememberSaveable { mutableStateOf(initialDraft?.clientName ?: "") }
    var clientPhone by rememberSaveable { mutableStateOf(initialDraft?.clientPhone ?: "") }
    var deviceType by rememberSaveable { mutableStateOf("") }
    var deviceModel by rememberSaveable { mutableStateOf(initialDraft?.deviceModel ?: "") }
    var serialNumber by rememberSaveable { mutableStateOf(initialDraft?.serialNumber ?: "") }
    var stickerCode by rememberSaveable { mutableStateOf(initialDraft?.stickerNumber ?: "") }

    val draftExtras = initialDraft?.extraSerials ?: emptyList()
    var extraCount by rememberSaveable { mutableStateOf(draftExtras.size.coerceIn(0, 5)) }
    var extraLabels by rememberSaveable {
        mutableStateOf(List(5) { idx -> draftExtras.getOrNull(idx)?.first ?: "" })
    }
    var extraSerials by rememberSaveable {
        mutableStateOf(List(5) { idx -> draftExtras.getOrNull(idx)?.second ?: "" })
    }

    var accessoriesNotes by rememberSaveable { mutableStateOf(initialDraft?.equipment ?: "") }
    var defect by rememberSaveable { mutableStateOf(initialDraft?.defectDescription ?: "") }
    var visualNotes by rememberSaveable { mutableStateOf("") }
    var recordedVideoName by rememberSaveable { mutableStateOf("") }
    var pendingVideoName by rememberSaveable { mutableStateOf("") }
    var voltage by rememberSaveable { mutableStateOf(initialDraft?.voltage ?: "") }
    var hasMoisture by rememberSaveable { mutableStateOf(initialDraft?.hasMoisture ?: false) }
    var wasOpened by rememberSaveable { mutableStateOf(initialDraft?.wasOpened ?: false) }
    var isSwollen by rememberSaveable { mutableStateOf(initialDraft?.isSwollen ?: false) }

    LaunchedEffect(
        selectedFolderId, clientName, clientPhone, deviceModel, serialNumber,
        stickerCode, accessoriesNotes, defect, voltage, hasMoisture, wasOpened,
        isSwollen, extraCount, extraLabels, extraSerials
    ) {
        val extrasPairs = (0 until extraCount).map { idx -> extraLabels[idx] to extraSerials[idx] }
        DraftOrderPreferences.saveDraft(
            context,
            OrderDraft(
                folderId = selectedFolderId,
                clientName = clientName,
                clientPhone = clientPhone,
                deviceModel = deviceModel,
                serialNumber = serialNumber,
                stickerNumber = stickerCode,
                equipment = accessoriesNotes,
                defectDescription = defect,
                voltage = voltage,
                hasMoisture = hasMoisture,
                wasOpened = wasOpened,
                isSwollen = isSwollen,
                extraSerials = extrasPairs
            )
        )
    }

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

    val currentFolderName = if (selectedFolderId == 0L) "Общий раздел (Частные)"
    else folders.find { it.id == selectedFolderId }?.name ?: "Общий раздел (Частные)"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Приёмка оборудования", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = folderExpanded, onExpandedChange = { folderExpanded = !folderExpanded }) {
                    OutlinedTextField(
                        value = currentFolderName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Раздел / Компания") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = folderExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = folderExpanded, onDismissRequest = { folderExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Общий раздел (Частные)") },
                            onClick = { selectedFolderId = 0L; folderExpanded = false }
                        )
                        folders.forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.name) },
                                onClick = { selectedFolderId = f.id; folderExpanded = false }
                            )
                        }
                    }
                }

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
                        folderId = selectedFolderId,
                        clientName = clientName.trim(),
                        clientPhone = clientPhone.trim(),
                        deviceType = deviceType.trim().ifBlank { "АКБ / Техника" },
                        deviceModel = deviceModel.trim(),
                        factorySerialNumber = serialNumber.trim().ifBlank { null },
                        intakeStickerCode = stickerCode.trim().ifBlank { null },
                        extraSerialsText = extrasList.joinToString("\n"),
                        accessoriesNotes = accessoriesNotes.trim(),
                        clientDefectDescription = defect.trim(),
                        visualConditionNotes = visualNotes.trim(),
                        videoFileName = recordedVideoName.ifBlank { null },
                        inputVoltage = voltage.replace(',', '.').toFloatOrNull(),
                        hasMoistureTraces = hasMoisture,
                        wasOpenedBefore = wasOpened,
                        isBatterySwollen = isSwollen
                    ))
                }
            }) { Text("Принять") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
