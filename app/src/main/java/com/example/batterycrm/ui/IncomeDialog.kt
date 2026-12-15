package com.example.batterycrm.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.batterycrm.data.OrderStatus
import com.example.batterycrm.data.RepairOrderEntity
import java.util.Calendar
import java.util.Locale

@Composable
fun IncomeStatsDialog(
    orders: List<RepairOrderEntity>,
    onDismiss: () -> Unit
) {
    val issuedOrders = orders.filter { it.status == OrderStatus.ISSUED && it.totalPrice > 0 }

    val now = Calendar.getInstance()
    val startOfWeek = (now.clone() as Calendar).apply {
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
    }.timeInMillis

    val startOfMonth = (now.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
    }.timeInMillis

    val startOfYear = (now.clone() as Calendar).apply {
        set(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
    }.timeInMillis

    val weekOrders = issuedOrders.filter { (it.issuedDate ?: it.acceptedDate) >= startOfWeek }
    val monthOrders = issuedOrders.filter { (it.issuedDate ?: it.acceptedDate) >= startOfMonth }
    val yearOrders = issuedOrders.filter { (it.issuedDate ?: it.acceptedDate) >= startOfYear }

    fun fmt(sum: Int): String = String.format(Locale("ru"), "%,d ₽", sum).replace(',', ' ')

    @Composable
    fun PeriodCard(title: String, list: List<RepairOrderEntity>) {
        val total = list.sumOf { it.totalPrice }
        val cash = list.filter { it.paymentMethod == "Наличные" }.sumOf { it.totalPrice }
        val cardList = list.filter { it.paymentMethod == "Карта" }
        val cardTotal = cardList.sumOf { it.totalPrice }
        val byBank = cardList.groupBy { it.paymentBank?.ifBlank { "Без банка" } ?: "Без банка" }
            .mapValues { entry -> entry.value.sumOf { it.totalPrice } }

        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(title, fontWeight = FontWeight.Bold)
                    Text(fmt(total), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Text("Заказов выдано: ${list.size}", style = MaterialTheme.typography.bodySmall)
                Text("• Наличными: ${fmt(cash)}", style = MaterialTheme.typography.bodySmall)
                Text("• На карту: ${fmt(cardTotal)}", style = MaterialTheme.typography.bodySmall)
                byBank.forEach { (bank, sum) ->
                    Text("    — $bank: ${fmt(sum)}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Доход мастерской") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PeriodCard("За текущую неделю", weekOrders)
                PeriodCard("За текущий месяц", monthOrders)
                PeriodCard("За текущий год", yearOrders)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}
