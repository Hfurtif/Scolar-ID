package com.example.domain.card

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Gère la génération haute qualité de PDF A4 mis en page (8 cartes CR80 par feuille A4,
 * traits de coupe, alignement miroir recto/verso pour impression recto-verso) ainsi que l'export PNG / ZIP
 * pour les élèves comme pour les enseignants.
 */
class CardExportManager(
    private val context: Context,
    private val renderer: CardBitmapRenderer
) {
    companion object {
        // Dimensions A4 en points (72 DPI pour PdfDocument) : 210 × 297 mm
        private const val A4_WIDTH_PT = 595
        private const val A4_HEIGHT_PT = 842

        // Dimensions exactes CR80 en points (85,6 × 54 mm)
        private const val CR80_WIDTH_PT = 242.65f
        private const val CR80_HEIGHT_PT = 153.07f

        private const val COLS = 2
        private const val ROWS = 4
        private const val CARDS_PER_PAGE = COLS * ROWS
        private const val GAP_X_PT = 24f
        private const val GAP_Y_PT = 26f
    }

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    // =========================================================================
    // ÉLÈVES
    // =========================================================================

    suspend fun generateSingleStudentPdf(
        school: SchoolProfileEntity,
        student: StudentEntity,
        classroomName: String
    ): File {
        val safeMat = sanitizeFilename(student.matricule)
        return generateSingleCardPdfInternal(
            headerTitle = "${school.name} — ${student.lastName} ${student.firstName} (${student.matricule})",
            outFileName = "carte_${safeMat}.pdf",
            renderRecto = { renderer.renderRecto(school, student, classroomName, clipRoundedCorners = false) },
            renderVerso = { renderer.renderVerso(school, student, classroomName, clipRoundedCorners = false) }
        )
    }

    suspend fun generateClassroomPdf(
        school: SchoolProfileEntity,
        classroomName: String,
        students: List<StudentEntity>
    ): File {
        val safeClass = sanitizeFilename(classroomName)
        return generateCardsBatchPdfInternal(
            headerPrefix = "${school.name} • Classe : $classroomName",
            outFileName = "cartes_classe_${safeClass}.pdf",
            totalCount = students.size,
            renderRectoAt = { index -> renderer.renderRecto(school, students[index], classroomName, clipRoundedCorners = false) },
            renderVersoAt = { index -> renderer.renderVerso(school, students[index], classroomName, clipRoundedCorners = false) }
        )
    }

    suspend fun generateSingleStudentPngs(
        school: SchoolProfileEntity,
        student: StudentEntity,
        classroomName: String
    ): Pair<File, File> {
        val safeMat = sanitizeFilename(student.matricule)
        return generateSinglePngsInternal(
            baseName = safeMat,
            renderRecto = { renderer.renderRecto(school, student, classroomName, clipRoundedCorners = true) },
            renderVerso = { renderer.renderVerso(school, student, classroomName, clipRoundedCorners = true) }
        )
    }

    suspend fun generateClassroomPngZip(
        school: SchoolProfileEntity,
        classroomName: String,
        students: List<StudentEntity>
    ): File {
        val safeClass = sanitizeFilename(classroomName)
        return generatePngZipInternal(
            zipFileName = "cartes_png_${safeClass}.zip",
            totalCount = students.size,
            entryPrefixAt = { index -> sanitizeFilename(students[index].matricule) },
            renderRectoAt = { index -> renderer.renderRecto(school, students[index], classroomName, clipRoundedCorners = true) },
            renderVersoAt = { index -> renderer.renderVerso(school, students[index], classroomName, clipRoundedCorners = true) }
        )
    }

    // =========================================================================
    // ENSEIGNANTS (CARTES PROFESSIONNELLES)
    // =========================================================================

    suspend fun generateSingleTeacherPdf(
        school: SchoolProfileEntity,
        teacher: TeacherEntity
    ): File {
        val safeMat = sanitizeFilename(teacher.matricule)
        return generateSingleCardPdfInternal(
            headerTitle = "${school.name} — ${teacher.lastName} ${teacher.firstName} (${teacher.role} • ${teacher.matricule})",
            outFileName = "carte_pro_${safeMat}.pdf",
            renderRecto = { renderer.renderTeacherRecto(school, teacher, clipRoundedCorners = false) },
            renderVerso = { renderer.renderTeacherVerso(school, teacher, clipRoundedCorners = false) }
        )
    }

    suspend fun generateAllTeachersPdf(
        school: SchoolProfileEntity,
        teachers: List<TeacherEntity>
    ): File {
        return generateCardsBatchPdfInternal(
            headerPrefix = "${school.name} • Personnel & Enseignants",
            outFileName = "cartes_enseignants.pdf",
            totalCount = teachers.size,
            renderRectoAt = { index -> renderer.renderTeacherRecto(school, teachers[index], clipRoundedCorners = false) },
            renderVersoAt = { index -> renderer.renderTeacherVerso(school, teachers[index], clipRoundedCorners = false) }
        )
    }

    suspend fun generateSingleTeacherPngs(
        school: SchoolProfileEntity,
        teacher: TeacherEntity
    ): Pair<File, File> {
        val safeMat = sanitizeFilename(teacher.matricule)
        return generateSinglePngsInternal(
            baseName = "pro_$safeMat",
            renderRecto = { renderer.renderTeacherRecto(school, teacher, clipRoundedCorners = true) },
            renderVerso = { renderer.renderTeacherVerso(school, teacher, clipRoundedCorners = true) }
        )
    }

    suspend fun generateAllTeachersPngZip(
        school: SchoolProfileEntity,
        teachers: List<TeacherEntity>
    ): File {
        return generatePngZipInternal(
            zipFileName = "cartes_png_enseignants.zip",
            totalCount = teachers.size,
            entryPrefixAt = { index -> "pro_${sanitizeFilename(teachers[index].matricule)}" },
            renderRectoAt = { index -> renderer.renderTeacherRecto(school, teachers[index], clipRoundedCorners = true) },
            renderVersoAt = { index -> renderer.renderTeacherVerso(school, teachers[index], clipRoundedCorners = true) }
        )
    }

    // =========================================================================
    // MOTEUR COMMUN D'EXPORT PDF & PNG
    // =========================================================================

    private suspend fun generateSingleCardPdfInternal(
        headerTitle: String,
        outFileName: String,
        renderRecto: () -> Bitmap,
        renderVerso: () -> Bitmap
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val recto = renderRecto()
        val verso = renderVerso()

        val leftX = (A4_WIDTH_PT - CR80_WIDTH_PT) / 2f
        val rectoTop = 140f
        val versoTop = rectoTop + CR80_HEIGHT_PT + 70f

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 11f
            isFakeBoldText = true
        }
        canvas.drawText(headerTitle, 48f, 54f, labelPaint)
        canvas.drawText("RECTO (85,6 × 54 mm)", leftX, rectoTop - 12f, labelPaint)
        drawCardWithCropMarks(canvas, recto, RectF(leftX, rectoTop, leftX + CR80_WIDTH_PT, rectoTop + CR80_HEIGHT_PT))
        recto.recycle()

        canvas.drawText("VERSO (85,6 × 54 mm)", leftX, versoTop - 12f, labelPaint)
        drawCardWithCropMarks(canvas, verso, RectF(leftX, versoTop, leftX + CR80_WIDTH_PT, versoTop + CR80_HEIGHT_PT))
        verso.recycle()

        doc.finishPage(page)

        val outFile = File(exportsDir, outFileName)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        outFile
    }

    private suspend fun generateCardsBatchPdfInternal(
        headerPrefix: String,
        outFileName: String,
        totalCount: Int,
        renderRectoAt: (Int) -> Bitmap,
        renderVersoAt: (Int) -> Bitmap
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val indices = (0 until totalCount).toList()
        val chunks = indices.chunked(CARDS_PER_PAGE)

        val totalGridW = COLS * CR80_WIDTH_PT + (COLS - 1) * GAP_X_PT
        val totalGridH = ROWS * CR80_HEIGHT_PT + (ROWS - 1) * GAP_Y_PT
        val marginX = (A4_WIDTH_PT - totalGridW) / 2f
        val marginY = (A4_HEIGHT_PT - totalGridH) / 2f

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
        }

        var pageNumber = 1
        chunks.forEachIndexed { batchIdx, batchIndices ->
            // 1) Page RECTO
            val rectoPageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageNumber++).create()
            val rectoPage = doc.startPage(rectoPageInfo)
            rectoPage.canvas.drawText(
                "$headerPrefix • Planche ${batchIdx + 1}/${chunks.size} — RECTO",
                marginX,
                marginY - 18f,
                headerPaint
            )
            batchIndices.forEachIndexed { slotIndex, itemIndex ->
                val row = slotIndex / COLS
                val col = slotIndex % COLS
                val x = marginX + col * (CR80_WIDTH_PT + GAP_X_PT)
                val y = marginY + row * (CR80_HEIGHT_PT + GAP_Y_PT)
                val rectoBmp = renderRectoAt(itemIndex)
                drawCardWithCropMarks(
                    rectoPage.canvas,
                    rectoBmp,
                    RectF(x, y, x + CR80_WIDTH_PT, y + CR80_HEIGHT_PT)
                )
                rectoBmp.recycle()
            }
            doc.finishPage(rectoPage)

            // 2) Page VERSO (alignée en miroir horizontal pour impression recto-verso bord long)
            val versoPageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageNumber++).create()
            val versoPage = doc.startPage(versoPageInfo)
            versoPage.canvas.drawText(
                "$headerPrefix • Planche ${batchIdx + 1}/${chunks.size} — VERSO (aligné recto-verso)",
                marginX,
                marginY - 18f,
                headerPaint
            )
            batchIndices.forEachIndexed { slotIndex, itemIndex ->
                val row = slotIndex / COLS
                val col = slotIndex % COLS
                val mirroredCol = (COLS - 1) - col
                val x = marginX + mirroredCol * (CR80_WIDTH_PT + GAP_X_PT)
                val y = marginY + row * (CR80_HEIGHT_PT + GAP_Y_PT)
                val versoBmp = renderVersoAt(itemIndex)
                drawCardWithCropMarks(
                    versoPage.canvas,
                    versoBmp,
                    RectF(x, y, x + CR80_WIDTH_PT, y + CR80_HEIGHT_PT)
                )
                versoBmp.recycle()
            }
            doc.finishPage(versoPage)
        }

        val outFile = File(exportsDir, outFileName)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        outFile
    }

    private suspend fun generateSinglePngsInternal(
        baseName: String,
        renderRecto: () -> Bitmap,
        renderVerso: () -> Bitmap
    ): Pair<File, File> = withContext(Dispatchers.IO) {
        val rectoFile = File(exportsDir, "${baseName}_recto.png")
        val versoFile = File(exportsDir, "${baseName}_verso.png")

        val recto = renderRecto()
        val verso = renderVerso()

        FileOutputStream(rectoFile).use { recto.compress(Bitmap.CompressFormat.PNG, 100, it) }
        recto.recycle()
        FileOutputStream(versoFile).use { verso.compress(Bitmap.CompressFormat.PNG, 100, it) }
        verso.recycle()
        rectoFile to versoFile
    }

    private suspend fun generatePngZipInternal(
        zipFileName: String,
        totalCount: Int,
        entryPrefixAt: (Int) -> String,
        renderRectoAt: (Int) -> Bitmap,
        renderVersoAt: (Int) -> Bitmap
    ): File = withContext(Dispatchers.IO) {
        val zipFile = File(exportsDir, zipFileName)
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            for (index in 0 until totalCount) {
                val prefix = entryPrefixAt(index)
                val recto = renderRectoAt(index)
                val verso = renderVersoAt(index)

                zos.putNextEntry(ZipEntry("${prefix}_recto.png"))
                recto.compress(Bitmap.CompressFormat.PNG, 100, zos)
                zos.closeEntry()
                recto.recycle()

                zos.putNextEntry(ZipEntry("${prefix}_verso.png"))
                verso.compress(Bitmap.CompressFormat.PNG, 100, zos)
                zos.closeEntry()
                verso.recycle()
            }
        }
        zipFile
    }

    suspend fun copyFileToUri(sourceFile: File, targetUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            } ?: error("Impossible d'ouvrir le fichier de destination.")
            Unit
        }
    }

    fun shareFile(file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareMultipleFiles(files: List<File>, mimeType: String, title: String) {
        val uris = ArrayList(
            files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
        )
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun drawCardWithCropMarks(canvas: Canvas, cardBitmap: Bitmap, rect: RectF) {
        canvas.drawBitmap(cardBitmap, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

        val markPaint = Paint().apply {
            color = Color.parseColor("#334155")
            strokeWidth = 0.6f
        }
        val offset = 3f
        val markLen = 9f

        // Coin haut-gauche
        canvas.drawLine(rect.left - offset - markLen, rect.top, rect.left - offset, rect.top, markPaint)
        canvas.drawLine(rect.left, rect.top - offset - markLen, rect.left, rect.top - offset, markPaint)
        // Coin haut-droite
        canvas.drawLine(rect.right + offset, rect.top, rect.right + offset + markLen, rect.top, markPaint)
        canvas.drawLine(rect.right, rect.top - offset - markLen, rect.right, rect.top - offset, markPaint)
        // Coin bas-gauche
        canvas.drawLine(rect.left - offset - markLen, rect.bottom, rect.left - offset, rect.bottom, markPaint)
        canvas.drawLine(rect.left, rect.bottom + offset, rect.left, rect.bottom + offset + markLen, markPaint)
        // Coin bas-droite
        canvas.drawLine(rect.right + offset, rect.bottom, rect.right + offset + markLen, rect.bottom, markPaint)
        canvas.drawLine(rect.right, rect.bottom + offset, rect.right, rect.bottom + offset + markLen, markPaint)
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "export" }
    }
}
