package com.example.batterycrm.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "part_categories")
data class PartCategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String
)

@Entity(tableName = "part_subcategories")
data class PartSubcategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val categoryId: Long,
    val name: String
)

@Entity(tableName = "spare_parts")
data class SparePartEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val subcategoryId: Long,
    val name: String,
    val quantity: Int = 0,
    val price: Int = 0
)
