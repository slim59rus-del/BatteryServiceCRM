package com.example.batterycrm.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "client_folders")
data class ClientFolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface ClientFolderDao {
    @Query("SELECT * FROM client_folders ORDER BY name ASC")
    fun getAllFolders(): Flow<List<ClientFolderEntity>>

    @Query("SELECT * FROM client_folders WHERE id = :id LIMIT 1")
    suspend fun getFolderById(id: Long): ClientFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: ClientFolderEntity): Long

    @Update
    suspend fun updateFolder(folder: ClientFolderEntity)

    @Delete
    suspend fun deleteFolder(folder: ClientFolderEntity)
}
