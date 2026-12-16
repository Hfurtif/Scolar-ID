package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Gère le stockage interne sécurisé des médias (logo d'école, signature, photos d'élèves,
 * copies locales des listes importées et PDF générés en attente de synchronisation Drive)
 * ainsi que la création d'URI FileProvider pour la caméra.
 */
class MediaStorageManager(private val context: Context) {

    private val mediaRootDir: File
        get() = File(context.filesDir, "media").apply { mkdirs() }

    private val cameraCacheDir: File
        get() = File(context.cacheDir, "camera").apply { mkdirs() }

    private fun schoolFolderName(schoolId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(schoolId.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        return "school_$digest"
    }

    fun getSchoolMediaFile(schoolId: String, subFolder: String, fileName: String): File {
        val safeFolder = File(mediaRootDir, "${schoolFolderName(schoolId)}/$subFolder").apply { mkdirs() }
        return File(safeFolder, fileName)
    }

    fun createCameraCaptureUri(): Pair<Uri, File> {
        val tempFile = File(cameraCacheDir, "capture_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return uri to tempFile
    }

    /**
     * Décode une image depuis un URI en respectant son orientation EXIF et en limitant sa taille mémoire.
     */
    suspend fun decodeBitmapFromUri(uri: Uri, maxDimension: Int = 1400): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val srcWidth = boundsOptions.outWidth
            val srcHeight = boundsOptions.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) return@withContext null

            var sampleSize = 1
            while (srcWidth / sampleSize > maxDimension || srcHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            applyExifOrientation(decoded, orientation)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveSchoolBitmap(
        schoolId: String,
        subFolder: String,
        fileNamePrefix: String,
        bitmap: Bitmap,
        preserveTransparency: Boolean = false,
        previousPath: String? = null
    ): String = withContext(Dispatchers.IO) {
        val safeFolder = File(mediaRootDir, "${schoolFolderName(schoolId)}/$subFolder").apply { mkdirs() }
        val ext = if (preserveTransparency) "png" else "jpg"
        val file = File(safeFolder, "${fileNamePrefix}_${System.currentTimeMillis()}.$ext")
        FileOutputStream(file).use { out ->
            if (preserveTransparency) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } else {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
        }
        if (!previousPath.isNullOrBlank() && previousPath != file.absolutePath) {
            deleteFileIfOwned(previousPath)
        }
        file.absolutePath
    }

    /**
     * Copie un document (PDF/XLSX/CSV) ou un fichier exporté vers le stockage interne persistant
     * pour garantir son envoi vers Google Drive même en cas de connexion différée.
     */
    suspend fun copyUriToPersistentQueueFile(
        schoolId: String,
        uri: Uri,
        subFolder: String,
        targetFileName: String
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFilename(targetFileName)
            val dest = getSchoolMediaFile(schoolId, subFolder, "${System.currentTimeMillis()}_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            } ?: return@runCatching null
            dest.absolutePath
        }.getOrNull()
    }

    suspend fun copyFileToPersistentQueueFile(
        schoolId: String,
        sourceFile: File,
        subFolder: String,
        targetFileName: String
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFilename(targetFileName)
            val dest = getSchoolMediaFile(schoolId, subFolder, "${System.currentTimeMillis()}_$safeName")
            sourceFile.inputStream().use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
            dest.absolutePath
        }.getOrNull()
    }

    /**
     * Enregistre une photo brute importée en lot (recadrée automatiquement au ratio portrait 3:4 centré).
     */
    suspend fun saveBatchStudentPhoto(
        schoolId: String,
        matricule: String,
        uri: Uri,
        previousPath: String? = null
    ): String? = withContext(Dispatchers.IO) {
        val decoded = decodeBitmapFromUri(uri, maxDimension = 800) ?: return@withContext null
        val cropped = centerCropToRatio(decoded, targetAspect = 3f / 4f, targetWidth = 480, targetHeight = 640)
        if (cropped !== decoded) {
            decoded.recycle()
        }
        val safeMatricule = matricule.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        try {
            saveSchoolBitmap(
                schoolId = schoolId,
                subFolder = "students",
                fileNamePrefix = "stu_$safeMatricule",
                bitmap = cropped,
                preserveTransparency = false,
                previousPath = previousPath
            )
        } finally {
            cropped.recycle()
        }
    }

    fun deleteFileIfOwned(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.canonicalPath.startsWith(mediaRootDir.canonicalPath + File.separator)) {
                file.delete()
            }
        }
    }

    fun deleteSchoolDirectory(schoolId: String) {
        runCatching {
            val dir = File(mediaRootDir, schoolFolderName(schoolId))
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }

    fun loadBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "document.bin" }
    }

    private fun centerCropToRatio(source: Bitmap, targetAspect: Float, targetWidth: Int, targetHeight: Int): Bitmap {
        val srcW = source.width.toFloat()
        val srcH = source.height.toFloat()
        val srcAspect = srcW / srcH
        val cropW: Int
        val cropH: Int
        val cropX: Int
        val cropY: Int
        if (srcAspect > targetAspect) {
            cropH = source.height
            cropW = (cropH * targetAspect).toInt().coerceAtMost(source.width)
            cropX = ((source.width - cropW) / 2).coerceAtLeast(0)
            cropY = 0
        } else {
            cropW = source.width
            cropH = (cropW / targetAspect).toInt().coerceAtMost(source.height)
            cropX = 0
            cropY = ((source.height - cropH) / 2).coerceAtLeast(0)
        }
        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, targetWidth, targetHeight, true)
        if (scaled !== cropped) {
            cropped.recycle()
        }
        return scaled
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }
}
