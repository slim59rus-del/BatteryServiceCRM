package com.example.batterycrm.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RepairOrderDao {
    @Query("SELECT * FROM repair_orders ORDER BY acceptedDate DESC")
    fun getAllOrders(): Flow<List<RepairOrderEntity>>

    @Query("SELECT * FROM repair_orders WHERE folderId = :folderId ORDER BY acceptedDate DESC")
    fun getOrdersByFolder(folderId: Long): Flow<List<RepairOrderEntity>>

    @Query("""
        SELECT * FROM repair_orders 
        WHERE folderId = :folderId
          AND ((acceptedDate BETWEEN :fromMillis AND :toMillis)
               OR (issuedDate IS NOT NULL AND issuedDate BETWEEN :fromMillis AND :toMillis))
        ORDER BY acceptedDate ASC
    """)
    suspend fun getOrdersByFolderAndPeriod(
        folderId: Long,
        fromMillis: Long,
        toMillis: Long
    ): List<RepairOrderEntity>

    @Query("""
        SELECT * FROM repair_orders 
        WHERE (acceptedDate BETWEEN :fromMillis AND :toMillis)
           OR (issuedDate IS NOT NULL AND issuedDate BETWEEN :fromMillis AND :toMillis)
        ORDER BY acceptedDate ASC
    """)
    suspend fun getAllOrdersByPeriod(
        fromMillis: Long,
        toMillis: Long
    ): List<RepairOrderEntity>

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

    @Query("UPDATE repair_orders SET folderId = 0 WHERE folderId = :folderId")
    suspend fun moveOrdersToDefaultFolder(folderId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: RepairOrderEntity): Long

    @Update
    suspend fun updateOrder(order: RepairOrderEntity)

    @Delete
    suspend fun deleteOrder(order: RepairOrderEntity)
}
