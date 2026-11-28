package com.example.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.model.ScanRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfReportExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val CONTENT_WIDTH = 515

    suspend fun exportAndSharePdf(context: Context, scan: ScanRecord): Result<Intent> =
        withContext(Dispatchers.IO) {
            try {
                val pdfDir = File(context.cacheDir, "reports").apply { mkdirs() }
                val safeName = scan.identifier.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
                val outFile = File(pdfDir, "footprint_${safeName}_${System.currentTimeMillis()}.pdf")

                val document = PdfDocument()
                var pageNum = 1
                var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                var canvas = page.canvas
                var y = MARGIN

                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#0B132B")
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#007A68")
                    textSize = 13f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1E293B")
                    textSize = 10.5f
                }
                val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#64748B")
                    textSize = 9.5f
                }
                val linePaint = Paint().apply {
                    color = Color.parseColor("#CBD5E1")
                    strokeWidth = 1f
                }

                fun ensureSpace(neededHeight: Float) {
                    if (y + neededHeight > PAGE_HEIGHT - MARGIN) {
                        document.finishPage(page)
                        pageNum += 1
                        page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                        canvas = page.canvas
                        y = MARGIN
                    }
                }

                fun drawWrappedText(text: String, paint: TextPaint, gapAfter: Float = 8f) {
                    val layout = StaticLayout.Builder
                        .obtain(text, 0, text.length, paint, CONTENT_WIDTH)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(2f, 1.15f)
                        .build()
                    ensureSpace(layout.height + gapAfter)
                    canvas.save()
                    canvas.translate(MARGIN, y)
                    layout.draw(canvas)
                    canvas.restore()
                    y += layout.height + gapAfter
                }

                val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    .format(scan.createdAt?.toDate() ?: Date())

                drawWrappedText("تقرير البصمة الرقمية الكامل - بصمة رقمية", titlePaint, 6f)
                drawWrappedText("تاريخ التقرير: $dateStr", mutedPaint, 12f)
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
                y += 14f

                drawWrappedText("ملخص المعرّف المفحوص", headingPaint, 6f)
                drawWrappedText(
                    "المعرّف: ${scan.identifier}\n" +
                        "نوع المعرّف: ${scan.identifierTypeEnum().labelAr}\n" +
                        "اسم المستخدم الأساسي: ${scan.primaryUsername}\n" +
                        "درجة التعرض الرقمي: ${scan.exposureScore}/100 (${scan.sensitivityEnum().labelAr})\n" +
                        "المنصات المفحوصة: ${scan.totalChecked} | المكتشفة: ${scan.foundCount} | تتطلب تحققاً: ${scan.verifyCount}",
                    bodyPaint,
                    12f
                )

                if (scan.aiSummary.isNotBlank()) {
                    drawWrappedText("تحليل الذكاء الاصطناعي والأنماط", headingPaint, 6f)
                    drawWrappedText(scan.aiSummary, bodyPaint, 6f)
                    if (scan.aiPatterns.isNotBlank()) {
                        drawWrappedText("الأنماط المكتشفة: ${scan.aiPatterns}", bodyPaint, 8f)
                    }
                }

                if (scan.aiRecommendations.isNotEmpty()) {
                    drawWrappedText("توصيات تعزيز الخصوصية", headingPaint, 6f)
                    scan.aiRecommendations.forEachIndexed { idx, rec ->
                        drawWrappedText("${idx + 1}. $rec", bodyPaint, 4f)
                    }
                    y += 8f
                }

                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
                y += 14f
                drawWrappedText("تفاصيل المنصات والحسابات (${scan.accounts.size})", headingPaint, 8f)

                for (acc in scan.accounts) {
                    val block = buildString {
                        append("• ${acc.platform} — [${acc.statusEnum().labelAr}] | الحساسية: ${acc.sensitivityEnum().labelAr}\n")
                        if (acc.username.isNotBlank()) append("   اسم المستخدم: ${acc.username} (${acc.displayName})\n")
                        if (acc.activitySummary.isNotBlank()) append("   البيانات والنشاط: ${acc.activitySummary.replace("\n", " ")}\n")
                        append("   المصدر: ${acc.sourceName}\n")
                        append("   رابط التحقق: ${acc.profileUrl}")
                    }
                    drawWrappedText(block, bodyPaint, 10f)
                }

                document.finishPage(page)
                FileOutputStream(outFile).use { fos ->
                    document.writeTo(fos)
                }
                document.close()

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "تقرير البصمة الرقمية - ${scan.identifier}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                Result.success(Intent.createChooser(shareIntent, "مشاركة أو حفظ تقرير PDF"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
