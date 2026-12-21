package com.example.batterycrm.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.batterycrm.data.ClientFolderEntity
import com.example.batterycrm.data.RepairOrderEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditOrderDialog(
    order: RepairOrderEntity,
    folders: List<ClientFolderEntity>,
    onDismiss: () -> Unit,
    onSave: (RepairOrderEntity) -> Unit
) {
    var selectedFolderId by remember { mutableStateOf(order.folderId) }
    var clientName by remember { mutableStateOf(order.clientName) }
    var clientPhone by remember { mutableStateOf(order.clientPhone) }
    var deviceType by remember { mutableStateOf(order.deviceType) }
    var deviceModel by remember { mutableStateOf(order.deviceModel) }
    var serialNumber by remember { mutableStateOf(order.factorySerialNumber ?: "") }
    var stickerCode by remember { mutableStateOf(order.intakeStickerCode ?: "") }
    var extraSerials by remember { mutableStateOf(order.extraSerialsText) }
    var accessories by remember { mutableStateOf(order.accessoriesNotes) }
    var defect by remember { mutableStateOf(order.clientDefectDescription) }
    var folderExpanded by remember { mutableStateOf(false) }

    val currentFolderName = if (selectedFolderId == 0L) "Общий раздел (Частные)"
    else folders.find { it.id == selectedFolderId }?.name ?: "Общий раздел (Частные)"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B22),
        title = { Text("Редактирование заказа №${order.id}", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("ФИО / Представитель") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = clientPhone, onValueChange = { clientPhone = it }, label = { Text("Телефон") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = deviceType, onValueChange = { deviceType = it }, label = { Text("Тип устройства") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = deviceModel, onValueChange = { deviceModel = it }, label = { Text("Модель") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = serialNumber, onValueChange = { serialNumber = it }, label = { Text("Заводской S/N") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = stickerCode, onValueChange = { stickerCode = it }, label = { Text("Стикер приёмки") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = extraSerials, onValueChange = { extraSerials = it }, label = { Text("Доп. S/N узлов") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = accessories, onValueChange = { accessories = it }, label = { Text("Комплектация") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = defect, onValueChange = { defect = it }, label = { Text("Заявленный дефект") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (clientName.isNotBlank() && deviceModel.isNotBlank()) {
                        onSave(
                            order.copy(
                                folderId = selectedFolderId,
                                clientName = clientName.trim(),
                                clientPhone = clientPhone.trim(),
                                deviceType = deviceType.trim(),
                                deviceModel = deviceModel.trim(),
                                factorySerialNumber = serialNumber.trim().ifBlank { null },
                                intakeStickerCode = stickerCode.trim().ifBlank { null },
                                extraSerialsText = extraSerials.trim(),
                                accessoriesNotes = accessories.trim(),
                                clientDefectDescription = defect.trim()
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A0), contentColor = Color.Black)
            ) { Text("Сохранить", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена", color = Color.Gray) }
        }
    )
}
@Composable
fun FolderManagerDialog(
    folders: List<ClientFolderEntity>,
    onDismiss: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (ClientFolderEntity, String) -> Unit,
    onDeleteFolder: (ClientFolderEntity) -> Unit
) {
    var newFolderName by remember { mutableStateOf("") }
    var editingFolder by remember { mutableStateOf<ClientFolderEntity?>(null) }
    var editText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B22),
        title = { Text("Разделы / Компании", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        label = { Text("Название раздела") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newFolderName.isNotBlank()) {
                                onCreateFolder(newFolderName.trim())
                                newFolderName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A0), contentColor = Color.Black),
                        modifier = Modifier.padding(top = 8.dp)
                    ) { Text("+") }
                }

                if (folders.isEmpty()) {
                    Text("Разделов пока нет. Все заказы находятся в общем списке.", color = Color.Gray, fontSize = 13.sp)
                } else {
                    folders.forEach { folder ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1117))) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                if (editingFolder?.id == folder.id) {
                                    OutlinedTextField(
                                        value = editText,
                                        onValueChange = { editText = it },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            if (editText.isNotBlank()) onRenameFolder(folder, editText.trim())
                                            editingFolder = null
                                        }) { Text("Сохранить", color = Color(0xFF00E5A0)) }
                                        TextButton(onClick = { editingFolder = null }) { Text("Отмена", color = Color.Gray) }
                                    }
                                } else {
                                    Text(folder.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        TextButton(onClick = { editingFolder = folder; editText = folder.name }) {
                                            Text("Переименовать", color = Color(0xFF00E5A0), fontSize = 12.sp)
                                        }
                                        TextButton(onClick = { onDeleteFolder(folder) }) {
                                            Text("Удалить", color = Color(0xFFFF6B6B), fontSize = 12.sp)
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
            TextButton(onClick = onDismiss) { Text("Закрыть", color = Color(0xFF00E5A0)) }
        }
    )
}
@Composable
fun PeriodReportDialog(
    folderName: String,
    onDismiss: () -> Unit,
    onGeneratePdf: (fromMillis: Long, toMillis: Long, shareToMessenger: Boolean) -> Unit
) {
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy", Locale("ru")) }

    val initialStart = remember {
        Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -7)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val initialEnd = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    var fromMillis by remember { mutableStateOf(initialStart) }
    var toMillis by remember { mutableStateOf(initialEnd) }

    fun pickDate(currentMillis: Long, isEndOfDay: Boolean, onSelected: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val chosen = Calendar.getInstance().apply {
                    set(year, month, day)
                    if (isEndOfDay) {
                        set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
                    } else {
                        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }
                }.timeInMillis
                onSelected(chosen)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B22),
        title = { Text("Выгрузка отчёта за период", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Раздел: $folderName", color = Color(0xFF00E5A0), fontWeight = FontWeight.SemiBold)
                OutlinedButton(
                    onClick = { pickDate(fromMillis, false) { fromMillis = it } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("С даты: ${dateFormat.format(Date(fromMillis))}", color = Color.White)
                }
                OutlinedButton(
                    onClick = { pickDate(toMillis, true) { toMillis = it } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("По дату: ${dateFormat.format(Date(toMillis))}", color = Color.White)
                }
                Button(
                    onClick = { onGeneratePdf(fromMillis, toMillis, false) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A0), contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Печать / Сохранить PDF", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onGeneratePdf(fromMillis, toMillis, true) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Отправить в мессенджер", color = Color(0xFF00E5A0)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть", color = Color.Gray) }
        }
    )
}
