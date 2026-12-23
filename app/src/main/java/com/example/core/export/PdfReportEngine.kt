package com.example.core.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream

enum class PdfPageFormat(val widthPt: Int, val heightPt: Int, val labelFa: String, val labelEn: String) {
    A4_PORTRAIT(595, 842, "A4 عمودی", "A4 Portrait"),
    A4_LANDSCAPE(842, 595, "A4 افقی", "A4 Landscape"),
    A5_PORTRAIT(420, 595, "A5 عمودی", "A5 Portrait")
}

data class PdfTableSection(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val colWeights: List<Float> = emptyList()
)

/**
 * Native Android PdfDocument renderer with bundled Vazirmatn font, Persian RTL shaping,
 * multi-page pagination, page numbers, and PrintManager support. No WebView HTML injection risk.
 */
object PdfReportEngine {

    fun generateReportPdf(
        context: Context,
        reportTitle: String,
        companyName: String,
        employeeInfo: String,
        periodLabel: String,
        statusBadge: String?,
        sections: List<PdfTableSection>,
        format: PdfPageFormat = PdfPageFormat.A4_PORTRAIT,
        rtl: Boolean = true
    ): ByteArray {
        val font = ResourcesCompat.getFont(context, R.font.vazirmatn) ?: Typeface.DEFAULT
        val doc = PdfDocument()
        val pageW = format.widthPt
        val pageH = format.heightPt
        val margin = 28f
        val contentW = pageW - margin * 2

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(font, Typeface.BOLD)
            textSize = 15f
            color = Color.parseColor("#1D4ED8")
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textSize = 9.5f
            color = Color.parseColor("#334155")
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(font, Typeface.BOLD)
            textSize = 11f
            color = Color.parseColor("#0F172A")
        }
        val headerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(font, Typeface.BOLD)
            textSize = 8.5f
            color = Color.WHITE
        }
        val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textSize = 8.2f
            color = Color.parseColor("#0F172A")
        }
        val bgHeaderPaint = Paint().apply { color = Color.parseColor("#2563EB") }
        val bgBannerPaint = Paint().apply { color = Color.parseColor("#E8F0FA") }
        val bgAltPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
        }

        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textSize = 8f
            color = Color.parseColor("#64748B")
        }

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas
        var y = margin

        fun drawTextRtl(text: String, paint: TextPaint, x: Float, top: Float, width: Float): Float {
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(10))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                .setIncludePad(false)
                .build()
            canvas.save()
            canvas.translate(x, top)
            layout.draw(canvas)
            canvas.restore()
            return layout.height.toFloat()
        }

        fun finishPageWithFooter() {
            val footerY = pageH - margin + 6f
            drawTextRtl(
                "$companyName  •  ${if (rtl) "صفحه" else "Page"} $pageNumber",
                footerPaint,
                margin,
                footerY - 12f,
                contentW
            )
            doc.finishPage(page)
        }

        fun newPage() {
            finishPageWithFooter()
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create()
            page = doc.startPage(pageInfo)
            canvas = page.canvas
            y = margin
        }

        // Top Banner
        val bannerH = 62f
        canvas.drawRoundRect(margin, y, margin + contentW, y + bannerH, 10f, 10f, bgBannerPaint)
        drawTextRtl(reportTitle, titlePaint, margin + 12f, y + 10f, contentW - 24f)
        val badgeText = if (!statusBadge.isNullOrBlank()) "  [$statusBadge]" else ""
        drawTextRtl("$companyName  •  $periodLabel$badgeText", metaPaint, margin + 12f, y + 32f, contentW - 24f)
        drawTextRtl(employeeInfo, metaPaint, margin + 12f, y + 46f, contentW - 24f)
        y += bannerH + 16f

        for (section in sections) {
            if (y > pageH - margin - 60f) newPage()
            val secH = drawTextRtl(section.title, sectionPaint, margin, y, contentW)
            y += secH + 6f

            val cols = section.headers.size.coerceAtLeast(1)
            val weights = if (section.colWeights.size == cols) section.colWeights else List(cols) { 1f }
            val totalWeight = weights.sum().coerceAtLeast(1f)
            val colWidths = weights.map { (it / totalWeight) * contentW }

            fun drawTableRow(cells: List<String>, isHeader: Boolean, rowIndex: Int) {
                val displayCells = if (rtl) cells.reversed() else cells
                val displayWidths = if (rtl) colWidths.reversed() else colWidths
                val paint = if (isHeader) headerTextPaint else cellTextPaint

                // Measure tallest cell
                var rowH = if (isHeader) 22f else 18f
                displayCells.forEachIndexed { idx, txt ->
                    val w = displayWidths[idx] - 6f
                    val layout = StaticLayout.Builder
                        .obtain(txt, 0, txt.length, paint, w.toInt().coerceAtLeast(10))
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                        .build()
                    rowH = maxOf(rowH, layout.height + 8f)
                }

                if (y + rowH > pageH - margin - 24f) {
                    newPage()
                    if (!isHeader) {
                        drawTableRow(section.headers, isHeader = true, rowIndex = -1)
                    }
                }

                if (isHeader) {
                    canvas.drawRect(margin, y, margin + contentW, y + rowH, bgHeaderPaint)
                } else if (rowIndex % 2 == 1) {
                    canvas.drawRect(margin, y, margin + contentW, y + rowH, bgAltPaint)
                }

                var cx = margin
                displayCells.forEachIndexed { idx, txt ->
                    val w = displayWidths[idx]
                    canvas.drawRect(cx, y, cx + w, y + rowH, borderPaint)
                    val layout = StaticLayout.Builder
                        .obtain(txt, 0, txt.length, paint, (w - 6f).toInt().coerceAtLeast(8))
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                        .setIncludePad(false)
                        .build()
                    canvas.save()
                    canvas.translate(cx + 3f, y + (rowH - layout.height) / 2f)
                    layout.draw(canvas)
                    canvas.restore()
                    cx += w
                }
                y += rowH
            }

            drawTableRow(section.headers, isHeader = true, rowIndex = -1)
            section.rows.forEachIndexed { idx, row ->
                drawTableRow(row, isHeader = false, rowIndex = idx)
            }
            y += 14f
        }

        finishPageWithFooter()
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    fun printPdfBytes(context: Context, jobName: String, pdfBytes: ByteArray) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onWriteCancelled()
                    return
                }
                val pfd = destination ?: run {
                    callback?.onWriteFailed("Print destination unavailable")
                    return
                }
                runCatching {
                    FileOutputStream(pfd.fileDescriptor).use { it.write(pdfBytes) }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure {
                    callback?.onWriteFailed(it.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }
}
