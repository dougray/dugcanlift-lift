package com.dugcanlift.macrocalc

import android.content.Context
import android.content.Intent
import android.graphics.Color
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
import android.text.TextPaint
import com.dugcanlift.macrocalc.data.TextPrintout
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * Lays plain text out on US Letter pages and hands it to the system print dialog, which offers
 * every printer and "Save as PDF". A generalized copy of Coach Android's `PlanPrintoutDocument`:
 * the lines and the pages are [TextPrintout]'s, and this only measures and draws them.
 *
 * Android's share sheet has no Print or Save to Files unless some app claims a PDF, while its print
 * dialog always has both -- so Print goes here and Share sends the text itself. Text only, black on
 * white whatever the app's appearance: it is for paper. Nothing is recorded.
 */
object TextPrintDocument {

    private fun paint(size: Float, typeface: Typeface) = TextPaint().apply {
        isAntiAlias = true
        textSize = size
        this.typeface = typeface
        color = Color.BLACK
    }

    private fun paintFor(style: TextPrintout.Style): TextPaint = when (style) {
        TextPrintout.Style.TITLE -> paint(18f, Typeface.DEFAULT_BOLD)
        TextPrintout.Style.BODY -> paint(11f, Typeface.DEFAULT)
    }

    /** Writes the pages to [out]; returns how many there were. */
    fun write(lines: List<TextPrintout.Line>, out: OutputStream): Int {
        val width = (TextPrintout.PAGE_WIDTH - TextPrintout.MARGIN * 2).toInt()
        val layouts = lines.map { line ->
            StaticLayout.Builder.obtain(line.text, 0, line.text.length, paintFor(line.style), width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
        }
        val pages = TextPrintout.paginate(
            heights = layouts.map { it.height.toFloat() },
            before = lines.map { it.before }
        )

        val document = PdfDocument()
        try {
            pages.forEachIndexed { number, indices ->
                val info = PdfDocument.PageInfo.Builder(
                    TextPrintout.PAGE_WIDTH, TextPrintout.PAGE_HEIGHT, number + 1
                ).create()
                val page = document.startPage(info)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                var y = TextPrintout.MARGIN
                indices.forEachIndexed { position, index ->
                    if (position > 0) y += lines[index].before
                    canvas.save()
                    canvas.translate(TextPrintout.MARGIN, y)
                    layouts[index].draw(canvas)
                    canvas.restore()
                    y += layouts[index].height
                }
                document.finishPage(page)
            }
            document.writeTo(out)
        } finally {
            document.close()
        }
        return pages.size
    }

    /** Opens the system print dialog on [text], named [title] for the file "Save as PDF" writes. */
    fun print(context: Context, title: String, text: String) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val fileName = TextPrintout.fileName(title)
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.NA_LETTER)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build()
        manager.print(fileName.removeSuffix(".pdf"), Adapter(fileName, TextPrintout.lines(text)), attributes)
    }

    private class Adapter(
        private val fileName: String,
        private val lines: List<TextPrintout.Line>
    ) : PrintDocumentAdapter() {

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
            // The page is always US Letter, laid out once; a different paper size is the print
            // service's to scale to, as it would a PDF file.
            val info = PrintDocumentInfo.Builder(fileName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .build()
            callback.onLayoutFinished(info, oldAttributes != newAttributes)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            try {
                // Not closed here: the descriptor is the print framework's.
                FileOutputStream(destination.fileDescriptor).let { write(lines, it); it.flush() }
                if (cancellationSignal?.isCanceled == true) callback.onWriteCancelled()
                else callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            }
        }
    }
}

/**
 * Share: the text through the system share sheet (`ACTION_SEND`, `text/plain`), the same words
 * Print puts on paper. Not a send of LIFT's own and nothing is recorded.
 */
internal fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(send, null)
    if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}
