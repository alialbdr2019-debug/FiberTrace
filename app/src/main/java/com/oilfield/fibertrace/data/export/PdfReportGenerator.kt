package com.oilfield.fibertrace.data.export

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.oilfield.fibertrace.data.db.FaultReportEntity
import com.oilfield.fibertrace.domain.GeoMath
import com.oilfield.fibertrace.domain.LatLng
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Generates clean, printable A4 Arabic RTL maintenance reports using native Android PdfDocument.
 */
object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = (PAGE_WIDTH - 72).toInt()

    fun generateFaultReportPdf(context: Context, fault: FaultReportEntity): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTicket = fault.ticketNumber.ifBlank { "fault_${fault.id}" }
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(exportDir, "FiberTrace_Report_$safeTicket.pdf")

        val doc = PdfDocument()
        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        var y: Float

        val headerBg = Paint().apply { color = Color.parseColor("#0F2537") }
        val accentPaint = Paint().apply { color = Color.parseColor("#E67E22") }
        val cardBg = Paint().apply {
            color = Color.parseColor("#F4F6F8")
            style = Paint.Style.FILL
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#D0D7DE")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        // Top banner
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 96f, headerBg)
        canvas.drawRect(0f, 96f, PAGE_WIDTH.toFloat(), 102f, accentPaint)

        drawRtlText(canvas, "تقرير صيانة وعطل كابل ضوئي", MARGIN, 20f, 18f, Color.WHITE, bold = true)
        drawRtlText(canvas, "مسار الألياف — شعبة الاتصالات في المواقع النفطية", MARGIN, 50f, 11f, Color.parseColor("#CBD5E1"))
        val ticketLabel = "رقم البلاغ: ${fault.ticketNumber.ifBlank { "#${fault.id}" }}  |  تاريخ التقرير: ${ExportFormatters.formatTimestamp(System.currentTimeMillis())}"
        drawRtlText(canvas, ticketLabel, MARGIN, 70f, 10f, Color.parseColor("#F5B041"))

        y = 122f

        // Title and status bar
        y += drawRtlText(canvas, fault.title, MARGIN, y, 16f, Color.parseColor("#0F2537"), bold = true) + 8f
        val statusLine = "الحالة: ${fault.statusEnum.labelAr}    •    الأهمية: ${fault.severityEnum.labelAr}    •    السبب: ${fault.causeEnum.labelAr}"
        y += drawRtlText(canvas, statusLine, MARGIN, y, 11f, Color.parseColor("#D32F2F"), bold = true) + 16f

        // Key details box
        val rows = listOf(
            "المسار / الكابل" to fault.routeNameSnapshot.ifBlank { "غير مرتبط بمسار" },
            "قراءة جهاز OTDR" to (fault.otdrDistanceMeters?.let {
                "${GeoMath.formatDistanceAr(it)} ${if (fault.measuredFromEnd) "(من النهاية)" else "(من البداية)"}"
            } ?: "غير مسجلة"),
            "إحداثيات الموقع (GPS)" to (if (fault.latitude != null && fault.longitude != null) {
                GeoMath.formatLatLng(LatLng(fault.latitude, fault.longitude))
            } else "غير محددة"),
            "أقرب معلم / مفصل" to fault.landmarkHint.ifBlank { "—" },
            "الشعيرات المتأثرة" to fault.affectedCores.ifBlank { "—" },
            "فقد الإشارة (قبل / بعد)" to formatLossDelta(fault.lossBeforeDb, fault.lossAfterDb),
            "الفني المسؤول" to fault.technicianName.ifBlank { "—" },
            "وقت البلاغ" to ExportFormatters.formatTimestamp(fault.reportedAt),
            "وقت الإغلاق" to (fault.resolvedAt?.let { ExportFormatters.formatTimestamp(it) } ?: "قيد المتابعة"),
            "إجمالي مدة التوقف" to ExportFormatters.formatDowntimeAr(fault.reportedAt, fault.resolvedAt)
        )

        val rowHeight = 25f
        val boxHeight = rows.size * rowHeight + 16f
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxHeight), 8f, 8f, cardBg)
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxHeight), 8f, 8f, borderPaint)

        var ry = y + 8f
        for ((idx, pair) in rows.withIndex()) {
            val (label, value) = pair
            // Right column: label, Left column: value
            drawRtlText(canvas, label, PAGE_WIDTH - MARGIN - 165f, ry + 3f, 10f, Color.parseColor("#475569"), bold = true, width = 155)
            drawRtlText(canvas, value, MARGIN + 10f, ry + 3f, 10.5f, Color.parseColor("#0F172A"), bold = false, width = CONTENT_WIDTH - 185)
            if (idx < rows.lastIndex) {
                canvas.drawLine(MARGIN + 10f, ry + rowHeight - 2f, PAGE_WIDTH - MARGIN - 10f, ry + rowHeight - 2f, borderPaint)
            }
            ry += rowHeight
        }
        y += boxHeight + 18f

        // Description section
        if (fault.description.isNotBlank()) {
            y += drawRtlText(canvas, "وصف العطل والملاحظات الميدانية", MARGIN, y, 12f, Color.parseColor("#0F2537"), bold = true) + 6f
            y += drawRtlText(canvas, fault.description, MARGIN, y, 10.5f, Color.parseColor("#1E293B")) + 14f
        }

        // Repair action section
        if (fault.repairAction.isNotBlank()) {
            y += drawRtlText(canvas, "إجراءات الإصلاح واللحام", MARGIN, y, 12f, Color.parseColor("#0F2537"), bold = true) + 6f
            y += drawRtlText(canvas, fault.repairAction, MARGIN, y, 10.5f, Color.parseColor("#1E293B")) + 14f
        }

        // Photo attachments
        val photos = fault.photoPathList.map { File(it) }.filter { it.exists() }
        if (photos.isNotEmpty()) {
            if (y > PAGE_HEIGHT - 220f) {
                drawFooter(canvas, pageNumber)
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = MARGIN
            }
            y += drawRtlText(canvas, "الصور المرفقة (${photos.size})", MARGIN, y, 12f, Color.parseColor("#0F2537"), bold = true) + 10f
            val thumbW = (CONTENT_WIDTH - 16) / 2
            val thumbH = 165
            photos.forEachIndexed { idx, file ->
                val col = idx % 2
                if (col == 0 && idx > 0) y += thumbH + 14f
                if (y + thumbH > PAGE_HEIGHT - 56f) {
                    drawFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = MARGIN
                }
                val bmp = decodeSampledBitmap(file.absolutePath, thumbW * 2, thumbH * 2)
                if (bmp != null) {
                    val left = if (col == 0) PAGE_WIDTH - MARGIN - thumbW else MARGIN
                    val dst = RectF(left, y, left + thumbW, y + thumbH)
                    canvas.drawBitmap(bmp, null, dst, null)
                    canvas.drawRect(dst, borderPaint)
                    bmp.recycle()
                }
            }
        }

        drawFooter(canvas, pageNumber)
        doc.finishPage(page)

        FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
        doc.close()
        return outFile
    }

    private fun formatLossDelta(before: Double?, after: Double?): String {
        val b = before?.let { String.format(Locale.US, "%.2f dB", it) } ?: "—"
        val a = after?.let { String.format(Locale.US, "%.2f dB", it) } ?: "—"
        return if (before != null && after != null) {
            val delta = after - before
            "$b  ←  $a  (الفرق: ${String.format(Locale.US, "%+.2f dB", delta)})"
        } else {
            "قبل: $b  |  بعد: $a"
        }
    }

    private fun drawRtlText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false,
        width: Int = CONTENT_WIDTH
    ): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = sizeSp
            this.typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
        }
        val safeText = "\u200F$text"
        val layout = StaticLayout.Builder
            .obtain(safeText, 0, safeText.length, paint, width.coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(true)
            .setLineSpacing(2f, 1.1f)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int) {
        val paint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }
        canvas.drawLine(MARGIN, PAGE_HEIGHT - 38f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 38f, paint)
        drawRtlText(
            canvas,
            "تم إنشاء التقرير بواسطة تطبيق مسار الألياف (FiberTrace)  —  صفحة $pageNumber",
            MARGIN,
            PAGE_HEIGHT - 32f,
            9f,
            Color.parseColor("#64748B")
        )
    }

    private fun decodeSampledBitmap(path: String, reqW: Int, reqH: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            var sample = 1
            while (opts.outHeight / sample > reqH || opts.outWidth / sample > reqW) {
                sample *= 2
            }
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: Exception) {
            null
        }
    }
}
