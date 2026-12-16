package com.blodyblood.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class PdfFilePrintDocumentAdapter(
    private val context: Context,
    private val pdfFile: File,
    private val documentName: String,
) : PrintDocumentAdapter() {

    private var totalPages: Int = 0

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        if (!pdfFile.exists() || pdfFile.length() <= 0L) {
            callback.onLayoutFailed("报告文件不存在")
            return
        }

        val pageCount = runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }.getOrElse {
            callback.onLayoutFailed("无法读取 PDF 页数")
            return
        }

        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        if (pageCount <= 0) {
            callback.onLayoutFailed("PDF 文件无有效页面")
            return
        }

        totalPages = pageCount
        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pageCount)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }
        if (!pdfFile.exists()) {
            callback.onWriteFailed("报告文件不存在")
            return
        }

        val selectedIndices = resolveSelectedPages(pages, totalPages)
        if (selectedIndices.isEmpty()) {
            callback.onWriteFinished(emptyArray())
            return
        }

        if (totalPages > 0 && selectedIndices.size == totalPages) {
            try {
                FileInputStream(pdfFile).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (cancellationSignal?.isCanceled == true) {
                                callback.onWriteCancelled()
                                return
                            }
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed("写入打印数据失败")
            }
            return
        }

        val outputDoc = PdfDocument()
        try {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    selectedIndices.forEachIndexed { outIdx, pageIndex ->
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        renderer.openPage(pageIndex).use { srcPage ->
                            val pageW = srcPage.width
                            val pageH = srcPage.height
                            val scale = 2
                            val bitmap = Bitmap.createBitmap(pageW * scale, pageH * scale, Bitmap.Config.ARGB_8888)
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                srcPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, outIdx + 1).create()
                                val dstPage = outputDoc.startPage(pageInfo)
                                dstPage.canvas.drawBitmap(bitmap, null, Rect(0, 0, pageW, pageH), null)
                                outputDoc.finishPage(dstPage)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return
            }
            FileOutputStream(destination.fileDescriptor).use { out ->
                outputDoc.writeTo(out)
                out.flush()
            }
            callback.onWriteFinished(toPageRanges(selectedIndices))
        } catch (e: Exception) {
            callback.onWriteFailed("生成打印页面失败")
        } finally {
            outputDoc.close()
        }
    }

    private fun resolveSelectedPages(ranges: Array<out PageRange>?, pageCount: Int): List<Int> {
        if (pageCount <= 0) return emptyList()
        if (ranges.isNullOrEmpty()) return (0 until pageCount).toList()
        val result = sortedSetOf<Int>()
        for (range in ranges) {
            if (range == PageRange.ALL_PAGES) {
                return (0 until pageCount).toList()
            }
            val start = range.start.coerceIn(0, pageCount - 1)
            val end = range.end.coerceIn(0, pageCount - 1)
            if (start <= end) {
                for (p in start..end) result.add(p)
            }
        }
        return result.toList()
    }

    private fun toPageRanges(sortedIndices: List<Int>): Array<PageRange> {
        if (sortedIndices.isEmpty()) return emptyArray()
        val list = mutableListOf<PageRange>()
        var start = sortedIndices.first()
        var prev = start
        for (i in 1 until sortedIndices.size) {
            val cur = sortedIndices[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                list.add(PageRange(start, prev))
                start = cur
                prev = cur
            }
        }
        list.add(PageRange(start, prev))
        return list.toTypedArray()
    }
}
