package com.blodyblood.app.export

import com.blodyblood.app.data.model.GlucoseUnit
import com.blodyblood.app.data.model.Period
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object XlsxReportGenerator {

    private val EXCEL_EPOCH: LocalDate = LocalDate.of(1899, 12, 30)

    private const val STYLE_DEFAULT = 0
    private const val STYLE_TITLE = 1
    private const val STYLE_HEADER = 2
    private const val STYLE_TEXT_WRAP = 3
    private const val STYLE_GLUCOSE_MMOL = 4
    private const val STYLE_GLUCOSE_MGDL = 5
    private const val STYLE_PERCENT_1 = 6
    private const val STYLE_PERCENT_0 = 7
    private const val STYLE_DATE = 8
    private const val STYLE_TIME = 9
    private const val STYLE_DATETIME = 10
    private const val STYLE_INT = 11

    fun generate(snapshot: ExportReportSnapshot, outputFile: File) {
        outputFile.parentFile?.mkdirs()

        val sharedStrings = SharedStringTable()
        val summaryXml = buildSummarySheetXml(snapshot, sharedStrings)
        val detailXml = buildDetailSheetXml(snapshot, sharedStrings)
        val sharedStringsXml = sharedStrings.toXml()

        FileOutputStream(outputFile).use { fos ->
            ZipOutputStream(fos).use { zip ->
                writeEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
                writeEntry(zip, "_rels/.rels", ROOT_RELS_XML)
                writeEntry(zip, "xl/workbook.xml", WORKBOOK_XML)
                writeEntry(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
                writeEntry(zip, "xl/styles.xml", STYLES_XML)
                writeEntry(zip, "xl/sharedStrings.xml", sharedStringsXml)
                writeEntry(zip, "xl/worksheets/sheet1.xml", summaryXml)
                writeEntry(zip, "xl/worksheets/sheet2.xml", detailXml)
            }
        }
    }

    private fun buildSummarySheetXml(
        snapshot: ExportReportSnapshot,
        sst: SharedStringTable,
    ): String {
        val glucoseStyle = if (snapshot.unit == GlucoseUnit.MMOL) STYLE_GLUCOSE_MMOL else STYLE_GLUCOSE_MGDL
        val rows = StringBuilder()
        var rowIndex = 1

        fun addTitleRow(text: String) {
            rows.append("""<row r="$rowIndex" ht="24" customHeight="1">""")
            rows.append(stringCell(1, rowIndex, text, STYLE_TITLE, sst))
            rows.append(stringCell(2, rowIndex, "", STYLE_TITLE, sst))
            rows.append(stringCell(3, rowIndex, "", STYLE_TITLE, sst))
            rows.append("</row>")
            rowIndex++
        }

        fun addHeaderRow(c1: String, c2: String, c3: String) {
            rows.append("""<row r="$rowIndex" ht="22" customHeight="1">""")
            rows.append(stringCell(1, rowIndex, c1, STYLE_HEADER, sst))
            rows.append(stringCell(2, rowIndex, c2, STYLE_HEADER, sst))
            rows.append(stringCell(3, rowIndex, c3, STYLE_HEADER, sst))
            rows.append("</row>")
            rowIndex++
        }

        fun addTextRow(label: String, value: String, note: String = "") {
            rows.append("""<row r="$rowIndex">""")
            rows.append(stringCell(1, rowIndex, label, STYLE_TEXT_WRAP, sst))
            rows.append(stringCell(2, rowIndex, value, STYLE_TEXT_WRAP, sst))
            rows.append(stringCell(3, rowIndex, note, STYLE_TEXT_WRAP, sst))
            rows.append("</row>")
            rowIndex++
        }

        fun addNumericRow(label: String, value: Double, style: Int, note: String = "") {
            rows.append("""<row r="$rowIndex">""")
            rows.append(stringCell(1, rowIndex, label, STYLE_TEXT_WRAP, sst))
            rows.append(numberCell(2, rowIndex, value, style))
            rows.append(stringCell(3, rowIndex, note, STYLE_TEXT_WRAP, sst))
            rows.append("</row>")
            rowIndex++
        }

        addTitleRow("血糖复诊报告 · ${snapshot.memberName} · 指标汇总")
        addHeaderRow("指标项", "数值", "说明")

        addTextRow("成员", snapshot.memberName, "")
        addTextRow("报告周期", snapshot.dateRangeText, "含首尾共 ${snapshot.spanDays} 天，${snapshot.recordedDaysCount} 天有记录")
        addNumericRow("生成时间", toExcelDateTimeSerial(snapshot.generatedAtMillis, snapshot.zoneId), STYLE_DATETIME, "本机本地时间")
        addTextRow("血糖单位", snapshot.unit.symbol, "")
        addTextRow("空腹目标", snapshot.fastingTargetText, "适用于空腹、睡前、凌晨及历史餐前记录")
        addTextRow("餐后目标", snapshot.postMealTargetText, "适用于" + Period.postMealPeriods.joinToString("、") { it.timeLabel })
        addNumericRow("测量次数", snapshot.totalCount.toDouble(), STYLE_INT, "含全部时段")
        addNumericRow("平均血糖 (${snapshot.unit.symbol})", snapshot.displayAverageValue, glucoseStyle, snapshot.stabilityText)

        val tirStatus = if (snapshot.tirTargetMet) "达到参考目标（>80%）" else "未达到参考目标（>80%）"
        addNumericRow(
            "达标率 (TIR)",
            snapshot.tirPercentRaw / 100.0,
            STYLE_PERCENT_0,
            "${snapshot.inRangeCount}/${snapshot.totalCount} 次（${snapshot.tirPercentRounded}%），$tirStatus",
        )

        if (snapshot.eHbA1cPercent != null) {
            addNumericRow("预估糖化 (eHbA1c)", snapshot.eHbA1cPercent / 100.0, STYLE_PERCENT_1, ExportReportSnapshot.DISCLAIMER_EHBA1C)
        } else {
            addTextRow("预估糖化 (eHbA1c)", "--", "${ExportReportSnapshot.EHBA1C_MIN_HINT}；${ExportReportSnapshot.DISCLAIMER_EHBA1C}")
        }

        addNumericRow("最低血糖 (${snapshot.unit.symbol})", snapshot.displayMinValue, glucoseStyle, "波动范围 ${snapshot.formattedRange} ${snapshot.unit.symbol}")
        addNumericRow("最高血糖 (${snapshot.unit.symbol})", snapshot.displayMaxValue, glucoseStyle, "")
        addNumericRow("总体标准差 SD (${snapshot.unit.symbol})", snapshot.displayStdDevValue, glucoseStyle, "")

        snapshot.periodMeans.forEach { mean ->
            val label = when (mean.label) {
                "餐后" -> "餐后均值（含加餐，${snapshot.unit.symbol}）"
                else -> "${mean.label}均值 (${snapshot.unit.symbol})"
            }
            if (mean.displayNumericValue != null && mean.status != null) {
                addNumericRow(label, mean.displayNumericValue, glucoseStyle, "${mean.count} 次 · ${mean.status.label}")
            } else {
                addTextRow(label, "无记录", "0 次")
            }
        }

        addTextRow("免责声明", ExportReportSnapshot.DISCLAIMER_EHBA1C, ExportReportSnapshot.DISCLAIMER_TARGET)

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<cols>
<col min="1" max="1" width="28" customWidth="1"/>
<col min="2" max="2" width="26" customWidth="1"/>
<col min="3" max="3" width="44" customWidth="1"/>
</cols>
<sheetData>$rows</sheetData>
<mergeCells count="1"><mergeCell ref="A1:C1"/></mergeCells>
</worksheet>"""
    }

    private fun buildDetailSheetXml(
        snapshot: ExportReportSnapshot,
        sst: SharedStringTable,
    ): String {
        val glucoseStyle = if (snapshot.unit == GlucoseUnit.MMOL) STYLE_GLUCOSE_MMOL else STYLE_GLUCOSE_MGDL
        val includeExtra = snapshot.includeNotesAndTags

        val headers = buildList {
            add("日期")
            add("时间")
            add("时段")
            add("血糖 (${snapshot.unit.symbol})")
            add("状态")
            if (includeExtra) {
                add("饮食")
                add("用药")
                add("运动")
                add("备注")
            }
        }

        val colsXml = buildString {
            append("<cols>")
            append("""<col min="1" max="1" width="13" customWidth="1"/>""")
            append("""<col min="2" max="2" width="9" customWidth="1"/>""")
            append("""<col min="3" max="3" width="11" customWidth="1"/>""")
            append("""<col min="4" max="4" width="16" customWidth="1"/>""")
            append("""<col min="5" max="5" width="9" customWidth="1"/>""")
            if (includeExtra) {
                append("""<col min="6" max="6" width="18" customWidth="1"/>""")
                append("""<col min="7" max="7" width="18" customWidth="1"/>""")
                append("""<col min="8" max="8" width="18" customWidth="1"/>""")
                append("""<col min="9" max="9" width="34" customWidth="1"/>""")
            }
            append("</cols>")
        }

        val rows = StringBuilder()
        rows.append("""<row r="1" ht="22" customHeight="1">""")
        headers.forEachIndexed { idx, title ->
            rows.append(stringCell(idx + 1, 1, title, STYLE_HEADER, sst))
        }
        rows.append("</row>")

        snapshot.recordsAsc.forEachIndexed { index, item ->
            val r = index + 2
            rows.append("""<row r="$r">""")
            rows.append(numberCell(1, r, toExcelDateSerial(item.localDate), STYLE_DATE))
            rows.append(numberCell(2, r, toExcelTimeSerial(item.hour, item.minute), STYLE_TIME))
            rows.append(stringCell(3, r, item.period.timeLabel, STYLE_DEFAULT, sst))
            rows.append(numberCell(4, r, item.displayNumericValue, glucoseStyle))
            rows.append(stringCell(5, r, item.status.label, STYLE_DEFAULT, sst))
            if (includeExtra) {
                rows.append(stringCell(6, r, item.diet, STYLE_TEXT_WRAP, sst))
                rows.append(stringCell(7, r, item.medication, STYLE_TEXT_WRAP, sst))
                rows.append(stringCell(8, r, item.exercise, STYLE_TEXT_WRAP, sst))
                rows.append(stringCell(9, r, item.note, STYLE_TEXT_WRAP, sst))
            }
            rows.append("</row>")
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
$colsXml
<sheetData>$rows</sheetData>
</worksheet>"""
    }

    private fun toExcelDateSerial(date: LocalDate): Double =
        ChronoUnit.DAYS.between(EXCEL_EPOCH, date).toDouble()

    private fun toExcelTimeSerial(hour: Int, minute: Int): Double =
        (hour * 3600 + minute * 60) / 86400.0

    private fun toExcelDateTimeSerial(epochMillis: Long, zoneId: java.time.ZoneId): Double {
        val zoned = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val days = toExcelDateSerial(zoned.toLocalDate())
        val seconds = zoned.hour * 3600 + zoned.minute * 60 + zoned.second
        return days + seconds / 86400.0
    }

    private fun stringCell(col: Int, row: Int, value: String, style: Int, sst: SharedStringTable): String {
        val ref = "${columnLetter(col)}$row"
        val idx = sst.indexOf(value)
        return """<c r="$ref" t="s" s="$style"><v>$idx</v></c>"""
    }

    private fun numberCell(col: Int, row: Int, value: Double, style: Int): String {
        val ref = "${columnLetter(col)}$row"
        val formatted = formatDouble(value)
        return """<c r="$ref" s="$style"><v>$formatted</v></c>"""
    }

    private fun formatDouble(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return if (safe == safe.toLong().toDouble()) {
            safe.toLong().toString()
        } else {
            String.format(Locale.US, "%.10f", safe).trimEnd('0').trimEnd('.')
        }
    }

    private fun columnLetter(col1Based: Int): String {
        var n = col1Based
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun writeEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private class SharedStringTable {
        private val map = LinkedHashMap<String, Int>()
        private val list = ArrayList<String>()

        fun indexOf(raw: String): Int {
            val sanitized = sanitizeXmlText(raw)
            return map.getOrPut(sanitized) {
                val idx = list.size
                list.add(sanitized)
                idx
            }
        }

        fun toXml(): String {
            val sb = StringBuilder()
            sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sb.append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${list.size}" uniqueCount="${list.size}">""")
            list.forEach { text ->
                sb.append("""<si><t xml:space="preserve">""")
                sb.append(escapeXml(text))
                sb.append("</t></si>")
            }
            sb.append("</sst>")
            return sb.toString()
        }
    }

    private fun sanitizeXmlText(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val code = ch.code
            val valid = code == 0x9 || code == 0xA || code == 0xD ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (valid) sb.append(ch)
        }
        return sb.toString()
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
<Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets>
<sheet name="指标汇总" sheetId="1" r:id="rId1"/>
<sheet name="测量明细" sheetId="2" r:id="rId2"/>
</sheets>
</workbook>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
<Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
</Relationships>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<numFmts count="5">
<numFmt numFmtId="164" formatCode="0.0"/>
<numFmt numFmtId="165" formatCode="0"/>
<numFmt numFmtId="166" formatCode="yyyy/mm/dd"/>
<numFmt numFmtId="167" formatCode="hh:mm"/>
<numFmt numFmtId="168" formatCode="yyyy/mm/dd hh:mm"/>
</numFmts>
<fonts count="3">
<font><sz val="11"/><color rgb="FF173733"/><name val="Calibri"/></font>
<font><b/><sz val="13"/><color rgb="FF174E45"/><name val="Calibri"/></font>
<font><b/><sz val="11"/><color rgb="FF174E45"/><name val="Calibri"/></font>
</fonts>
<fills count="4">
<fill><patternFill patternType="none"/></fill>
<fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFE0F0EB"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFE9F6F2"/><bgColor indexed="64"/></patternFill></fill>
</fills>
<borders count="2">
<border><left/><right/><top/><bottom/><diagonal/></border>
<border>
<left style="thin"><color rgb="FFDCE7E4"/></left>
<right style="thin"><color rgb="FFDCE7E4"/></right>
<top style="thin"><color rgb="FFDCE7E4"/></top>
<bottom style="thin"><color rgb="FFDCE7E4"/></bottom>
<diagonal/>
</border>
</borders>
<cellStyleXfs count="1">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
</cellStyleXfs>
<cellXfs count="12">
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"><alignment vertical="center"/></xf>
<xf numFmtId="0" fontId="1" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"><alignment vertical="center"/></xf>
<xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
<xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="10" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="9" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"><alignment horizontal="right" vertical="center"/></xf>
<xf numFmtId="166" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="167" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="168" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"><alignment horizontal="right" vertical="center"/></xf>
</cellXfs>
</styleSheet>"""
}
