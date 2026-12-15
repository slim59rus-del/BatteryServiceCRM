package com.example.batterycrm.pdf

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.batterycrm.data.RepairOrderEntity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MasterProfile(
    val fullName: String = "Сазыкин Анатолий Викторович",
    val shortName: String = "Сазыкин А. В.",
    val inn: String = "594808448289",
    val phone: String = "+79114645129"
)

class PdfDocumentGenerator(private val context: Context) {

    private val dateRuFormat = SimpleDateFormat("«dd» MMMM yyyy г.", Locale("ru"))

    private val docTitlePaint = Paint().apply {
        color = Color.BLACK
        textSize = 15f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val docSubTitlePaint = Paint().apply {
        color = Color.DKGRAY
        textSize = 10f
        textAlign = Paint.Align.CENTER
    }

    private val sectionHeaderPaint = Paint().apply {
        color = Color.BLACK
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val fieldLabelPaint = Paint().apply {
        color = Color.GRAY
        textSize = 8f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val fieldValuePaint = Paint().apply {
        color = Color.BLACK
        textSize = 9.5f
    }

    private val boldValuePaint = Paint().apply {
        color = Color.BLACK
        textSize = 9.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val legalTextPaint = Paint().apply {
        color = Color.DKGRAY
        textSize = 8.2f
    }

    private val thickLinePaint = Paint().apply {
        color = Color.BLACK
        strokeWidth = 1.2f
    }

    private val thinLinePaint = Paint().apply {
        color = Color.LTGRAY
        strokeWidth = 0.7f
    }

    private val tableBorderPaint = Paint().apply {
        color = Color.GRAY
        strokeWidth = 0.7f
        style = Paint.Style.STROKE
    }

    private val tableHeaderBgPaint = Paint().apply {
        color = Color.rgb(245, 245, 245)
        style = Paint.Style.FILL
    }

    fun generateIntakeActPdf(order: RepairOrderEntity, master: MasterProfile = MasterProfile()): File {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val left = 40f
        val right = 555f
        val midCol = 305f
        var y = 45f

        canvas.drawText("АКТ ПРИЁМА-ПЕРЕДАЧИ ОБОРУДОВАНИЯ В РЕМОНТ", 297.5f, y, docTitlePaint)
        y += 16f
        canvas.drawText("к заказу № ${order.id} от ${dateRuFormat.format(Date(order.acceptedDate))}", 297.5f, y, docSubTitlePaint)
        y += 24f

        y = drawCommonHeaderParties(canvas, left, right, midCol, y, order, master)
        y = drawCommonDeviceBlock(canvas, left, right, midCol, y, order, isIntake = true)

        canvas.drawText("СОСТОЯНИЕ И КОМПЛЕКТНОСТЬ ПРИ ПРИЁМЕ", left, y, sectionHeaderPaint)
        y += 6f
        canvas.drawLine(left, y, right, y, thickLinePaint)
        y += 10f

        val batteryDiagnostics = buildString {
            order.inputVoltage?.let { append("Напряжение на входе: $it В. ") }
            val flags = mutableListOf<String>()
            if (order.hasMoistureTraces) flags.add("СЛЕДЫ ВЛАГИ / КОРРОЗИИ")
            if (order.wasOpenedBefore) flags.add("СЛЕДЫ ВСКРЫТИЯ ДО СЦ")
            if (order.isBatterySwollen) flags.add("ВЗДУТИЕ / ДЕФОРМАЦИЯ АКБ")
            if (flags.isNotEmpty()) append(flags.joinToString(", "))
            else if (order.inputVoltage == null) append("Внешних повреждений АКБ не выявлено (без разборки)")
        }

        val visualNotes = buildString {
            append(order.visualConditionNotes.ifBlank { "Эксплуатационные потёртости, царапины" })
            if (!order.videoFileName.isNullOrBlank()) {
                append(" (Видео: ${order.videoFileName})")
            }
        }

        val intakeRows = listOf(
            "1" to ("Заявленный дефект (со слов заказчика)" to order.clientDefectDescription.ifBlank { "Не указан" }),
            "2" to ("Внешнее состояние корпуса / пломбы" to visualNotes),
            "3" to ("Состояние АКБ и силовой части" to batteryDiagnostics),
            "4" to ("Комплектность при сдаче" to if (order.hasCharger) "Устройство + зарядное устройство (ЗУ)" else "Только устройство (без ЗУ)")
        )

        val col1 = left
        val col2 = left + 28f
        val col3 = left + 235f
        val rowH = 26f

        canvas.drawRect(col1, y, right, y + 22f, tableHeaderBgPaint)
        canvas.drawRect(col1, y, right, y + 22f, tableBorderPaint)
        canvas.drawLine(col2, y, col2, y + 22f, tableBorderPaint)
        canvas.drawLine(col3, y, col3, y + 22f, tableBorderPaint)
        canvas.drawText("№", col1 + 9f, y + 14f, boldValuePaint)
        canvas.drawText("Параметр приёмки", col2 + 8f, y + 14f, boldValuePaint)
        canvas.drawText("Зафиксированное значение", col3 + 8f, y + 14f, boldValuePaint)
        y += 22f

        for ((num, pair) in intakeRows) {
            canvas.drawRect(col1, y, right, y + rowH, tableBorderPaint)
            canvas.drawLine(col2, y, col2, y + rowH, tableBorderPaint)
            canvas.drawLine(col3, y, col3, y + rowH, tableBorderPaint)
            canvas.drawText(num, col1 + 10f, y + 16f, fieldValuePaint)
            canvas.drawText(pair.first, col2 + 8f, y + 16f, fieldValuePaint)
            canvas.drawText(trimText(pair.second, 48), col3 + 8f, y + 16f, fieldValuePaint)
            y += rowH
        }
        y += 20f

        canvas.drawText("УСЛОВИЯ ПРОВЕДЕНИЯ ДИАГНОСТИКИ И РЕМОНТА", left, y, sectionHeaderPaint)
        y += 6f
        canvas.drawLine(left, y, right, y, thickLinePaint)
        y += 14f

        canvas.drawText("ОРИЕНТИРОВОЧНЫЙ СРОК РЕМОНТА", left, y, fieldLabelPaint)
        canvas.drawText("СТОИМОСТЬ ХРАНЕНИЯ ПОСЛЕ УВЕДОМЛЕНИЯ", midCol, y, fieldLabelPaint)
        y += 12f
        canvas.drawText("До ${dateRuFormat.format(Date(order.deadlineDate))} (не более 45 суток)", left, y, fieldValuePaint)
        canvas.drawText("14 суток бесплатно, далее 50 ₽ / сутки", midCol, y, fieldValuePaint)
        y += 8f
        canvas.drawLine(left, y, right, y, thinLinePaint)
        y += 14f

        val intakeRules = listOf(
            "1. Оборудование принято без разборки и предварительной проверки скрытых внутренних неисправностей.",
            "2. В соответствии со ст. 35 Закона РФ «О защите прав потребителей» Заказчик предупреждён, что при наличии следов",
            "   влаги, глубокого разряда или механических повреждений АКБ возможен отказ платы BMS или элементов при диагностике.",
            "3. Окончательная стоимость и перечень работ согласовываются с Заказчиком после проведения диагностики.",
            "4. Выдача оборудования производится при предъявлении настоящего Акта или по подтверждению номера телефона Заказчика."
        )
        for (rule in intakeRules) {
            canvas.drawText(rule, left, y, legalTextPaint)
            y += 12f
        }
        y += 16f

        canvas.drawText("ПЕРЕДАЧА ОБОРУДОВАНИЯ", left, y, sectionHeaderPaint)
        y += 6f
        canvas.drawLine(left, y, right, y, thickLinePaint)
        y += 14f
        canvas.drawText("С указанными неисправностями, комплектацией и условиями проведения ремонта Заказчик ознакомлен и согласен.", left, y, legalTextPaint)
        y += 32f

        drawBottomSignatures(canvas, left, midCol, y, "ЗАКАЗЧИК СДАЛ (ПОДПИСЬ / ФИО)", "ИСПОЛНИТЕЛЬ ПРИНЯЛ (ПОДПИСЬ / ФИО)", order.clientName, master.shortName)

        val file = File(context.cacheDir, "Akt_Priema_${order.id}.pdf")
        pdfDocument.writeTo(FileOutputStream(file))
        pdfDocument.close()
        return file
    }

    private fun trimText(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

    private fun formatMoney(amount: Int): String =
        String.format(Locale("ru"), "%,d", amount).replace(',', ' ')

    fun printPdfFile(pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output -> input.copyTo(output) }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }
}
