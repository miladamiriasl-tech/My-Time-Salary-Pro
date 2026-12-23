package com.example.core.export

import com.example.core.calendar.JalaliCalendarEngine
import com.example.core.calendar.JalaliDate
import com.example.core.calendar.SimpleDate
import com.example.core.common.Formatters
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class ExcelSheetData(
    val name: String,
    val headers: List<String>,
    val rows: List<List<String>>
)

enum class ImportConflictMode { MERGE, REPLACE, SKIP }

data class ImportedAttendanceRow(
    val rowNumber: Int,
    val dateIso: String,
    val jalaliText: String,
    val entryTime: String,
    val exitTime: String,
    val breakMinutes: Int,
    val statusText: String,
    val notes: String,
    val hasConflict: Boolean = false,
    val error: String? = null
)

data class ExcelImportPreview(
    val fileName: String,
    val sheetNames: List<String>,
    val rows: List<ImportedAttendanceRow>,
    val validCount: Int,
    val conflictCount: Int,
    val errorCount: Int
)

/**
 * Zero-dependency OOXML (.xlsx) multi-worksheet writer/reader + UTF-8 BOM CSV engine.
 * Supports Persian RTL sheet view, Persian/English digits, Jalali & Gregorian date parsing,
 * flexible headers, and row-level validation without bundling heavy Apache POI JARs.
 */
object ExcelEngine {

