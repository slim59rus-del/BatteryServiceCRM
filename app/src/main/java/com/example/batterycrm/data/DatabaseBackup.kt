package com.example.batterycrm.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DatabaseBackup {

    private suspend fun buildJsonBackup(db: AppDatabase): String = withContext(Dispatchers.IO) {
        val foldersArr = JSONArray()
        db.folderDao().getAllFolders().first().forEach { f ->
            foldersArr.put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("createdAt", f.createdAt)
            })
        }

        val arr = JSONArray()
        db.orderDao().getAllOrders().first().forEach { o ->
            arr.put(JSONObject().apply {
                put("folderId", o.folderId)
                put("clientName", o.clientName); put("clientPhone", o.clientPhone)
                put("acceptedDate", o.acceptedDate); put("deadlineDate", o.deadlineDate)
                put("issuedDate", o.issuedDate ?: JSONObject.NULL)
                put("deviceType", o.deviceType); put("deviceModel", o.deviceModel)
                put("factorySerialNumber", o.factorySerialNumber ?: JSONObject.NULL)
                put("intakeStickerCode", o.intakeStickerCode ?: JSONObject.NULL)
                put("extraSerialsText", o.extraSerialsText)
                put("warrantySealCode", o.warrantySealCode ?: JSONObject.NULL)
                put("clientDefectDescription", o.clientDefectDescription)
                put("visualConditionNotes", o.visualConditionNotes)
                put("accessoriesNotes", o.accessoriesNotes)
                put("videoFileName", o.videoFileName ?: JSONObject.NULL)
                put("inputVoltage", o.inputVoltage?.toDouble() ?: JSONObject.NULL)
                put("hasMoistureTraces", o.hasMoistureTraces); put("wasOpenedBefore", o.wasOpenedBefore)
                put("isBatterySwollen", o.isBatterySwollen); put("workPerformed", o.workPerformed)
                put("partsUsedSummary", o.partsUsedSummary); put("totalPrice", o.totalPrice)
                put("warrantyWorkDays", o.warrantyWorkDays); put("warrantyPartsDays", o.warrantyPartsDays)
                put("paymentMethod", o.paymentMethod ?: JSONObject.NULL)
                put("paymentBank", o.paymentBank ?: JSONObject.NULL); put("status", o.status.name)
                put("statusHistoryJson", o.statusHistoryJson)
            })
        }
        JSONObject().apply {
            put("folders", foldersArr)
            put("orders", arr)
        }.toString(2)
    }

    suspend fun saveToPhoneDownloads(context: Context, db: AppDatabase) {
        try {
            val json = buildJsonBackup(db)
            val stamp = SimpleDateFormat("ddMMyyyy_HHmm", Locale.getDefault()).format(Date())
            val fileName = "39kWt_CRM_Backup_$stamp.json"
            withContext(Dispatchers.IO) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/json")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/39kWt_CRM")
                    }
                    context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)?.let { uri ->
                        context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    }
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "39kWt_CRM").apply { mkdirs() }
                    File(dir, fileName).writeText(json, Charsets.UTF_8)
                }
            }
            Toast.makeText(context, "Сохранено в Загрузки/39kWt_CRM/$fileName", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка сохранения: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    suspend fun exportAndShareBackup(context: Context, db: AppDatabase) {
        try {
            val json = buildJsonBackup(db)
            val stamp = SimpleDateFormat("ddMMyyyy_HHmm", Locale.getDefault()).format(Date())
            val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val file = File(dir, "39kWt_CRM_Backup_$stamp.json").apply { writeText(json, Charsets.UTF_8) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"; putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Отправить копию базы").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка отправки: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    suspend fun importBackup(context: Context, db: AppDatabase, uri: Uri) {
        try {
            val temp = File(context.cacheDir, "import_temp.bin")
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { ins -> FileOutputStream(temp).use { ins.copyTo(it) } }
            }
            val header = temp.inputStream().use { val b = ByteArray(16); val n = it.read(b); if (n > 0) String(b, 0, n) else "" }
            val count = withContext(Dispatchers.IO) {
                if (header.startsWith("SQLite format 3")) importSqlite(temp, db) else importJson(temp, db)
            }
            temp.delete()
            Toast.makeText(context, "Восстановлено заказов: $count", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка импорта: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun importJson(file: File, db: AppDatabase): Int {
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val folderIdMap = mutableMapOf<Long, Long>()
        val foldersArr = root.optJSONArray("folders")
        if (foldersArr != null) {
            val existingFolders = db.folderDao().getAllFolders().first()
            for (i in 0 until foldersArr.length()) {
                val f = foldersArr.getJSONObject(i)
                val oldId = f.optLong("id", 0L)
                val name = f.optString("name").trim()
                if (name.isNotBlank()) {
                    val found = existingFolders.find { it.name.equals(name, ignoreCase = true) }
                    val newId = found?.id ?: db.folderDao().insertFolder(
                        ClientFolderEntity(
                            name = name,
                            createdAt = f.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    if (oldId > 0L) folderIdMap[oldId] = newId
                }
            }
        }

        val arr = root.optJSONArray("orders") ?: return 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val rawFolderId = o.optLong("folderId", 0L)
            val mappedFolderId = if (rawFolderId == 0L) 0L else (folderIdMap[rawFolderId] ?: 0L)
            db.orderDao().insertOrder(RepairOrderEntity(
                folderId = mappedFolderId,
                clientName = o.optString("clientName"), clientPhone = o.optString("clientPhone"),
                acceptedDate = o.optLong("acceptedDate", System.currentTimeMillis()),
                deadlineDate = o.optLong("deadlineDate", System.currentTimeMillis()),
                issuedDate = if (o.isNull("issuedDate")) null else o.optLong("issuedDate"),
                deviceType = o.optString("deviceType"), deviceModel = o.optString("deviceModel"),
                factorySerialNumber = if (o.isNull("factorySerialNumber")) null else o.optString("factorySerialNumber"),
                intakeStickerCode = if (o.isNull("intakeStickerCode")) null else o.optString("intakeStickerCode"),
                extraSerialsText = o.optString("extraSerialsText"),
                warrantySealCode = if (o.isNull("warrantySealCode")) null else o.optString("warrantySealCode"),
                clientDefectDescription = o.optString("clientDefectDescription"), visualConditionNotes = o.optString("visualConditionNotes"),
                accessoriesNotes = o.optString("accessoriesNotes"),
                videoFileName = if (o.isNull("videoFileName")) null else o.optString("videoFileName"),
                inputVoltage = if (o.isNull("inputVoltage")) null else o.optDouble("inputVoltage").toFloat(),
                hasMoistureTraces = o.optBoolean("hasMoistureTraces"), wasOpenedBefore = o.optBoolean("wasOpenedBefore"),
                isBatterySwollen = o.optBoolean("isBatterySwollen"), workPerformed = o.optString("workPerformed"),
                partsUsedSummary = o.optString("partsUsedSummary"), totalPrice = o.optInt("totalPrice"),
                warrantyWorkDays = o.optInt("warrantyWorkDays", 30), warrantyPartsDays = o.optInt("warrantyPartsDays", 30),
                paymentMethod = if (o.isNull("paymentMethod")) null else o.optString("paymentMethod"),
                paymentBank = if (o.isNull("paymentBank")) null else o.optString("paymentBank"),
                status = OrderStatus.entries.find { it.name == o.optString("status") } ?: OrderStatus.ACCEPTED,
                statusHistoryJson = o.optString("statusHistoryJson", "")
            ))
        }
        return arr.length()
    }

    private suspend fun importSqlite(file: File, db: AppDatabase): Int {
        var count = 0
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sdb ->
            val hasTable = sdb.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='repair_orders'", null).use { it.moveToFirst() }
            if (!hasTable) {
                throw IllegalStateException("Старый .db файл был выгружен без данных (WAL-кэш). Используйте новый .json бэкап.")
            }
            sdb.rawQuery("SELECT * FROM repair_orders", null).use { c ->
                fun sNull(col: String): String? = c.getColumnIndex(col).let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null }
                fun sVal(col: String): String = sNull(col) ?: ""
                fun iVal(col: String, def: Int = 0): Int = c.getColumnIndex(col).let { if (it >= 0 && !c.isNull(it)) c.getInt(it) else def }
                fun lNull(col: String): Long? = c.getColumnIndex(col).let { if (it >= 0 && !c.isNull(it)) c.getLong(it) else null }
                while (c.moveToNext()) {
                    val vIdx = c.getColumnIndex("inputVoltage")
                    db.orderDao().insertOrder(RepairOrderEntity(
                        folderId = lNull("folderId") ?: 0L,
                        clientName = sVal("clientName"), clientPhone = sVal("clientPhone"),
                        acceptedDate = lNull("acceptedDate") ?: System.currentTimeMillis(), deadlineDate = lNull("deadlineDate") ?: System.currentTimeMillis(),
                        issuedDate = lNull("issuedDate"), deviceType = sVal("deviceType"), deviceModel = sVal("deviceModel"),
                        factorySerialNumber = sNull("factorySerialNumber"), intakeStickerCode = sNull("intakeStickerCode"),
                        extraSerialsText = sVal("extraSerialsText"), warrantySealCode = sNull("warrantySealCode"),
                        clientDefectDescription = sVal("clientDefectDescription"), visualConditionNotes = sVal("visualConditionNotes"),
                        accessoriesNotes = sVal("accessoriesNotes"), videoFileName = sNull("videoFileName"),
                        inputVoltage = if (vIdx >= 0 && !c.isNull(vIdx)) c.getFloat(vIdx) else null,
                        hasMoistureTraces = iVal("hasMoistureTraces") == 1, wasOpenedBefore = iVal("wasOpenedBefore") == 1,
                        isBatterySwollen = iVal("isBatterySwollen") == 1, workPerformed = sVal("workPerformed"),
                        partsUsedSummary = sVal("partsUsedSummary"), totalPrice = iVal("totalPrice"),
                        warrantyWorkDays = iVal("warrantyWorkDays", 30), warrantyPartsDays = iVal("warrantyPartsDays", 30),
                        paymentMethod = sNull("paymentMethod"), paymentBank = sNull("paymentBank"),
                        status = OrderStatus.entries.find { it.name == sVal("status") } ?: OrderStatus.ACCEPTED,
                        statusHistoryJson = sVal("statusHistoryJson")
                    ))
                    count++
                }
            }
        }
        return count
    }
}
