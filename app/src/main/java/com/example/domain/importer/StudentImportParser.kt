package com.example.domain.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.ImportCandidate
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Parseur multi-formats (PDF, Excel .xlsx, CSV) pour l'import collectif des listes d'élèves.
 */
class StudentImportParser(private val context: Context) {

    init {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
    }

    suspend fun parseUri(
        uri: Uri,
        existingSchoolMatricules: Set<String>
    ): Result<List<ImportCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = queryDisplayName(uri).lowercase(Locale.ROOT)
            val mimeType = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()

            val rows: List<List<String>> = when {
                fileName.endsWith(".pdf") || mimeType.contains("pdf") -> {
                    context.contentResolver.openInputStream(uri)?.use { parsePdfRows(it) }
                        ?: error("Impossible de lire le fichier PDF.")
                }
                fileName.endsWith(".xlsx") || mimeType.contains("spreadsheetml") -> {
                    context.contentResolver.openInputStream(uri)?.use { parseXlsxRows(it) }
                        ?: error("Impossible de lire le fichier Excel (.xlsx).")
                }
                fileName.endsWith(".csv") || fileName.endsWith(".txt") ||
                    mimeType.contains("csv") || mimeType.contains("text") -> {
                    context.contentResolver.openInputStream(uri)?.use { parseCsvRows(it) }
                        ?: error("Impossible de lire le fichier CSV.")
                }
                else -> {
                    // Fallback : tenter CSV puis XLSX
                    val bytes = context.contentResolver.openInputStream(uri)?.readBytes()
                        ?: error("Impossible de lire le fichier sélectionné.")
                    if (bytes.size >= 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte()) {
                        parsePdfRows(ByteArrayInputStream(bytes))
                    } else if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                        parseXlsxRows(ByteArrayInputStream(bytes))
                    } else {
                        parseCsvRows(ByteArrayInputStream(bytes))
                    }
                }
            }

            val candidates = mapRowsToCandidates(rows)
            if (candidates.isEmpty()) {
                error("Aucune ligne d'élève exploitable n'a été trouvée dans ce fichier. Vérifiez que le document contient bien du texte (et non une image scannée) avec les colonnes : Nom, Prénom, Date et lieu de naissance, Matricule, Contact.")
            }
            revalidateCandidates(candidates, existingSchoolMatricules)
        }
    }

    fun revalidateCandidates(
        candidates: List<ImportCandidate>,
        existingSchoolMatricules: Set<String>
    ): List<ImportCandidate> {
        val counts = candidates
            .map { it.matricule.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()

        return candidates.map { item ->
            val mat = item.matricule.trim().uppercase(Locale.ROOT)
            val dupBatch = mat.isNotBlank() && (counts[mat] ?: 0) > 1
            val dupSchool = mat.isNotBlank() && existingSchoolMatricules.contains(mat)
            item.copy(
                isDuplicateInBatch = dupBatch,
                isDuplicateInSchool = dupSchool
            )
        }
    }

    private fun parsePdfRows(stream: InputStream): List<List<String>> {
        val text = PDDocument.load(stream).use { document ->
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            stripper.getText(document)
        }
        val lines = text.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        return lines.mapNotNull { line ->
            val cols = when {
                line.contains(';') -> line.split(';').map { it.trim() }
                line.contains('\t') -> line.split('\t').map { it.trim() }
                line.contains('|') -> line.split('|').map { it.trim() }.filter { it.isNotEmpty() }
                line.contains(Regex("\\s{2,}")) -> line.split(Regex("\\s{2,}")).map { it.trim() }
                line.count { it == ',' } >= 3 -> splitCsvLine(line, ',')
                else -> {
                    // Ligne simple séparée par espaces si >= 4 tokens
                    val tokens = line.split(Regex("\\s+"))
                    if (tokens.size >= 4) tokens else null
                }
            }
            cols?.takeIf { it.any { cell -> cell.isNotBlank() } }
        }
    }

    private fun parseCsvRows(stream: InputStream): List<List<String>> {
        val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
        val rawLines = reader.readLines().mapIndexed { index, line ->
            if (index == 0) line.removePrefix("\uFEFF") else line
        }.filter { it.isNotBlank() }

        if (rawLines.isEmpty()) return emptyList()
        val first = rawLines.first()
        val delimiter = when {
            first.count { it == ';' } >= first.count { it == ',' } && first.contains(';') -> ';'
            first.contains('\t') -> '\t'
            else -> ','
        }
        return rawLines.map { splitCsvLine(it, delimiter) }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun parseXlsxRows(stream: InputStream): List<List<String>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(stream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && (
                        entry.name == "xl/sharedStrings.xml" ||
                            entry.name.startsWith("xl/worksheets/sheet")
                        )
                ) {
                    entries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetBytes = entries["xl/worksheets/sheet1.xml"]
            ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") }?.value
            ?: error("Feuille Excel introuvable dans le fichier .xlsx.")

        return parseWorksheetXml(sheetBytes, sharedStrings)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
        var inSi = false
        var inT = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> {
                        inSi = true
                        current.clear()
                    }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inSi && inT) current.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> {
                        inSi = false
                        list.add(current.toString().trim())
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
        var currentRow = mutableMapOf<Int, String>()
        var currentColIdx = 0
        var currentType = ""
        var inValue = false
        var inInlineText = false
        val textBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableMapOf()
                    "c" -> {
                        val ref = parser.getAttributeValue(null, "r")
                        currentColIdx = if (!ref.isNullOrBlank()) columnRefToIndex(ref) else currentRow.size
                        currentType = parser.getAttributeValue(null, "t").orEmpty()
                        textBuf.clear()
                    }
                    "v" -> inValue = true
                    "t" -> if (currentType == "inlineStr") inInlineText = true
                }
                XmlPullParser.TEXT -> if (inValue || inInlineText) textBuf.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> {
                        val raw = textBuf.toString().trim()
                        val value = when (currentType) {
                            "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            else -> raw
                        }
                        currentRow[currentColIdx] = value
                    }
                    "row" -> {
                        if (currentRow.isNotEmpty()) {
                            val maxCol = currentRow.keys.maxOrNull() ?: 0
                            val rowList = (0..maxCol).map { idx -> currentRow[idx].orEmpty().trim() }
                            if (rowList.any { it.isNotBlank() }) {
                                rows.add(rowList)
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnRefToIndex(ref: String): Int {
        val letters = ref.takeWhile { it.isLetter() }.uppercase(Locale.ROOT)
        var col = 0
        for (ch in letters) {
            col = col * 26 + (ch - 'A' + 1)
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun mapRowsToCandidates(rows: List<List<String>>): List<ImportCandidate> {
        if (rows.isEmpty()) return emptyList()

        // Rechercher une ligne d'en-tête dans les 3 premières lignes
        var headerRowIndex = -1
        var colLastName = -1
        var colFirstName = -1
        var colBirthCombined = -1
        var colBirthDate = -1
        var colBirthPlace = -1
        var colMatricule = -1
        var colParentContact = -1

        for (i in 0 until minOf(3, rows.size)) {
            val row = rows[i]
            val normalized = row.map { normalizeHeader(it) }
            val hasNameHeader = normalized.any { it.contains("nom") || it.contains("eleve") }
            val hasOtherHeader = normalized.any {
                it.contains("prenom") || it.contains("matricule") || it.contains("naissance") || it.contains("parent") || it.contains("contact") || it.contains("tel")
            }
            if (hasNameHeader && hasOtherHeader) {
                headerRowIndex = i
                normalized.forEachIndexed { idx, h ->
                    when {
                        h.contains("prenom") -> colFirstName = idx
                        h == "nom" || h.contains("nom de famille") || h == "noms" -> colLastName = idx
                        h.contains("date") && h.contains("lieu") -> colBirthCombined = idx
                        h.contains("naissance") && h.contains("lieu") -> colBirthCombined = idx
                        h.contains("date") && h.contains("naiss") -> colBirthDate = idx
                        h.contains("lieu") && h.contains("naiss") -> colBirthPlace = idx
                        h.contains("naissance") -> colBirthCombined = idx
                        h.contains("matricule") || h == "id" || h.contains("numero") || h == "n" -> colMatricule = idx
                        h.contains("parent") || h.contains("contact") || h.contains("tel") || h.contains("phone") -> colParentContact = idx
                    }
                }
                if (colLastName == -1) {
                    colLastName = normalized.indexOfFirst { it.contains("nom") && !it.contains("prenom") }
                }
                break
            }
        }

        val dataRows = if (headerRowIndex >= 0) rows.drop(headerRowIndex + 1) else rows
        return dataRows.mapNotNull { row ->
            val cleaned = row.map { it.trim() }
            if (cleaned.all { it.isBlank() }) return@mapNotNull null

            val lastName: String
            val firstName: String
            val birth: String
            val matricule: String
            val contact: String

            if (headerRowIndex >= 0) {
                lastName = cleaned.getOrElse(colLastName) { "" }
                firstName = cleaned.getOrElse(colFirstName) { "" }
                birth = when {
                    colBirthCombined >= 0 -> cleaned.getOrElse(colBirthCombined) { "" }
                    colBirthDate >= 0 && colBirthPlace >= 0 -> {
                        val d = cleaned.getOrElse(colBirthDate) { "" }
                        val p = cleaned.getOrElse(colBirthPlace) { "" }
                        when {
                            d.isNotBlank() && p.isNotBlank() -> "$d à $p"
                            else -> d.ifBlank { p }
                        }
                    }
                    colBirthDate >= 0 -> cleaned.getOrElse(colBirthDate) { "" }
                    else -> ""
                }
                matricule = cleaned.getOrElse(colMatricule) { "" }
                contact = cleaned.getOrElse(colParentContact) { "" }
            } else {
                // Sans en-tête : ignorer une éventuelle colonne de numéro de ligne ("1", "2"...)
                val effective = if (cleaned.size >= 6 && cleaned.first().all { it.isDigit() }) {
                    cleaned.drop(1)
                } else {
                    cleaned
                }
                lastName = effective.getOrElse(0) { "" }
                firstName = effective.getOrElse(1) { "" }
                birth = effective.getOrElse(2) { "" }
                matricule = effective.getOrElse(3) { "" }
                contact = effective.getOrElse(4) { "" }
            }

            if (lastName.isBlank() && firstName.isBlank() && matricule.isBlank()) {
                return@mapNotNull null
            }

            ImportCandidate(
                tempId = UUID.randomUUID().toString(),
                lastName = lastName,
                firstName = firstName,
                birthDateAndPlace = birth,
                matricule = matricule,
                parentContact = contact
            )
        }
    }

    private fun normalizeHeader(raw: String): String {
        return raw.lowercase(Locale.FRENCH)
            .replace("é", "e")
            .replace("è", "e")
            .replace("ê", "e")
            .replace("à", "a")
            .replace("ô", "o")
            .replace("°", "")
            .trim()
    }

    fun queryDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx).orEmpty()
            }
        }
        return uri.lastPathSegment.orEmpty()
    }
}