    fun writeXlsx(sheets: List<ExcelSheetData>, rtl: Boolean = true): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            fun putXml(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            // [Content_Types].xml
            val sheetOverrides = sheets.indices.joinToString("") { i ->
                """<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            putXml(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                  $sheetOverrides
                </Types>""".trimIndent()
            )

            // _rels/.rels
            putXml(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>""".trimIndent()
            )

            // xl/_rels/workbook.xml.rels
            val wbRels = sheets.indices.joinToString("") { i ->
                """<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
            } + """<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>"""
            putXml(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">$wbRels</Relationships>""".trimIndent()
            )

            // xl/workbook.xml
            val sheetEntries = sheets.mapIndexed { i, s ->
                val cleanName = escapeXml(s.name.take(31).replace(Regex("[\\\\/*?:\\[\\]]"), "_"))
                """<sheet name="$cleanName" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
            }.joinToString("")
            putXml(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>$sheetEntries</sheets>
                </workbook>""".trimIndent()
            )

            // xl/styles.xml (bold blue header style index 1, standard index 0)
            putXml(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <fonts count="2">
                    <font><sz val="11"/><name val="Vazirmatn"/></font>
                    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Vazirmatn"/></font>
                  </fonts>
                  <fills count="3">
                    <fill><patternFill patternType="none"/></fill>
                    <fill><patternFill patternType="gray125"/></fill>
                    <fill><patternFill patternType="solid"><fgColor rgb="FF2563EB"/></patternFill></fill>
                  </fills>
                  <borders count="2">
                    <border><left/><right/><top/><bottom/><diagonal/></border>
                    <border>
                      <left style="thin"><color rgb="FFCBD5E1"/></left>
                      <right style="thin"><color rgb="FFCBD5E1"/></right>
                      <top style="thin"><color rgb="FFCBD5E1"/></top>
                      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
                      <diagonal/>
                    </border>
                  </borders>
                  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
                  <cellXfs count="2">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
                    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
                  </cellXfs>
                </styleSheet>""".trimIndent()
            )

            // Worksheets
            sheets.forEachIndexed { idx, sheet ->
                val rtlAttr = if (rtl) "rightToLeft=\"1\"" else "rightToLeft=\"0\""
                val sb = StringBuilder()
                sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
                sb.append("""<sheetViews><sheetView workbookViewId="0" $rtlAttr/></sheetViews>""")
                sb.append("<sheetData>")

                // Header row
                sb.append("""<row r="1">""")
                sheet.headers.forEachIndexed { cIdx, h ->
                    val ref = "${columnRef(cIdx)}1"
                    sb.append("""<c r="$ref" s="1" t="inlineStr"><is><t>${escapeXml(h)}</t></is></c>""")
                }
                sb.append("</row>")

                // Data rows
                sheet.rows.forEachIndexed { rIdx, row ->
                    val excelRow = rIdx + 2
                    sb.append("""<row r="$excelRow">""")
                    row.forEachIndexed { cIdx, cellVal ->
                        val ref = "${columnRef(cIdx)}$excelRow"
                        sb.append("""<c r="$ref" s="0" t="inlineStr"><is><t>${escapeXml(cellVal)}</t></is></c>""")
                    }
                    sb.append("</row>")
                }
                sb.append("</sheetData></worksheet>")
                putXml("xl/worksheets/sheet${idx + 1}.xml", sb.toString())
            }
        }
        return bos.toByteArray()
    }

    fun writeCsvUtf8Bom(sheet: ExcelSheetData): ByteArray {
        val sb = StringBuilder()
        sb.append('\uFEFF') // Excel recognizes UTF-8 Persian text properly with BOM
        fun csvLine(cells: List<String>) = cells.joinToString(",") { cell ->
            val escaped = cell.replace("\"", "\"\"")
            if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) "\"$escaped\"" else escaped
        }
        sb.appendLine(csvLine(sheet.headers))
        sheet.rows.forEach { sb.appendLine(csvLine(it)) }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun parseImportFile(
        fileName: String,
        inputStream: InputStream,
        existingDatesIso: Set<String>
    ): ExcelImportPreview {
        val lower = fileName.lowercase()
        val rawBytes = inputStream.readBytes()
        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte() &&
            (rawBytes[2] == 0x03.toByte() || rawBytes[2] == 0x05.toByte())
        val parsedSheets: List<ExcelSheetData> = if (isZip || lower.endsWith(".xlsx")) {
            readXlsxSheets(rawBytes.inputStream())
        } else {
            val text = rawBytes.toString(Charset.forName("UTF-8")).removePrefix("\uFEFF")
            listOf(readCsvSheet("CSV", text))
        }

        val sheetNames = parsedSheets.map { it.name }
        val rowsOut = mutableListOf<ImportedAttendanceRow>()
        val seenKeys = mutableSetOf<String>()

        val firstSheet = parsedSheets.firstOrNull()
        if (firstSheet != null) {
            val headerNorm = firstSheet.headers.map { normalizeHeader(it) }
            val dateCol = headerNorm.indexOfFirst { it.contains("date") || it.contains("تاریخ") }.takeIf { it >= 0 } ?: 0
            val entryCol = headerNorm.indexOfFirst { it.contains("entry") || it.contains("in") || it.contains("ورود") }.takeIf { it >= 0 } ?: 1
            val exitCol = headerNorm.indexOfFirst { it.contains("exit") || it.contains("out") || it.contains("خروج") }.takeIf { it >= 0 } ?: 2
            val breakCol = headerNorm.indexOfFirst { it.contains("break") || it.contains("استراحت") }
            val statusCol = headerNorm.indexOfFirst { it.contains("status") || it.contains("وضعیت") }
            val notesCol = headerNorm.indexOfFirst { it.contains("note") || it.contains("توضیح") }

            firstSheet.rows.forEachIndexed { idx, row ->
                val rawDate = JalaliCalendarEngine.toEnglishDigits(row.getOrNull(dateCol)?.trim().orEmpty())
                val rawEntry = JalaliCalendarEngine.toEnglishDigits(row.getOrNull(entryCol)?.trim().orEmpty())
                val rawExit = JalaliCalendarEngine.toEnglishDigits(row.getOrNull(exitCol)?.trim().orEmpty())
                val rawBreak = JalaliCalendarEngine.toEnglishDigits(if (breakCol >= 0) row.getOrNull(breakCol)?.trim().orEmpty() else "0")
                val statusText = if (statusCol >= 0) row.getOrNull(statusCol)?.trim().orEmpty() else ""
                val notes = if (notesCol >= 0) row.getOrNull(notesCol)?.trim().orEmpty() else ""

                val gregDate = parseFlexibleDate(rawDate)
                if (gregDate == null) {
                    rowsOut.add(
                        ImportedAttendanceRow(
                            rowNumber = idx + 2, dateIso = "", jalaliText = rawDate,
                            entryTime = rawEntry, exitTime = rawExit, breakMinutes = 0,
                            statusText = statusText, notes = notes,
                            error = "Invalid date: $rawDate"
                        )
                    )
                } else {
                    val iso = gregDate.toIsoString()
                    val jText = JalaliCalendarEngine.fromGregorian(gregDate).formatSlash(false)
                    val entryMin = if (rawEntry.isNotBlank()) Formatters.parseTimeToMinutes(rawEntry) else null
                    val exitMin = if (rawExit.isNotBlank()) Formatters.parseTimeToMinutes(rawExit) else null
                    val error = when {
                        rawEntry.isNotBlank() && entryMin == null -> "Invalid entry time: $rawEntry"
                        rawExit.isNotBlank() && exitMin == null -> "Invalid exit time: $rawExit"
                        else -> null
                    }
                    val dupKey = "$iso|$rawEntry|$rawExit"
                    val isConflict = existingDatesIso.contains(iso) || !seenKeys.add(dupKey)
                    rowsOut.add(
                        ImportedAttendanceRow(
                            rowNumber = idx + 2,
                            dateIso = iso,
                            jalaliText = jText,
                            entryTime = rawEntry,
                            exitTime = rawExit,
                            breakMinutes = rawBreak.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            statusText = statusText,
                            notes = notes,
                            hasConflict = isConflict,
                            error = error
                        )
                    )
                }
            }
        }

        return ExcelImportPreview(
            fileName = fileName,
            sheetNames = sheetNames,
            rows = rowsOut,
            validCount = rowsOut.count { it.error == null },
            conflictCount = rowsOut.count { it.hasConflict && it.error == null },
            errorCount = rowsOut.count { it.error != null }
        )
    }

    private fun parseFlexibleDate(raw: String): SimpleDate? {
        if (raw.isBlank()) return null
        // Support Excel serial date numbers (e.g. 45750 -> 2025-04-03)
        raw.toDoubleOrNull()?.let { serial ->
            if (serial in 1.0..100000.0 && !raw.contains('/') && !raw.contains('-')) {
                val base = SimpleDate(1899, 12, 30)
                return base.plusDays(serial.toInt())
            }
        }
        val normalized = raw.replace('.', '-').replace('/', '-')
        val parts = normalized.split('-')
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return if (y in 1200..1600) {
            if (JalaliCalendarEngine.isValidJalaliDate(y, m, d)) {
                JalaliCalendarEngine.toGregorian(JalaliDate(y, m, d))
            } else null
        } else {
            SimpleDate.parseIso("%04d-%02d-%02d".format(y, m, d))
        }
    }

    private fun normalizeHeader(s: String): String =
        JalaliCalendarEngine.toEnglishDigits(s.trim().lowercase())

    private fun readCsvSheet(name: String, text: String): ExcelSheetData {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return ExcelSheetData(name, emptyList(), emptyList())
        fun splitCsv(line: String): List<String> {
            val out = mutableListOf<String>()
            val cur = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                if (ch == '"') {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                } else if (ch == ',' && !inQuotes) {
                    out.add(cur.toString())
                    cur.clear()
                } else {
                    cur.append(ch)
                }
                i++
            }
            out.add(cur.toString())
            return out
        }
        return ExcelSheetData(name, splitCsv(lines.first()), lines.drop(1).map { splitCsv(it) })
    }

    private fun readXlsxSheets(inputStream: InputStream): List<ExcelSheetData> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val workbookSheetNames = entries["xl/workbook.xml"]?.let { parseWorkbookSheetNames(it) } ?: emptyList()
        val sheetPaths = entries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .sortedBy { path ->
                Regex("sheet(\\d+)\\.xml$").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: 999
            }
        return sheetPaths.mapIndexed { idx, path ->
            val xmlBytes = entries[path] ?: return@mapIndexed ExcelSheetData("Sheet${idx + 1}", emptyList(), emptyList())
            val allRows = parseWorksheetXml(xmlBytes, sharedStrings)
            ExcelSheetData(
                name = workbookSheetNames.getOrNull(idx) ?: "Sheet${idx + 1}",
                headers = allRows.firstOrNull() ?: emptyList(),
                rows = allRows.drop(1)
            )
        }
    }

    private fun parseWorkbookSheetNames(bytes: ByteArray): List<String> = runCatching {
        val names = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                val n = parser.getAttributeValue(null, "name")
                if (!n.isNullOrBlank()) names.add(n)
            }
            event = parser.next()
        }
        names
    }.getOrDefault(emptyList())

    private fun columnIndexFromRef(cellRef: String?): Int? {
        if (cellRef.isNullOrBlank()) return null
        val letters = cellRef.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return null
        var idx = 0
        for (ch in letters) {
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return idx - 1
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var inText = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "t") { inText = true }
                XmlPullParser.TEXT -> if (inText) sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "t") inText = false
                    if (parser.name == "si") {
                        list.add(sb.toString())
                        sb.clear()
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var curRow: MutableList<String>? = null
        var curType: String? = null
        var curColIdx: Int? = null
        var inValue = false
        val valBuf = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> curRow = mutableListOf()
                    "c" -> {
                        curType = parser.getAttributeValue(null, "t")
                        curColIdx = columnIndexFromRef(parser.getAttributeValue(null, "r"))
                        valBuf.clear()
                    }
                    "v", "t" -> { inValue = true; valBuf.clear() }
                }
                XmlPullParser.TEXT -> if (inValue) valBuf.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val raw = valBuf.toString()
                        val resolved = if (curType == "s") {
                            sharedStrings.getOrNull(raw.toIntOrNull() ?: -1) ?: ""
                        } else raw
                        curRow?.let { row ->
                            val target = curColIdx
                            if (target != null && target >= 0) {
                                while (row.size <= target) row.add("")
                                row[target] = resolved
                            } else {
                                row.add(resolved)
                            }
                        }
                        valBuf.clear()
                        curType = null
                        curColIdx = null
                    }
                    "row" -> {
                        if (curRow != null && curRow.any { it.isNotBlank() }) rows.add(curRow)
                        curRow = null
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnRef(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
