package com.example.batterycrm.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.batterycrm.pdf.MasterProfile

@Composable
fun MasterProfileDialog(
    initialProfile: MasterProfile,
    isFirstSetup: Boolean,
    onDismiss: () -> Unit,
    onSave: (MasterProfile) -> Unit
) {
    var serviceBrand by remember { mutableStateOf(initialProfile.serviceBrand) }
    var address by remember { mutableStateOf(initialProfile.address) }
    var legalStatus by remember { mutableStateOf(initialProfile.legalStatus) }
    var fullName by remember { mutableStateOf(initialProfile.fullName) }
    var shortName by remember { mutableStateOf(initialProfile.shortName) }
    var phone by remember { mutableStateOf(initialProfile.phone) }

    val isValid = serviceBrand.isNotBlank() && fullName.isNotBlank() && phone.isNotBlank()

    AlertDialog(
        onDismissRequest = { if (!isFirstSetup) onDismiss() },
        title = {
            Column {
                Text(
                    if (isFirstSetup) "Добро пожаловать! Настройка СЦ" else "Реквизиты сервиса и мастера",
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Эти данные будут автоматически подставляться в Акты приёма и выполненных работ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = serviceBrand,
                    onValueChange = { serviceBrand = it },
                    label = { Text("Название сервиса *") },
                    placeholder = { Text("Напр.: 39kWt — ремонт АКБ") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Адрес мастерской") },
                    placeholder = { Text("Город, улица, дом / офис") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = legalStatus,
                    onValueChange = { legalStatus = it },
                    label = { Text("Форма и ИНН (для графы Исполнитель)") },
                    placeholder = { Text("Напр.: Самозанятый, ИНН 123456789012") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("ФИО мастера полностью *") },
                    placeholder = { Text("Иванов Иван Иванович") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shortName,
                    onValueChange = { shortName = it },
                    label = { Text("ФИО кратко (для подписи)") },
                    placeholder = { Text("Иванов И. И.") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Телефон / Мессенджер *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = {
                    val finalShort = shortName.trim().ifBlank { fullName.trim() }
                    onSave(
                        MasterProfile(
                            serviceBrand = serviceBrand.trim(),
                            address = address.trim(),
                            legalStatus = legalStatus.trim().ifBlank { "Индивидуальный мастер" },
                            fullName = fullName.trim(),
                            shortName = finalShort,
                            phone = phone.trim()
                        )
                    )
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            if (!isFirstSetup) {
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        }
    )
}
