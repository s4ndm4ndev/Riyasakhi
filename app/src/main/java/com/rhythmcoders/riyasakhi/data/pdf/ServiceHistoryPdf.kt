package com.rhythmcoders.riyasakhi.data.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.domain.PdfPaginator
import com.rhythmcoders.riyasakhi.ui.common.itemLabelRes
import java.io.OutputStream
import java.text.DateFormat
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** Everything the printed history needs. [logs] are oldest first. */
data class HistoryReport(
    val nickname: String,
    val modelName: String?,
    val vehicleType: VehicleType,
    val baselineKm: Int,
    val baselineDate: LocalDate,
    val currentKm: Int,
    val currentDate: LocalDate,
    val logs: List<ServiceLog>,
    val generatedOn: LocalDate,
)

/**
 * A clean A4 service history to show a buyer. Drawn with the platform PdfDocument API (no PDF library).
 * All wording comes from strings.xml, so it follows the rider's language.
 */
class ServiceHistoryPdf(private val context: Context) {
    private class Block(val height: Float, val draw: (Canvas, Float) -> Unit)

    private val pageW = 595
    private val pageH = 842
    private val margin = 40f
    private val contentW = pageW - 2 * margin
    private val headerH = 30f
    private val footerH = 36f

    private fun paint(size: Float, bold: Boolean = false, color: Int = Color.BLACK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun layout(text: String, paint: TextPaint, width: Float): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()

    private fun textBlock(text: String, paint: TextPaint, after: Float = 4f): Block {
        val l = layout(text, paint, contentW)
        return Block(l.height + after) { canvas, y ->
            canvas.save(); canvas.translate(margin, y); l.draw(canvas); canvas.restore()
        }
    }

    private val columnWidths = floatArrayOf(75f, 60f, 105f, 80f, 55f, 140f)

    private fun tableRow(cells: List<String>, header: Boolean): Block {
        val p = paint(9f, bold = header)
        val pad = 4f
        val layouts = cells.mapIndexed { i, text -> layout(text, p, columnWidths[i] - 2 * pad) }
        val h = (layouts.maxOf { it.height } + 2 * pad)
        return Block(h) { canvas, y ->
            if (header) canvas.drawRect(margin, y, margin + contentW, y + h, Paint().apply { color = Color.rgb(230, 236, 232) })
            var x = margin
            layouts.forEachIndexed { i, l ->
                canvas.save(); canvas.translate(x + pad, y + pad); l.draw(canvas); canvas.restore()
                x += columnWidths[i]
            }
            canvas.drawLine(margin, y + h, margin + contentW, y + h, Paint().apply { color = Color.LTGRAY; strokeWidth = 0.5f })
        }
    }

    fun write(report: HistoryReport, out: OutputStream) {
        val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
        fun date(d: LocalDate) = dateFormat.format(Date.from(d.atStartOfDay(ZoneId.systemDefault()).toInstant()))
        val number = NumberFormat.getIntegerInstance()
        val res = context.resources

        val blocks = mutableListOf<Block>()
        blocks += textBlock(context.getString(R.string.pdf_title), paint(22f, bold = true), after = 6f)
        blocks += textBlock(report.nickname, paint(16f, bold = true), after = 6f)

        val typeName = context.getString(if (report.vehicleType == VehicleType.SCOOTER) R.string.vehicle_scooter else R.string.vehicle_motorcycle)
        val info = paint(11f)
        blocks += textBlock(context.getString(R.string.pdf_type, typeName), info)
        report.modelName?.let { blocks += textBlock(context.getString(R.string.pdf_model, it), info) }
        blocks += textBlock(context.getString(R.string.pdf_first_record, number.format(report.baselineKm), date(report.baselineDate)), info)
        blocks += textBlock(context.getString(R.string.pdf_latest_record, number.format(report.currentKm), date(report.currentDate)), info)
        blocks += textBlock(res.getQuantityString(R.plurals.pdf_service_count, report.logs.size, report.logs.size), info)
        val total = report.logs.sumOf { it.costLkr ?: 0 }
        if (total > 0) blocks += textBlock(context.getString(R.string.pdf_total_cost, number.format(total)), info)
        blocks += textBlock(context.getString(R.string.pdf_prepared, date(report.generatedOn)), info, after = 6f)
        blocks += textBlock(context.getString(R.string.pdf_disclaimer), paint(9f, color = Color.DKGRAY), after = 14f)

        blocks += textBlock(context.getString(R.string.pdf_section_services), paint(14f, bold = true), after = 6f)
        if (report.logs.isEmpty()) {
            blocks += textBlock(context.getString(R.string.pdf_no_services), info)
        } else {
            blocks += tableRow(
                listOf(R.string.pdf_col_date, R.string.pdf_col_km, R.string.pdf_col_item, R.string.pdf_col_action, R.string.pdf_col_cost, R.string.pdf_col_note)
                    .map(context::getString),
                header = true,
            )
            for (log in report.logs) {
                val item = itemLabelRes(log.itemKey)?.let(context::getString) ?: log.itemKey
                val action = context.getString(if (log.outcome == ServiceOutcome.REPLACED) R.string.outcome_replaced else R.string.outcome_checked_ok)
                blocks += tableRow(
                    listOf(date(log.date), number.format(log.km), item, action, log.costLkr?.let(number::format).orEmpty(), log.note.orEmpty()),
                    header = false,
                )
            }
        }

        val contentHeight = pageH - margin - headerH - footerH - margin / 2
        val pages = PdfPaginator.paginate(blocks.map { it.height }, contentHeight)

        val doc = PdfDocument()
        try {
            val small = paint(8f, color = Color.GRAY)
            pages.forEachIndexed { pageIndex, indexes ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex + 1).create())
                val canvas = page.canvas
                if (pageIndex > 0) {
                    canvas.drawText(context.getString(R.string.pdf_running_header, report.nickname), margin, margin, small)
                }
                var y = margin + headerH
                for (i in indexes) {
                    blocks[i].draw(canvas, y)
                    y += blocks[i].height
                }
                canvas.drawText(
                    context.getString(R.string.pdf_footer, pageIndex + 1, pages.size),
                    margin, pageH - margin / 2 - 4f, small,
                )
                doc.finishPage(page)
            }
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }
}
