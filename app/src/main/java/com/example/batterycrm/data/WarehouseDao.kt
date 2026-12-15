package com.example.batterycrm.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WarehouseDao {
    @Query("SELECT * FROM part_categories ORDER BY name ASC")
    fun getAllCategories(): Flow<List<PartCategoryEntity>>

    @Query("SELECT * FROM part_subcategories ORDER BY name ASC")
    fun getAllSubcategories(): Flow<List<PartSubcategoryEntity>>

    @Query("SELECT * FROM spare_parts ORDER BY name ASC")
    fun getAllParts(): Flow<List<SparePartEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: PartCategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubcategory(subcategory: PartSubcategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPart(part: SparePartEntity): Long

    @Update
    suspend fun updatePart(part: SparePartEntity)

    @Delete
    suspend fun deletePart(part: SparePartEntity)

    @Query("DELETE FROM spare_parts WHERE subcategoryId = :subId")
    suspend fun deletePartsBySubcategory(subId: Long)

    @Delete
    suspend fun deleteSubcategory(subcategory: PartSubcategoryEntity)

    @Query("DELETE FROM part_subcategories WHERE categoryId = :catId")
    suspend fun deleteSubcategoriesByCategory(catId: Long)

    @Delete
    suspend fun deleteCategory(category: PartCategoryEntity)
}
