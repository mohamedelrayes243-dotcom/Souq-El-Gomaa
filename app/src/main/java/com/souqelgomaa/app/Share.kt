package com.souqelgomaa.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import java.io.File

fun fileUri(c: Context, f: File): Uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)

class PdfSection(val title: String, val head: List<String>, val rows: List<List<String>>)

// بيعمل ملف PDF عربي ويفتح قايمة المشاركة (واتساب، إيميل...)
fun sharePdf(c: Context, title: String, info: List<String>, sections: List<PdfSection>) {
    runCatching {
        val width = 595
        val height = 842
        val margin = 28f
        val full = width - margin * 2
        val doc = PdfDocument()
        var number = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, number).create())
        var canvas: Canvas = page.canvas
        var y = margin

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = Color.BLACK }
        val big = TextPaint(paint).apply { textSize = 16f; isFakeBoldText = true }
        val line = Paint().apply { style = Paint.Style.STROKE; color = Color.GRAY; strokeWidth = 0.6f }
        val shade = Paint().apply { color = Color.rgb(230, 240, 235) }

        fun layout(text: String, p: TextPaint, w: Float) =
            StaticLayout.Builder.obtain(text, 0, text.length, p, w.toInt().coerceAtLeast(10))
                .setTextDirection(TextDirectionHeuristics.RTL).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(14).setEllipsize(TextUtils.TruncateAt.END).build()

        fun draw(l: StaticLayout, x: Float, top: Float) {
            canvas.save(); canvas.translate(x, top); l.draw(canvas); canvas.restore()
        }

        fun newPage() {
            doc.finishPage(page)
            number++
            page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, number).create())
            canvas = page.canvas
            y = margin
        }

        fun paragraph(text: String, p: TextPaint) {
            val l = layout(text, p, full)
            if (y + l.height > height - margin) newPage()
            draw(l, margin, y)
            y += l.height + 4
        }

        // الأعمدة من اليمين للشمال
        fun row(cells: List<String>, header: Boolean, repeat: List<String>?) {
            val w = full / cells.size
            val layouts = cells.map { layout(it, paint, w - 8) }
            val h = (layouts.maxOfOrNull { it.height } ?: 0) + 8f
            if (y + h > height - margin) {
                newPage()
                if (repeat != null) {
                    val top = repeat.map { layout(it, paint, w - 8) }
                    val th = (top.maxOfOrNull { it.height } ?: 0) + 8f
                    top.forEachIndexed { i, l ->
                        val x = width - margin - (i + 1) * w
                        canvas.drawRect(x, y, x + w, y + th, shade)
                        canvas.drawRect(x, y, x + w, y + th, line)
                        draw(l, x + 4, y + 4)
                    }
                    y += th
                }
            }
            layouts.forEachIndexed { i, l ->
                val x = width - margin - (i + 1) * w
                if (header) canvas.drawRect(x, y, x + w, y + h, shade)
                canvas.drawRect(x, y, x + w, y + h, line)
                draw(l, x + 4, y + 4)
            }
            y += h
        }

        paragraph(title, big)
        paragraph("تاريخ التقرير: " + java.text.SimpleDateFormat("yyyy/MM/dd - HH:mm", java.util.Locale.US)
            .format(java.util.Date()), paint)
        info.forEach { paragraph(it, paint) }
        sections.forEach { s ->
            y += 10
            if (y > height - 100) newPage()
            paragraph(s.title, big)
            row(s.head, true, null)
            s.rows.forEach { row(it, false, s.head) }
            if (s.rows.isEmpty()) paragraph("مفيش بيانات", paint)
        }
        doc.finishPage(page)

        val dir = File(c.cacheDir, "reports").apply { mkdirs() }
        val name = title.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim()
        val file = File(dir, "$name.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()

        val uri = fileUri(c, file)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(name, uri)
        c.startActivity(Intent.createChooser(send, "مشاركة PDF"))
    }.onFailure { c.toast("تعذر عمل ملف PDF: ${it.message}") }
}