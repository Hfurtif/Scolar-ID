package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.model.BackupSummary
import com.example.data.model.ClassroomEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ExtractedBackupPackage(
    val tempRootDir: File,
    val data: LocalSchoolBackupData
) {
    fun resolveMediaFile(entryPath: String?): File? {
        if (entryPath.isNullOrBlank()) return null
        val candidate = File(tempRootDir, entryPath)
        val rootCanonical = tempRootDir.canonicalPath + File.separator
        return runCatching {
            if (candidate.canonicalPath.startsWith(rootCanonical) && candidate.exists() && candidate.isFile) {
                candidate
            } else {
                null
            }
        }.getOrNull()
    }

    fun cleanup() {
        runCatching { tempRootDir.deleteRecursively() }
    }
}

/**
 * Gère la création et la lecture d'archives de sauvegarde manuelle au format ZIP
 * (`ScolarID_<NomEcole>_YYYY-MM-DD.zip`) contenant toutes les données JSON ainsi que
 * le logo, la signature et les photos des élèves et enseignants.
 */
class LocalBackupManager(private val context: Context) {

    fun buildDefaultBackupFileName(schoolName: String, nowMillis: Long = System.currentTimeMillis()): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(nowMillis))
        val normalized = Normalizer.normalize(schoolName.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val safeSchool = normalized
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "Ecole" }
        return "ScolarID_${safeSchool}_$dateStr.zip"
    }

    suspend fun exportBackupToUri(
        targetUri: Uri,
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val outputStream = context.contentResolver.openOutputStream(targetUri)
                ?: error("Impossible d'ouvrir le fichier de destination.")
            outputStream.use { rawOut ->
                writeBackupZipToStream(
                    rawOut = rawOut,
                    profile = profile,
                    classrooms = classrooms,
                    students = students,
                    teachers = teachers
                )
            }
        }
    }

    suspend fun exportBackupToFile(
        targetFile: File,
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            targetFile.parentFile?.mkdirs()
            FileOutputStream(targetFile).use { rawOut ->
                writeBackupZipToStream(
                    rawOut = rawOut,
                    profile = profile,
                    classrooms = classrooms,
                    students = students,
                    teachers = teachers
                )
            }
        }
    }

    private fun writeBackupZipToStream(
        rawOut: java.io.OutputStream,
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>
    ): Long {
        val exportedAt = System.currentTimeMillis()
        val filesToPack = mutableListOf<Pair<String, File>>()

        val logoFile = profile.logoPath?.let(::File)?.takeIf { it.exists() && it.isFile }
        val logoEntry = logoFile?.let { file ->
            val ext = safeImageExtension(file)
            "media/logo.$ext".also { entry -> filesToPack.add(entry to file) }
        }

        val signatureFile = profile.signaturePath?.let(::File)?.takeIf { it.exists() && it.isFile }
        val signatureEntry = signatureFile?.let { file ->
            val ext = safeImageExtension(file)
            "media/signature.$ext".also { entry -> filesToPack.add(entry to file) }
        }

        val buildingFile = profile.buildingPhotoPath?.let(::File)?.takeIf { it.exists() && it.isFile }
        val buildingEntry = buildingFile?.let { file ->
            val ext = safeImageExtension(file)
            "media/building.$ext".also { entry -> filesToPack.add(entry to file) }
        }

        val studentPhotoEntries = mutableMapOf<String, String>()
        students.forEach { student ->
            val photoFile = student.photoPath?.let(::File)?.takeIf { it.exists() && it.isFile }
            if (photoFile != null) {
                val ext = safeImageExtension(photoFile)
                val safeId = sanitizeId(student.id)
                val entry = "media/students/$safeId.$ext"
                studentPhotoEntries[student.id] = entry
                filesToPack.add(entry to photoFile)
            }
        }

        val teacherPhotoEntries = mutableMapOf<String, String>()
        teachers.forEach { teacher ->
            val photoFile = teacher.photoPath?.let(::File)?.takeIf { it.exists() && it.isFile }
            if (photoFile != null) {
                val ext = safeImageExtension(photoFile)
                val safeId = sanitizeId(teacher.id)
                val entry = "media/teachers/$safeId.$ext"
                teacherPhotoEntries[teacher.id] = entry
                filesToPack.add(entry to photoFile)
            }
        }

        val jsonPayload = SchoolJsonSerializer.serializeLocalBackup(
            profile = profile,
            classrooms = classrooms,
            students = students,
            teachers = teachers,
            exportedAt = exportedAt,
            logoZipEntry = logoEntry,
            signatureZipEntry = signatureEntry,
            buildingPhotoZipEntry = buildingEntry,
            studentPhotoZipEntries = studentPhotoEntries,
            teacherPhotoZipEntries = teacherPhotoEntries
        )

        ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
            zos.putNextEntry(ZipEntry(SchoolJsonSerializer.BACKUP_JSON_FILE_NAME))
            zos.write(jsonPayload.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val buffer = ByteArray(8192)
            filesToPack.forEach { (entryPath, file) ->
                zos.putNextEntry(ZipEntry(entryPath))
                file.inputStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        zos.write(buffer, 0, read)
                    }
                }
                zos.closeEntry()
            }
        }
        return exportedAt
    }

    suspend fun inspectBackupZip(sourceUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val inputStream = context.contentResolver.openInputStream(sourceUri)
                ?: error("Impossible d'ouvrir l'archive sélectionnée.")

            var jsonString: String? = null
            var imageEntryCount = 0

            inputStream.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = entry.name.replace('\\', '/')
                            if (name == SchoolJsonSerializer.BACKUP_JSON_FILE_NAME ||
                                name == SchoolJsonSerializer.LEGACY_JSON_FILE_NAME
                            ) {
                                jsonString = zis.readBytes().toString(Charsets.UTF_8)
                            } else if (name.startsWith("media/students/") || name.startsWith("media/teachers/")) {
                                imageEntryCount++
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            val rawJson = jsonString
                ?: error("Ce fichier ZIP ne contient pas de sauvegarde ScolarID valide.")
            val data = SchoolJsonSerializer.deserializeLocalBackup(rawJson, targetSchoolId = "preview")
                ?: error("Le contenu JSON de cette sauvegarde est invalide ou corrompu.")

            val photosDeclared = data.studentPhotoZipEntries.size + data.teacherPhotoZipEntries.size
            BackupSummary(
                schoolName = data.profile.name.ifBlank { "Établissement sans nom" },
                academicYear = data.profile.academicYear,
                classroomCount = data.classrooms.size,
                studentCount = data.students.size,
                teacherCount = data.teachers.size,
                exportedAt = data.exportedAt,
                hasLogo = !data.logoZipEntry.isNullOrBlank(),
                hasSignature = !data.signatureZipEntry.isNullOrBlank(),
                photoCount = photosDeclared.coerceAtLeast(imageEntryCount)
            )
        }
    }

    suspend fun extractBackupZip(
        sourceUri: Uri,
        targetSchoolId: String
    ): Result<ExtractedBackupPackage> = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "restore_tmp_${UUID.randomUUID()}").apply { mkdirs() }
        runCatching {
            val inputStream = context.contentResolver.openInputStream(sourceUri)
                ?: error("Impossible d'ouvrir l'archive de sauvegarde.")
            val canonicalRoot = tempDir.canonicalPath + File.separator
            val buffer = ByteArray(8192)
            var jsonRaw: String? = null

            inputStream.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val cleanEntryName = entry.name.replace('\\', '/').trimStart('/')
                            val outFile = File(tempDir, cleanEntryName)
                            if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                                error("Chemin non autorisé dans l'archive : $cleanEntryName")
                            }
                            if (cleanEntryName == SchoolJsonSerializer.BACKUP_JSON_FILE_NAME ||
                                cleanEntryName == SchoolJsonSerializer.LEGACY_JSON_FILE_NAME
                            ) {
                                jsonRaw = zis.readBytes().toString(Charsets.UTF_8)
                            } else if (cleanEntryName.startsWith("media/")) {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    while (true) {
                                        val read = zis.read(buffer)
                                        if (read <= 0) break
                                        fos.write(buffer, 0, read)
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            val rawJson = jsonRaw
                ?: error("Archive invalide : fichier ${SchoolJsonSerializer.BACKUP_JSON_FILE_NAME} manquant.")
            val parsed = SchoolJsonSerializer.deserializeLocalBackup(rawJson, targetSchoolId = targetSchoolId)
                ?: error("Impossible de lire les données de l'école dans cette sauvegarde.")

            ExtractedBackupPackage(tempRootDir = tempDir, data = parsed)
        }.onFailure {
            runCatching { tempDir.deleteRecursively() }
        }
    }

    private fun safeImageExtension(file: File): String {
        return file.extension.lowercase(Locale.ROOT)
            .takeIf { it in setOf("png", "jpg", "jpeg", "webp") }
            ?: "jpg"
    }

    private fun sanitizeId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item" }
    }
}
