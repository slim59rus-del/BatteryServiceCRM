package com.example.batterycrm.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        RepairOrderEntity::class,
        WarehouseNodeEntity::class,
        SparePartEntity::class,
        ClientFolderEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun orderDao(): RepairOrderDao
    abstract fun warehouseDao(): WarehouseDao
    abstract fun folderDao(): ClientFolderDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `warehouse_nodes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `parentId` INTEGER, `level` INTEGER NOT NULL, `name` TEXT NOT NULL)")
                db.execSQL("DROP TABLE IF EXISTS `spare_parts`")
                db.execSQL("CREATE TABLE IF NOT EXISTS `spare_parts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nodeId` INTEGER NOT NULL, `name` TEXT NOT NULL, `quantity` INTEGER NOT NULL, `price` INTEGER NOT NULL)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `client_folders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "ALTER TABLE `repair_orders` ADD COLUMN `folderId` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `repair_orders` ADD COLUMN `statusHistoryJson` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "battery_crm_db"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration()
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            INSTANCE?.let { database ->
                                CoroutineScope(Dispatchers.IO).launch {
                                    val wDao = database.warehouseDao()
                                    val hallId = wDao.insertNode(WarehouseNodeEntity(parentId = null, level = 1, name = "Датчики Холла"))
                                    wDao.insertPart(SparePartEntity(nodeId = hallId, name = "49E", quantity = 10, price = 150))

                                    val batId = wDao.insertNode(WarehouseNodeEntity(parentId = null, level = 1, name = "Аккумуляторы"))
                                    val sub18650 = wDao.insertNode(WarehouseNodeEntity(parentId = batId, level = 2, name = "18650"))
                                    val sub21700 = wDao.insertNode(WarehouseNodeEntity(parentId = batId, level = 2, name = "21700"))
                                    wDao.insertPart(SparePartEntity(nodeId = sub18650, name = "DMEGC 26E (2600 mAh)", quantity = 20, price = 160))
                                    wDao.insertPart(SparePartEntity(nodeId = sub21700, name = "EVE 50E (5000 mAh)", quantity = 15, price = 290))
                                }
                            }
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
