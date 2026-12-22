package com.blodyblood.app.export

import java.io.File
import java.io.RandomAccessFile
import java.util.zip.InflaterInputStream

// Android 的 Skia 可能把共用字形的“食”反查为部首 U+2EDD。
// 只处理本应用 PdfDocument 生成的传统交叉引用表，不改页面内容或字形。
internal fun correctFoodCharacterMapping(file: File) {
    RandomAccessFile(file, "rw").use { pdf ->
        fun readAt(offset: Long, size: Int): String {
            pdf.seek(offset)
            val bytes = ByteArray(minOf(size.toLong(), pdf.length() - offset).toInt())
            pdf.readFully(bytes)
            return bytes.toString(Charsets.ISO_8859_1)
        }

        val tail = readAt((pdf.length() - 256).coerceAtLeast(0), 256)
        val xref = tail.substringAfterLast("startxref").trim().lineSequence().first().toLongOrNull() ?: return
        pdf.seek(xref)
        if (pdf.readLine() != "xref") return
        val count = pdf.readLine()?.removePrefix("0 ")?.toIntOrNull() ?: return
        val offsets = LongArray(count) { pdf.readLine().take(10).toLong() }
        val trailer = readAt(pdf.filePointer, 512).substringBefore("startxref").trim()
        if (!trailer.startsWith("trailer") || !trailer.endsWith(">>")) return

        val reference = Regex("/ToUnicode (\\d+) 0 R")
        val mapIds = offsets.asSequence().filter { it > 0 }.mapNotNull { offset ->
            val header = readAt(offset, 512).substringBefore("stream")
            reference.find(header)?.groupValues?.get(1)?.toIntOrNull()
        }.toSortedSet()
        val changes = mutableMapOf<Int, String>()
        val streamHeader = Regex("""^\d+ 0 obj\s*<<\s*(/Filter /FlateDecode\s*)?/Length (\d+)>>\s*stream\r?\n""")
        val food = Regex("""(?im)^(<[0-9a-f]+>\s+)<2edd>(?=\s*$)""")
        for (id in mapIds) {
            val offset = offsets.getOrNull(id) ?: continue
            val header = streamHeader.find(readAt(offset, 128)) ?: continue
            val length = header.groupValues[2].toInt()
            val bytes = ByteArray(length)
            pdf.seek(offset + header.value.length)
            pdf.readFully(bytes)
            val input = if (header.groupValues[1].isEmpty()) bytes.inputStream() else InflaterInputStream(bytes.inputStream())
            val cmap = input.bufferedReader(Charsets.US_ASCII).use { it.readText() }
            val corrected = food.replace(cmap) { it.groupValues[1] + "<98DF>" }
            if (corrected != cmap) changes[id] = corrected
        }
        if (changes.isEmpty()) return

        // PDF 增量更新仅替换受影响的 ToUnicode 对象，原交叉引用表仍可通过 Prev 访问。
        pdf.seek(pdf.length())
        pdf.writeBytes("\n")
        val entries = StringBuilder()
        for ((id, cmap) in changes) {
            entries.append("$id 1\n${pdf.filePointer.toString().padStart(10, '0')} 00000 n \n")
            pdf.writeBytes("$id 0 obj\n<</Length ${cmap.length}>> stream\n$cmap\nendstream\nendobj\n")
        }
        val updatedXref = pdf.filePointer
        pdf.writeBytes("xref\n$entries${trailer.dropLast(2)}\n/Prev $xref>>\nstartxref\n$updatedXref\n%%EOF")
    }
}
