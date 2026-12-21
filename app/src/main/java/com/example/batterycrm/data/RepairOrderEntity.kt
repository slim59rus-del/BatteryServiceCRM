package com.example.batterycrm.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class OrderStatus(val title: String) {
    ACCEPTED("Принят"),
    APPROVED("Согласован"),
    IN_PROGRESS("В работе"),
    REPAIRED("Отремонтирован"),
    READY("Готов к выдаче"),
    ISSUED("Выдан");

    fun nextStatus(): OrderStatus? {
        val all = entries
        val idx = ordinal
        return if (idx + 1 < all.size) all[idx + 1] else null
    }

    fun canTransitionTo(target: OrderStatus): Boolean {
        return target == nextStatus()
    }
}

data class StatusLogEntry(
    val statusName: String,
    val statusTitle: String,
    val timestamp: Long,
    val note: String = ""
) {
    fun formattedTime(): String {
        val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru"))
        return sdf.format(Date(timestamp))
    }
}

@Entity(tableName = "repair_orders")
data class RepairOrderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val folderId: Long = 0L,
    val clientName: String,
    val clientPhone: String,
    val acceptedDate: Long = System.currentTimeMillis(),
    val deadlineDate: Long = System.currentTimeMillis() + 14L * 24 * 60 * 60 * 1000,
    val issuedDate: Long? = null,
    val deviceType: String,
    val deviceModel: String,
    val factorySerialNumber: String? = null,
    val intakeStickerCode: String? = null,
    val extraSerialsText: String = "",
    val warrantySealCode: String? = null,
    val clientDefectDescription: String = "",
    val visualConditionNotes: String = "",
    val accessoriesNotes: String = "",
    val videoFileName: String? = null,
    val inputVoltage: Float? = null,
    val hasMoistureTraces: Boolean = false,
    val wasOpenedBefore: Boolean = false,
    val isBatterySwollen: Boolean = false,
    val clientSignaturePath: String? = null,
    val workPerformed: String = "",
    val partsUsedSummary: String = "",
    val totalPrice: Int = 0,
    val warrantyWorkDays: Int = 30,
    val warrantyPartsDays: Int = 30,
    val paymentMethod: String? = null,
    val paymentBank: String? = null,
    val status: OrderStatus = OrderStatus.ACCEPTED,
    val statusHistoryJson: String = ""
) {
    fun getStatusLogs(): List<StatusLogEntry> {
        val result = mutableListOf<StatusLogEntry>()
        if (statusHistoryJson.isNotBlank()) {
            try {
                val arr = JSONArray(statusHistoryJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    result.add(
                        StatusLogEntry(
                            statusName = obj.optString("statusName", ""),
                            statusTitle = obj.optString("statusTitle", ""),
                            timestamp = obj.optLong("timestamp", acceptedDate),
                            note = obj.optString("note", "")
                        )
                    )
                }
            } catch (_: Exception) { }
        }
        if (result.isEmpty()) {
            result.add(
                StatusLogEntry(
                    statusName = OrderStatus.ACCEPTED.name,
                    statusTitle = OrderStatus.ACCEPTED.title,
                    timestamp = acceptedDate,
                    note = "Приёмка оборудования"
                )
            )
            if (status != OrderStatus.ACCEPTED) {
                result.add(
                    StatusLogEntry(
                        statusName = status.name,
                        statusTitle = status.title,
                        timestamp = issuedDate ?: System.currentTimeMillis(),
                        note = ""
                    )
                )
            }
        }
        return result
    }

    fun appendStatusLog(
        newStatus: OrderStatus,
        note: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val currentLogs = getStatusLogs().toMutableList()
        currentLogs.add(
            StatusLogEntry(
                statusName = newStatus.name,
                statusTitle = newStatus.title,
                timestamp = timestamp,
                note = note
            )
        )
        val arr = JSONArray()
        currentLogs.forEach { entry ->
            arr.put(JSONObject().apply {
                put("statusName", entry.statusName)
                put("statusTitle", entry.statusTitle)
                put("timestamp", entry.timestamp)
                put("note", entry.note)
            })
        }
        return arr.toString()
    }
}
