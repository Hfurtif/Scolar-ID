package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.model.BackupSummary
import com.example.data.model.ClassroomEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import com.example.security.TempFileCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class BackupPasswordRequiredException :
    Exception("Cette sauvegarde est protégée par un mot de passe.")

class BackupWrongPasswordException :
    Exception("Mot de passe incorrect pour cette sauvegarde.")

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
        TempFileCleaner.deleteQuietly(tempRootDir)
    }
}

/**
 * Gère la création et la lecture d'archives de sauvegarde manuelle au format ZIP
 * (`ScolarID_<NomEcole>_YYYY-MM-DD.zip`) avec chiffrement optionnel AES-256 via Zip4j.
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
        teachers: List<TeacherEntity>,
        password: String? = null
    ): Result<Long> = withContext(Dispatchers.IO) {
        val tempZip = File(context.cacheDir, "backup_tmp_${UUID.randomUUID()}.zip")
        try {
            val exportedAt = writeBackupZipToFile(
                targetFile = tempZip,
                profile = profile,
                classrooms = classrooms,
                students = students,
                teachers = teachers,
                password = password
            )
            val outputStream = context.contentResolver.openOutputStream(targetUri)
                ?: error("Impossible d'ouvrir le fichier de destination.")
            outputStream.use { rawOut ->
                tempZip.inputStream().use { input -> input.copyTo(rawOut) }
            }
            Result.success(exportedAt)
        } catch (err: Exception) {
            Result.failure(err)
        } finally {
            TempFileCleaner.deleteQuietly(tempZip)
        }
    }

    suspend fun exportBackupToFile(
        targetFile: File,
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>,
        password: String? = null
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            targetFile.parentFile?.mkdirs()
            writeBackupZipToFile(
                targetFile = targetFile,
                profile = profile,
                classrooms = classrooms,
                students = students,
                teachers = teachers,
                password = password
            )
        }
    }

    private fun writeBackupZipToFile(
        targetFile: File,
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>,
        password: String?
    ): Long {
        if (targetFile.exists()) {
            targetFile.delete()
        }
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

        val cleanPassword = password?.takeIf { it.isNotEmpty() }?.toCharArray()
        val zipFile = if (cleanPassword != null) {
            ZipFile(targetFile, cleanPassword)
        } else {
            ZipFile(targetFile)
        }

        try {
            val baseParams = ZipParameters().apply {
                compressionMethod = CompressionMethod.DEFLATE
                if (cleanPassword != null) {
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                    aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                }
            }

            val jsonParams = ZipParameters(baseParams).apply {
                fileNameInZip = SchoolJsonSerializer.BACKUP_JSON_FILE_NAME
            }
            jsonPayload.toByteArray(Charsets.UTF_8).inputStream().use { stream ->
                zipFile.addStream(stream, jsonParams)
            }

            filesToPack.forEach { (entryPath, file) ->
                val fileParams = ZipParameters(baseParams).apply {
                    fileNameInZip = entryPath
                }
                zipFile.addFile(file, fileParams)
            }
        } finally {
            cleanPassword?.fill('\u0000')
            runCatching { zipFile.close() }
        }

        return exportedAt
    }

    suspend fun inspectBackupZip(
        sourceUri: Uri,
        password: String? = null
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        val tempArchive = File(context.cacheDir, "restore_tmp_${UUID.randomUUID()}.zip")
        try {
            copyUriToTempFile(sourceUri, tempArchive)

            val probe = ZipFile(tempArchive)
            val encrypted = probe.isEncrypted
            probe.close()

            if (encrypted && password.isNullOrEmpty()) {
                return@withContext Result.failure(BackupPasswordRequiredException())
            }

            val passwordChars = password?.takeIf { it.isNotEmpty() }?.toCharArray()
            val zipFile = if (passwordChars != null) {
                ZipFile(tempArchive, passwordChars)
            } else {
                ZipFile(tempArchive)
            }

            try {
                val headers = zipFile.fileHeaders
                val jsonHeader = headers.firstOrNull { header ->
                    if (header.isDirectory) return@firstOrNull false
                    val clean = header.fileName.replace('\\', '/').trimStart('/')
                    clean == SchoolJsonSerializer.BACKUP_JSON_FILE_NAME ||
                        clean == SchoolJsonSerializer.LEGACY_JSON_FILE_NAME
                } ?: error("Ce fichier ZIP ne contient pas de sauvegarde ScolarID valide.")

                val rawJson = try {
                    zipFile.getInputStream(jsonHeader).use { it.readBytes().toString(Charsets.UTF_8) }
                } catch (ze: ZipException) {
                    if (isWrongPasswordError(ze)) {
                        return@withContext Result.failure(BackupWrongPasswordException())
                    }
                    throw ze
                }

                val imageEntryCount = headers.count { header ->
                    if (header.isDirectory) return@count false
                    val clean = header.fileName.replace('\\', '/').trimStart('/')
                    clean.startsWith("media/students/") || clean.startsWith("media/teachers/")
                }

                val data = SchoolJsonSerializer.deserializeLocalBackup(rawJson, targetSchoolId = "preview")
                    ?: error("Le contenu JSON de cette sauvegarde est invalide ou corrompu.")

                val photosDeclared = data.studentPhotoZipEntries.size + data.teacherPhotoZipEntries.size
                Result.success(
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
                )
            } finally {
                passwordChars?.fill('\u0000')
                runCatching { zipFile.close() }
            }
        } catch (err: ZipException) {
            if (isWrongPasswordError(err)) {
                Result.failure(BackupWrongPasswordException())
            } else {
                Result.failure(IllegalStateException("Impossible de lire cette archive ZIP."))
            }
        } catch (err: Exception) {
            Result.failure(err)
        } finally {
            TempFileCleaner.deleteQuietly(tempArchive)
        }
    }

    suspend fun extractBackupZip(
        sourceUri: Uri,
        targetSchoolId: String,
        password: String? = null
    ): Result<ExtractedBackupPackage> = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "restore_tmp_${UUID.randomUUID()}").apply { mkdirs() }
        val tempArchive = File(context.cacheDir, "restore_tmp_${UUID.randomUUID()}.zip")
        try {
            copyUriToTempFile(sourceUri, tempArchive)

            val probe = ZipFile(tempArchive)
            val encrypted = probe.isEncrypted
            probe.close()

            if (encrypted && password.isNullOrEmpty()) {
                throw BackupPasswordRequiredException()
            }

            val passwordChars = password?.takeIf { it.isNotEmpty() }?.toCharArray()
            val zipFile = if (passwordChars != null) {
                ZipFile(tempArchive, passwordChars)
            } else {
                ZipFile(tempArchive)
            }

            val canonicalRoot = tempDir.canonicalPath + File.separator
            val buffer = ByteArray(8192)
            var jsonRaw: String? = null

            try {
                val headers = zipFile.fileHeaders
                for (header in headers) {
                    if (header.isDirectory) continue
                    val cleanEntryName = header.fileName.replace('\\', '/').trimStart('/')
                    val outFile = File(tempDir, cleanEntryName)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                        error("Chemin non autorisé dans l'archive.")
                    }
                    if (cleanEntryName == SchoolJsonSerializer.BACKUP_JSON_FILE_NAME ||
                        cleanEntryName == SchoolJsonSerializer.LEGACY_JSON_FILE_NAME
                    ) {
                        jsonRaw = zipFile.getInputStream(header).use { it.readBytes().toString(Charsets.UTF_8) }
                    } else if (cleanEntryName.startsWith("media/")) {
                        outFile.parentFile?.mkdirs()
                        zipFile.getInputStream(header).use { input ->
                            FileOutputStream(outFile).use { fos ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    fos.write(buffer, 0, read)
                                }
                            }
                        }
                    }
                }
            } catch (ze: ZipException) {
                if (isWrongPasswordError(ze)) {
                    throw BackupWrongPasswordException()
                }
                throw IllegalStateException("Impossible d'extraire cette archive ZIP.")
            } finally {
                passwordChars?.fill('\u0000')
                runCatching { zipFile.close() }
            }

            val rawJson = jsonRaw
                ?: error("Archive invalide : fichier ${SchoolJsonSerializer.BACKUP_JSON_FILE_NAME} manquant.")
            val parsed = SchoolJsonSerializer.deserializeLocalBackup(rawJson, targetSchoolId = targetSchoolId)
                ?: error("Impossible de lire les données de l'école dans cette sauvegarde.")

            Result.success(ExtractedBackupPackage(tempRootDir = tempDir, data = parsed))
        } catch (err: Exception) {
            TempFileCleaner.deleteQuietly(tempDir)
            Result.failure(err)
        } finally {
            TempFileCleaner.deleteQuietly(tempArchive)
        }
    }

    private fun copyUriToTempFile(sourceUri: Uri, targetFile: File) {
        val inputStream = context.contentResolver.openInputStream(sourceUri)
            ?: error("Impossible d'ouvrir l'archive sélectionnée.")
        inputStream.use { rawIn ->
            FileOutputStream(targetFile).use { rawOut ->
                rawIn.copyTo(rawOut)
            }
        }
    }

    private fun isWrongPasswordError(err: ZipException): Boolean {
        return err.type == ZipException.Type.WRONG_PASSWORD ||
            err.message?.contains("wrong password", ignoreCase = true) == true ||
            err.message?.contains("empty or null password", ignoreCase = true) == true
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
