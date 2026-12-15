package com.example.batterycrm.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class OrderStatus(val title: String) {
    ACCEPTED("Принят"),
    DIAGNOSTICS("Диагностика"),
    APPROVAL("Согласование"),
    IN_PROGRESS("В работе"),
    READY("Готов"),
    ISSUED("Выдан")
}

@Entity(tableName = "repair_orders")
data class RepairOrderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val clientName: String,
    val clientPhone: String,
    val acceptedDate: Long = System.currentTimeMillis(),
    val deadlineDate: Long = System.currentTimeMillis() + 14L * 24 * 60 * 60 * 1000,
    val issuedDate: Long? = null,
    val deviceType: String,
    val deviceModel: String,
    val factorySerialNumber: String? = null,
    val intakeStickerCode: String? = null,
    val warrantySealCode: String? = null,
    val clientDefectDescription: String = "",
    val visualConditionNotes: String = "",
    val hasCharger: Boolean = false,
    val inputVoltage: Float? = null,
    val hasMoistureTraces: Boolean = false,
    val wasOpenedBefore: Boolean = false,
    val isBatterySwollen: Boolean = false,
    val intakePhotoPaths: String = "",
    val clientSignaturePath: String? = null,
    val masterTechNotes: String = "",
    val workPerformed: String = "",
    val totalPrice: Int = 0,
    val warrantyWorkDays: Int = 30,
    val warrantyPartsDays: Int = 30,
    val status: OrderStatus = OrderStatus.ACCEPTED
)
