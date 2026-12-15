package com.example.batterycrm

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.batterycrm.data.AppDatabase
import com.example.batterycrm.data.RepairOrderEntity
import com.example.batterycrm.scanner.QrScannerScreen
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
    val dao = db.orderDao()
    val orders by dao.getAllOrders().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showNewOrderDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Battery Service CRM") })
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showNewOrderDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Принять в ремонт")
            }
        }
    ) { padding ->
        if (orders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Нет активных заказов. Нажмите + для приёмки.")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(orders) { order ->
                    OrderCard(order)
                }
            }
        }

        if (showNewOrderDialog) {
            NewOrderDialog(
                onDismiss = { showNewOrderDialog = false },
                onSave = { newOrder ->
                    scope.launch {
                        dao.insertOrder(newOrder)
                        showNewOrderDialog = false
                    }
                }
            )
        }
    }
}

@Composable
fun OrderCard(order: RepairOrderEntity) {
    val sdf = remember { SimpleDateFormat("dd.MM.yyyy", Locale("ru")) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Заказ №${order.id} • ${sdf.format(Date(order.acceptedDate))}", fontWeight = FontWeight.Bold)
                AssistChip(onClick = {}, label = { Text(order.status.title) })
            }
            Spacer(Modifier.height(4.dp))
            Text("${order.deviceType} ${order.deviceModel}", style = MaterialTheme.typography.titleMedium)
            val idText = order.factorySerialNumber ?: order.intakeStickerCode?.let { "Стикер №$it" } ?: "Без S/N"
            Text("S/N: $idText", style = MaterialTheme.typography.bodySmall)
            Text("Клиент: ${order.clientName} (${order.clientPhone})", style = MaterialTheme.typography.bodyMedium)
            if (order.clientDefectDescription.isNotBlank()) {
                Text("Дефект: ${order.clientDefectDescription}", style = MaterialTheme.typography.bodySmall)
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
    var clientName by remember { mutableStateOf("") }
    var clientPhone by remember { mutableStateOf("") }
    var deviceType by remember { mutableStateOf("") }
    var deviceModel by remember { mutableStateOf("") }
    var serialNumber by remember { mutableStateOf("") }
    var isInternalSticker by remember { mutableStateOf(false) }
    var defect by remember { mutableStateOf("") }
    var condition by remember { mutableStateOf("") }
    var voltage by remember { mutableStateOf("") }
    var hasCharger by remember { mutableStateOf(false) }
    var hasMoisture by remember { mutableStateOf(false) }
    var wasOpened by remember { mutableStateOf(false) }
    var isSwollen by remember { mutableStateOf(false) }

    var showScanner by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showScanner = true
    }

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
                        if (granted) showScanner = true else permissionLauncher.launch(Manifest.permission.CAMERA)
                    }) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Сканировать")
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isInternalSticker, onCheckedChange = { isInternalSticker = it })
                    Text("Заводской S/N отсутствует (наклеен стикер)")
                }

                OutlinedTextField(value = defect, onValueChange = { defect = it }, label = { Text("Дефект со слов клиента") })
                OutlinedTextField(value = condition, onValueChange = { condition = it }, label = { Text("Внешний вид / царапины") })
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
            Button(
                onClick = {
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
                                inputVoltage = voltage.replace(',', '.').toFloatOrNull(),
                                hasCharger = hasCharger,
                                hasMoistureTraces = hasMoisture,
                                wasOpenedBefore = wasOpened,
                                isBatterySwollen = isSwollen
                            )
                        )
                    }
                }
            ) { Text("Принять") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
