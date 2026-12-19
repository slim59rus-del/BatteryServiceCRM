package com.example.batterycrm.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "warehouse_nodes")
data class WarehouseNodeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val parentId: Long? = null,
    val level: Int = 1,
    val name: String
)

@Entity(tableName = "spare_parts")
data class SparePartEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val nodeId: Long,
    val name: String,
    val quantity: Int = 0,
    val price: Int = 0
)
