package com.example.batterycrm.pdf

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.batterycrm.data.RepairOrderEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LabelPrinterHelper {

    fun generateAndShareIntakeLabel(context: Context, order: RepairOrderEntity) {
        try {
            // Размер под рулон 57x25 мм при 203 dpi (~384 x 168 пикселей)
            val width = 384
            val height = 168
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            val borderPaint = Paint().apply {
                color = Color.BLACK
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 23f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 19f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 18f
            }

            canvas.drawRect(3f, 3f, width - 3f, height - 3f, borderPaint)

            val dateStr = SimpleDateFormat("dd.MM.yyyy", Locale("ru")).format(Date(order.acceptedDate))
            canvas.drawText("Заказ №${order.id}  |  $dateStr", 12f, 30f, headerPaint)
            canvas.drawLine(6f, 38f, width - 6f, 38f, borderPaint)

            val clientLine = trim(order.clientName, 26)
            val phoneLine = order.clientPhone.ifBlank { "Без телефона" }
            val snValue = order.factorySerialNumber?.takeIf { it.isNotBlank() }
                ?: order.intakeStickerCode?.takeIf { it.isNotBlank() }
                ?: "б/н"
            val snLine = "S/N: ${trim(snValue, 24)}"

            canvas.drawText(clientLine, 12f, 68f, textPaint)
            canvas.drawText("Тел: $phoneLine", 12f, 100f, subPaint)
            canvas.drawText(snLine, 12f, 132f, textPaint)

            val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val file = File(dir, "Label_${order.id}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Этикетка №${order.id}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, "Печать этикетки 57×25 мм (Funprint)")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка создания этикетки: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun trim(text: String, max: Int): String {
        return if (text.length <= max) text else text.take(max - 1) + "…"
    }
}
