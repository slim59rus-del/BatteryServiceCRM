package com.example.batterycrm.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        RepairOrderEntity::class,
        PartCategoryEntity::class,
        PartSubcategoryEntity::class,
        SparePartEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun orderDao(): RepairOrderDao
    abstract fun warehouseDao(): WarehouseDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "battery_crm_db"
                )
                    .fallbackToDestructiveMigration()
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            INSTANCE?.let { database ->
                                CoroutineScope(Dispatchers.IO).launch {
                                    val wDao = database.warehouseDao()
                                    val catHall = wDao.insertCategory(PartCategoryEntity(name = "Датчики Холла"))
                                    val subHallStd = wDao.insertSubcategory(PartSubcategoryEntity(categoryId = catHall, name = "Линейные / Мотор-колесо"))
                                    wDao.insertPart(SparePartEntity(subcategoryId = subHallStd, name = "49E", quantity = 10, price = 150))

                                    val catBat = wDao.insertCategory(PartCategoryEntity(name = "Аккумуляторы"))
                                    val sub18650 = wDao.insertSubcategory(PartSubcategoryEntity(categoryId = catBat, name = "18650"))
                                    val sub21700 = wDao.insertSubcategory(PartSubcategoryEntity(categoryId = catBat, name = "21700"))
                                    wDao.insertPart(SparePartEntity(subcategoryId = sub18650, name = "DMEGC 26E (2600 mAh)", quantity = 20, price = 160))
                                    wDao.insertPart(SparePartEntity(subcategoryId = sub21700, name = "EVE 50E (5000 mAh)", quantity = 15, price = 290))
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
