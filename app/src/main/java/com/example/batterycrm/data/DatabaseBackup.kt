package com.example.batterycrm.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DatabaseBackup {
    private fun prepareDbFile(context: Context, db: AppDatabase): File? {
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
        val dbFile = context.getDatabasePath("battery_crm_db")
        if (!dbFile.exists()) {
            Toast.makeText(context, "База данных ещё пуста", Toast.LENGTH_SHORT).show()
            return null
        }
        return dbFile
    }

    fun saveToPhoneDownloads(context: Context, db: AppDatabase) {
        try {
            val dbFile = prepareDbFile(context, db) ?: return
            val stamp = SimpleDateFormat("ddMMyyyy_HHmm", Locale.getDefault()).format(Date())
            val fileName = "39kWt_CRM_Backup_$stamp.db"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/39kWt_CRM")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(dbFile).use { input -> input.copyTo(out) }
                    }
                    Toast.makeText(context, "Сохранено в Загрузки/39kWt_CRM/$fileName", Toast.LENGTH_LONG).show()
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "39kWt_CRM").apply { mkdirs() }
                val dest = File(dir, fileName)
                FileInputStream(dbFile).use { input -> FileOutputStream(dest).use { out -> input.copyTo(out) } }
                Toast.makeText(context, "Сохранено: ${dest.absolutePath}", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка сохранения: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun exportAndShareBackup(context: Context, db: AppDatabase) {
        try {
            val dbFile = prepareDbFile(context, db) ?: return
            val stamp = SimpleDateFormat("ddMMyyyy_HHmm", Locale.getDefault()).format(Date())
            val backupDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val backupFile = File(backupDir, "39kWt_CRM_Backup_$stamp.db")
            FileInputStream(dbFile).use { input -> FileOutputStream(backupFile).use { output -> input.copyTo(output) } }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", backupFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Резервная копия 39kWt CRM ($stamp)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Отправить копию базы").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка отправки: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun importBackup(context: Context, db: AppDatabase, uri: Uri, onRestored: () -> Unit) {
        try {
            db.close()
            val dbFile = context.getDatabasePath("battery_crm_db")
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dbFile).use { output -> input.copyTo(output) }
            }
            Toast.makeText(context, "База восстановлена! Откройте приложение заново.", Toast.LENGTH_LONG).show()
            onRestored()
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка восстановления: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
