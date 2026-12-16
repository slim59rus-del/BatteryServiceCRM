package com.example.batterycrm.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RepairOrderDao {
    @Query("SELECT * FROM repair_orders ORDER BY acceptedDate DESC")
    fun getAllOrders(): Flow<List<RepairOrderEntity>>

    @Query("""
        SELECT * FROM repair_orders 
        WHERE clientName LIKE '%' || :query || '%' 
           OR clientPhone LIKE '%' || :query || '%'
           OR factorySerialNumber LIKE '%' || :query || '%'
           OR intakeStickerCode LIKE '%' || :query || '%'
           OR extraSerialsText LIKE '%' || :query || '%'
           OR warrantySealCode LIKE '%' || :query || '%'
           OR deviceModel LIKE '%' || :query || '%'
        ORDER BY acceptedDate DESC
    """)
    fun searchOrders(query: String): Flow<List<RepairOrderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: RepairOrderEntity): Long

    @Update
    suspend fun updateOrder(order: RepairOrderEntity)

    @Delete
    suspend fun deleteOrder(order: RepairOrderEntity)
}
