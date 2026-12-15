package com.example.batterycrm.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RepairOrderDao {
    @Query("SELECT * FROM repair_orders ORDER BY acceptedDate DESC")
    fun getAllOrders(): Flow<List<RepairOrderEntity>>

    @Query("SELECT * FROM repair_orders WHERE factorySerialNumber = :code OR intakeStickerCode = :code OR warrantySealCode = :code LIMIT 1")
    suspend fun findBySerialOrSticker(code: String): RepairOrderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: RepairOrderEntity): Long

    @Update
    suspend fun updateOrder(order: RepairOrderEntity)

    @Delete
    suspend fun deleteOrder(order: RepairOrderEntity)
}
