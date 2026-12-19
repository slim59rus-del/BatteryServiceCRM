package com.example.batterycrm.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WarehouseDao {
    @Query("SELECT * FROM warehouse_nodes ORDER BY name ASC")
    fun getAllNodes(): Flow<List<WarehouseNodeEntity>>

    @Query("SELECT * FROM spare_parts ORDER BY name ASC")
    fun getAllParts(): Flow<List<SparePartEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNode(node: WarehouseNodeEntity): Long

    @Update
    suspend fun updateNode(node: WarehouseNodeEntity)

    @Delete
    suspend fun deleteNode(node: WarehouseNodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPart(part: SparePartEntity): Long

    @Update
    suspend fun updatePart(part: SparePartEntity)

    @Delete
    suspend fun deletePart(part: SparePartEntity)
}
