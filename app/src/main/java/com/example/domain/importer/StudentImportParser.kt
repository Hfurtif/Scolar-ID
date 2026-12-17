package com.example.domain.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.ExistingStudentAction
import com.example.data.model.ImportCandidate
import com.example.data.model.ImportTargetMode
import com.example.data.model.SexUtils
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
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
import java.math.BigDecimal
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.floor

/**
 * Parseur multi-formats (PDF, Excel .xlsx, CSV) pour l'import collectif des listes d'élèves et d'enseignants.
 */
class StudentImportParser(private val context: Context) {

    init {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
    }

    private data class ExcelStyles(
        val customNumFmts: Map<Int, String> = emptyMap(),
        val xfNumFmtIds: List<Int> = emptyList()
    ) {
        fun formatCodeForStyle(styleIndex: Int?): Pair<Int?, String?> {
            if (styleIndex == null || styleIndex < 0 || styleIndex >= xfNumFmtIds.size) {
                return null to null
            }
            val numFmtId = xfNumFmtIds[styleIndex]
            return numFmtId to customNumFmts[numFmtId]
        }
    }

    private data class ExistingIdentityEntry(
        val id: String,
        val matricule: String
    )

    suspend fun parseUri(
        uri: Uri,
        existingSchoolMatricules: Set<String>,
        existingStudents: List<StudentEntity> = emptyList(),
        targetMode: ImportTargetMode = ImportTargetMode.STUDENT,
        existingTeachers: List<TeacherEntity> = emptyList()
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

            val candidates = mapRowsToCandidates(rows, targetMode)
            if (candidates.isEmpty()) {
                val targetLabel = if (targetMode == ImportTargetMode.TEACHER) "d'enseignant" else "d'élève"
                val columnsHint = if (targetMode == ImportTargetMode.TEACHER) {
                    "Nom / Nom et Prénoms, Date et lieu de naissance, Fonction, Matière(s), Matricule, Téléphone"
                } else {
                    "Nom / Nom et Prénoms, Date et lieu de naissance, Matricule, Contact"
                }
                error("Aucune ligne $targetLabel exploitable n'a été trouvée dans ce fichier. Vérifiez que le document contient bien du texte (et non une image scannée) avec les colonnes : $columnsHint.")
            }
            revalidateCandidates(
                candidates = candidates,
                existingSchoolMatricules = existingSchoolMatricules,
                existingStudents = existingStudents,
                targetMode = targetMode,
                existingTeachers = existingTeachers
            )
        }
    }

    fun revalidateCandidates(
        candidates: List<ImportCandidate>,
        existingSchoolMatricules: Set<String>,
        existingStudents: List<StudentEntity> = emptyList(),
        targetMode: ImportTargetMode = ImportTargetMode.STUDENT,
        existingTeachers: List<TeacherEntity> = emptyList()
    ): List<ImportCandidate> {
        val byIdentity: Map<String, ExistingIdentityEntry> = if (targetMode == ImportTargetMode.TEACHER) {
            existingTeachers.mapNotNull { t ->
                val key = identityKey(t.lastName, t.firstName, t.birthDateAndPlace)
                if (key != null) key to ExistingIdentityEntry(t.id, t.matricule) else null
            }.toMap()
        } else {
            existingStudents.mapNotNull { st ->
                val key = identityKey(st.lastName, st.firstName, st.birthDateAndPlace)
                if (key != null) key to ExistingIdentityEntry(st.id, st.matricule) else null
            }.toMap()
        }

        val counts = candidates
            .map { it.matricule.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()

        return candidates.map { item ->
            val mat = item.matricule.trim().uppercase(Locale.ROOT)
            val idKey = identityKey(item.lastName, item.firstName, item.birthDateAndPlace)
            val matchedExisting = if (idKey != null) byIdentity[idKey] else null

            val dupBatch = mat.isNotBlank() && (counts[mat] ?: 0) > 1
            val matchesDifferentMatricule = matchedExisting != null &&
                mat.isNotBlank() &&
                !mat.equals(matchedExisting.matricule.trim(), ignoreCase = true)
            val dupSchool = mat.isNotBlank() &&
                existingSchoolMatricules.contains(mat) &&
                (matchedExisting == null || matchesDifferentMatricule)

            item.copy(
                targetMode = targetMode,
                isDuplicateInBatch = dupBatch,
                isDuplicateInSchool = dupSchool,
                existingStudentId = matchedExisting?.id,
                existingMatricule = matchedExisting?.matricule,
                existingAction = if (matchedExisting != null) item.existingAction else ExistingStudentAction.IGNORE
            )
        }
    }

    private fun identityKey(lastName: String, firstName: String, birthDateAndPlace: String): String? {
        val l = normalizeIdentityToken(lastName)
        val f = normalizeIdentityToken(firstName)
        val b = normalizeIdentityToken(birthDateAndPlace)
        if (l.isBlank() || f.isBlank() || b.isBlank()) return null
        return "$l|$f|$b"
    }

    private fun normalizeIdentityToken(raw: String): String {
        val withoutAccents = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return withoutAccents
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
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
                    val tokens = line.split(Regex("\\s+"))
                    if (tokens.size >= 3) tokens else null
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
                            entry.name == "xl/styles.xml" ||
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
        val styles = entries["xl/styles.xml"]?.let { parseStylesXml(it) } ?: ExcelStyles()
        val sheetBytes = entries["xl/worksheets/sheet1.xml"]
            ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") }?.value
            ?: error("Feuille Excel introuvable dans le fichier .xlsx.")

        return parseWorksheetXml(sheetBytes, sharedStrings, styles)
    }

    private fun parseStylesXml(bytes: ByteArray): ExcelStyles {
        val customNumFmts = mutableMapOf<Int, String>()
        val xfNumFmtIds = mutableListOf<Int>()
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
        var inCellXfs = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "numFmt" -> {
                        val id = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull()
                        val code = parser.getAttributeValue(null, "formatCode").orEmpty()
                        if (id != null && code.isNotBlank()) {
                            customNumFmts[id] = code
                        }
                    }
                    "cellXfs" -> inCellXfs = true
                    "xf" -> if (inCellXfs) {
                        val numFmtId = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull() ?: 0
                        xfNumFmtIds.add(numFmtId)
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "cellXfs") {
                    inCellXfs = false
                }
            }
            event = parser.next()
        }
        return ExcelStyles(customNumFmts = customNumFmts, xfNumFmtIds = xfNumFmtIds)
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

    private fun parseWorksheetXml(
        bytes: ByteArray,
        sharedStrings: List<String>,
        styles: ExcelStyles
    ): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
        var currentRow = mutableMapOf<Int, String>()
        var currentColIdx = 0
        var currentType = ""
        var currentStyleIdx: Int? = null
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
                        currentStyleIdx = parser.getAttributeValue(null, "s")?.toIntOrNull()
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
                            "inlineStr", "str", "b", "e" -> raw
                            else -> formatExcelNumericCell(raw, styles.formatCodeForStyle(currentStyleIdx))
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

    private fun formatExcelNumericCell(raw: String, styleInfo: Pair<Int?, String?>): String {
        if (raw.isBlank()) return ""
        val numericVal = raw.toDoubleOrNull() ?: return raw
        val (numFmtId, formatCode) = styleInfo

        if (isExcelDateFormat(numFmtId, formatCode)) {
            excelSerialToDateString(numericVal)?.let { return it }
        }

        // Convertit sans notation scientifique (ex. 6.12345678E8 -> "612345678") et supprime ".0"
        val plain = runCatching {
            BigDecimal(raw).stripTrailingZeros().toPlainString()
        }.getOrElse { raw }

        // Préserve les zéros initiaux lorsque la cellule utilise un format personnalisé à zéros (ex. "0000000000")
        if (!formatCode.isNullOrBlank() && plain.all { it.isDigit() }) {
            val cleanedFormat = stripExcelFormatDecorations(formatCode)
            val zeroCount = cleanedFormat.count { it == '0' }
            if (zeroCount > plain.length && cleanedFormat.none { it == '.' || it == ',' || it == '#' }) {
                return plain.padStart(zeroCount, '0')
            }
        }
        return plain
    }

    private fun isExcelDateFormat(numFmtId: Int?, formatCode: String?): Boolean {
        if (numFmtId != null) {
            if (numFmtId in 14..22 || numFmtId in 27..36 || numFmtId in 45..47 || numFmtId in 50..58) {
                return true
            }
        }
        if (formatCode.isNullOrBlank()) return false
        val stripped = stripExcelFormatDecorations(formatCode).lowercase(Locale.ROOT)
        if (stripped.contains('#') || stripped.contains('0')) return false
        val hasDayOrYear = stripped.contains('d') || stripped.contains('j') || stripped.contains('y') || stripped.contains('a')
        return hasDayOrYear && (stripped.contains('/') || stripped.contains('-') || stripped.contains('.'))
    }

    private fun stripExcelFormatDecorations(formatCode: String): String {
        return formatCode
            .replace(Regex("\\[[^\\]]*]"), "")
            .replace(Regex("\"[^\"]*\""), "")
    }

    private fun excelSerialToDateString(serial: Double): String? {
        val wholeDays = floor(serial).toInt()
        if (wholeDays !in 1..100000) return null
        val adjustedDays = if (wholeDays > 59) wholeDays - 1 else wholeDays
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(1899, Calendar.DECEMBER, 31, 0, 0, 0)
            add(Calendar.DAY_OF_YEAR, adjustedDays)
        }
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(cal.time)
    }

    private fun maybeConvertBirthSerial(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.contains('/') || trimmed.contains('-') || trimmed.any { it.isLetter() }) return trimmed
        val asDouble = trimmed.toDoubleOrNull() ?: return trimmed
        if (asDouble in 1000.0..80000.0) {
            return excelSerialToDateString(asDouble) ?: trimmed
        }
        return trimmed
    }

    private fun maybeNormalizePhoneCell(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.contains('E', ignoreCase = true) && trimmed.replace(Regex("[+\\-.0-9eE]"), "").isEmpty()) {
            return runCatching { BigDecimal(trimmed).stripTrailingZeros().toPlainString() }.getOrElse { trimmed }
        }
        return trimmed
    }

    private fun columnRefToIndex(ref: String): Int {
        val letters = ref.takeWhile { it.isLetter() }.uppercase(Locale.ROOT)
        var col = 0
        for (ch in letters) {
            col = col * 26 + (ch - 'A' + 1)
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun mapRowsToCandidates(
        rows: List<List<String>>,
        targetMode: ImportTargetMode
    ): List<ImportCandidate> {
        if (rows.isEmpty()) return emptyList()

        var headerRowIndex = -1
        var colFullName = -1
        var colLastName = -1
        var colFirstName = -1
        var colBirthCombined = -1
        var colBirthDate = -1
        var colBirthPlace = -1
        var colMatricule = -1
        var colParentContact = -1
        var colSex = -1
        var colRole = -1
        var colSubjects = -1
        var colStartDate = -1

        for (i in 0 until minOf(3, rows.size)) {
            val row = rows[i]
            val normalized = row.map { normalizeHeader(it) }
            val hasNameHeader = normalized.any {
                it.contains("nom") || it.contains("eleve") || it.contains("enseignant") || it.contains("personnel")
            }
            val hasOtherHeader = normalized.any {
                it.contains("prenom") || it.contains("matricule") || it.contains("naissance") ||
                    it.contains("parent") || it.contains("contact") || it.contains("tel") ||
                    it.contains("nom complet") || it.contains("fonction") || it.contains("poste") ||
                    it.contains("matiere") || it.contains("discipline") || it.contains("debut") ||
                    it == "sexe" || it == "genre" || it == "s" || it.contains("sexe") || it.contains("genre")
            }
            if (hasNameHeader && (hasOtherHeader || normalized.count { it.isNotBlank() } >= 2)) {
                headerRowIndex = i
                normalized.forEachIndexed { idx, h ->
                    when {
                        isCombinedNameHeader(h) -> colFullName = idx
                        h.contains("prenom") -> colFirstName = idx
                        h == "nom" || h.contains("nom de famille") || h == "noms" -> colLastName = idx
                        h.contains("date") && h.contains("lieu") -> colBirthCombined = idx
                        h.contains("naissance") && h.contains("lieu") -> colBirthCombined = idx
                        h.contains("date") && h.contains("naiss") -> colBirthDate = idx
                        h.contains("lieu") && h.contains("naiss") -> colBirthPlace = idx
                        h.contains("naissance") -> colBirthCombined = idx
                        h == "sexe" || h == "genre" || h == "s" || h.contains("sexe") || h.contains("genre") -> colSex = idx
                        h.contains("fonction") || h.contains("poste") || h.contains("grade") || h.contains("qualite") -> colRole = idx
                        h.contains("matiere") || h.contains("discipline") || h.contains("specialite") || h.contains("enseignement") -> colSubjects = idx
                        (h.contains("debut") || h.contains("embauche") || h.contains("service") || h.contains("anciennete")) &&
                            !h.contains("naiss") -> colStartDate = idx
                        h.contains("matricule") || h == "id" || h.contains("numero") || h == "n" -> colMatricule = idx
                        h.contains("parent") || h.contains("contact") || h.contains("tel") || h.contains("phone") -> colParentContact = idx
                    }
                }
                if (colLastName == -1 && colFullName == -1) {
                    colLastName = normalized.indexOfFirst { it.contains("nom") && !it.contains("prenom") }
                }
                if (colFullName >= 0 && colFirstName >= 0 && colLastName == -1) {
                    if (colFullName == colFirstName) colFirstName = -1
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
            val sex: String
            var role = ""
            var subjects = ""
            var startDate = ""

            if (headerRowIndex >= 0) {
                if (colFullName >= 0 && (colLastName == -1 || colFirstName == -1)) {
                    val split = splitFullName(cleaned.getOrElse(colFullName) { "" })
                    lastName = if (colLastName >= 0) cleaned.getOrElse(colLastName) { split.first } else split.first
                    firstName = if (colFirstName >= 0) cleaned.getOrElse(colFirstName) { split.second } else split.second
                } else {
                    lastName = cleaned.getOrElse(colLastName) { "" }
                    firstName = cleaned.getOrElse(colFirstName) { "" }
                }
                birth = when {
                    colBirthCombined >= 0 -> maybeConvertBirthSerial(cleaned.getOrElse(colBirthCombined) { "" })
                    colBirthDate >= 0 && colBirthPlace >= 0 -> {
                        val d = maybeConvertBirthSerial(cleaned.getOrElse(colBirthDate) { "" })
                        val p = cleaned.getOrElse(colBirthPlace) { "" }
                        when {
                            d.isNotBlank() && p.isNotBlank() -> "$d à $p"
                            else -> d.ifBlank { p }
                        }
                    }
                    colBirthDate >= 0 -> maybeConvertBirthSerial(cleaned.getOrElse(colBirthDate) { "" })
                    colBirthPlace >= 0 -> cleaned.getOrElse(colBirthPlace) { "" }
                    else -> ""
                }
                matricule = cleaned.getOrElse(colMatricule) { "" }
                contact = maybeNormalizePhoneCell(cleaned.getOrElse(colParentContact) { "" })
                sex = SexUtils.normalizeSex(cleaned.getOrElse(colSex) { "" })
                if (targetMode == ImportTargetMode.TEACHER) {
                    role = cleaned.getOrElse(colRole) { "" }
                    subjects = cleaned.getOrElse(colSubjects) { "" }
                    startDate = maybeConvertBirthSerial(cleaned.getOrElse(colStartDate) { "" })
                }
            } else {
                val effective = if (cleaned.size >= 5 && cleaned.first().all { it.isDigit() } && cleaned.first().length <= 4) {
                    cleaned.drop(1)
                } else {
                    cleaned
                }
                if (targetMode == ImportTargetMode.TEACHER) {
                    lastName = effective.getOrElse(0) { "" }
                    firstName = effective.getOrElse(1) { "" }
                    birth = maybeConvertBirthSerial(effective.getOrElse(2) { "" })
                    role = effective.getOrElse(3) { "" }
                    subjects = effective.getOrElse(4) { "" }
                    matricule = effective.getOrElse(5) { "" }
                    contact = maybeNormalizePhoneCell(effective.getOrElse(6) { "" })
                    val col7 = effective.getOrElse(7) { "" }
                    val col7Sex = SexUtils.normalizeSex(col7)
                    if (col7Sex.isNotBlank()) {
                        sex = col7Sex
                        startDate = maybeConvertBirthSerial(effective.getOrElse(8) { "" })
                    } else {
                        startDate = maybeConvertBirthSerial(col7)
                        sex = SexUtils.normalizeSex(effective.getOrElse(8) { "" })
                    }
                } else {
                    lastName = effective.getOrElse(0) { "" }
                    firstName = effective.getOrElse(1) { "" }
                    birth = maybeConvertBirthSerial(effective.getOrElse(2) { "" })
                    matricule = effective.getOrElse(3) { "" }
                    contact = maybeNormalizePhoneCell(effective.getOrElse(4) { "" })
                    sex = SexUtils.normalizeSex(effective.getOrElse(5) { "" })
                }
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
                parentContact = contact,
                sex = sex,
                role = role,
                subjects = subjects,
                startDate = startDate,
                targetMode = targetMode
            )
        }
    }

    private fun isCombinedNameHeader(h: String): Boolean {
        return (h.contains("nom") && h.contains("prenom")) ||
            h.contains("nom complet") ||
            h == "eleve" ||
            h == "eleves" ||
            h == "enseignant" ||
            h == "enseignants" ||
            h == "nom et prenoms" ||
            h == "noms et prenoms"
    }

    private fun splitFullName(full: String): Pair<String, String> {
        val trimmed = full.trim().replace(Regex("\\s+"), " ")
        if (trimmed.isBlank()) return "" to ""
        if (trimmed.contains(',')) {
            val parts = trimmed.split(',', limit = 2)
            return parts[0].trim() to parts.getOrElse(1) { "" }.trim()
        }
        val tokens = trimmed.split(' ').filter { it.isNotBlank() }
        if (tokens.size == 1) return tokens[0] to ""

        val leadingUpper = mutableListOf<String>()
        var idx = 0
        while (idx < tokens.size && isAllUpperWord(tokens[idx])) {
            leadingUpper.add(tokens[idx])
            idx++
        }
        if (leadingUpper.isNotEmpty() && idx < tokens.size) {
            return leadingUpper.joinToString(" ") to tokens.drop(idx).joinToString(" ")
        }

        return tokens.first() to tokens.drop(1).joinToString(" ")
    }

    private fun isAllUpperWord(token: String): Boolean {
        val letters = token.filter { it.isLetter() }
        return letters.isNotEmpty() && letters == letters.uppercase(Locale.FRENCH)
    }

    private fun normalizeHeader(raw: String): String {
        val withoutAccents = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return withoutAccents
            .lowercase(Locale.FRENCH)
            .replace("&", " et ")
            .replace("°", "")
            .replace(Regex("\\s+"), " ")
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
