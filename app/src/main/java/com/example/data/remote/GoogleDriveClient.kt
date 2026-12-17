package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class DriveUnauthorizedException(message: String) : IOException(message)

class DriveQuotaExceededException(message: String) : IOException(message)

data class DriveFolderHierarchy(
    val rootFolderId: String,
    val logoFolderId: String,
    val classesFolderId: String,
    val studentsFolderId: String,
    val teachersFolderId: String,
    val photosFolderId: String,
    val cardsPdfFolderId: String
) {
    fun folderIdForSubfolder(subfolderName: String): String = when (subfolderName) {
        SUBFOLDER_LOGO -> logoFolderId
        SUBFOLDER_CLASSES -> classesFolderId
        SUBFOLDER_STUDENTS -> studentsFolderId
        SUBFOLDER_TEACHERS -> teachersFolderId
        SUBFOLDER_PHOTOS -> photosFolderId
        SUBFOLDER_CARDS_PDF -> cardsPdfFolderId
        else -> rootFolderId
    }

    companion object {
        const val ROOT_FOLDER_NAME = "Cartes scolaires"
        const val SUBFOLDER_LOGO = "Logo"
        const val SUBFOLDER_CLASSES = "Classes"
        const val SUBFOLDER_STUDENTS = "Élèves"
        const val SUBFOLDER_TEACHERS = "Enseignants"
        const val SUBFOLDER_PHOTOS = "Photos"
        const val SUBFOLDER_CARDS_PDF = "Cartes PDF"
    }
}

/**
 * Client REST Google Drive v3 minimaliste fonctionnant uniquement avec le scope `drive.file`,
 * avec envoi en streaming (sans readBytes), suppression distante et distinction des erreurs 403 quota.
 */
class GoogleDriveClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val FILES_ENDPOINT = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD_ENDPOINT = "https://www.googleapis.com/upload/drive/v3/files"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private const val STREAM_BUFFER_SIZE = 16 * 1024
    }

    suspend fun ensureFolderHierarchy(accessToken: String): DriveFolderHierarchy =
        withContext(Dispatchers.IO) {
            val rootId = findOrCreateFolder(
                accessToken = accessToken,
                name = DriveFolderHierarchy.ROOT_FOLDER_NAME,
                parentId = "root"
            )
            val logoId = findOrCreateFolder(accessToken, DriveFolderHierarchy.SUBFOLDER_LOGO, rootId)
            val classesId = findOrCreateFolder(accessToken, DriveFolderHierarchy.SUBFOLDER_CLASSES, rootId)
            val studentsId = findOrCreateFolder(accessToken, DriveFolderHierarchy.SUBFOLDER_STUDENTS, rootId)
            val teachersId = findOrCreateFolder(accessToken, DriveFolderHierarchy.SUBFOLDER_TEACHERS, rootId)
            val photosId = findOrCreateFolder(accessToken, DriveFolderHierarchy.SUBFOLDER_PHOTOS, rootId)
            val cardsPdfId = findOrCreateFolder(accessToken, DriveFolderHierarchy.SUBFOLDER_CARDS_PDF, rootId)

            DriveFolderHierarchy(
                rootFolderId = rootId,
                logoFolderId = logoId,
                classesFolderId = classesId,
                studentsFolderId = studentsId,
                teachersFolderId = teachersId,
                photosFolderId = photosId,
                cardsPdfFolderId = cardsPdfId
            )
        }

    suspend fun findFileInFolder(
        accessToken: String,
        parentFolderId: String,
        fileName: String
    ): String? = withContext(Dispatchers.IO) {
        val escapedName = escapeQueryValue(fileName)
        val query =
            "name = '$escapedName' and '$parentFolderId' in parents and trashed = false and mimeType != '$FOLDER_MIME'"
        searchFirstId(accessToken, query)
    }

    suspend fun upsertJsonFile(
        accessToken: String,
        existingFileId: String?,
        parentFolderId: String,
        fileName: String,
        jsonContent: String
    ): String = withContext(Dispatchers.IO) {
        val bytes = jsonContent.toByteArray(Charsets.UTF_8)
        upsertContent(
            accessToken = accessToken,
            existingFileId = existingFileId,
            parentFolderId = parentFolderId,
            fileName = fileName,
            mimeType = "application/json",
            bytes = bytes,
            localFile = null
        )
    }

    suspend fun uploadLocalFile(
        accessToken: String,
        existingFileId: String?,
        parentFolderId: String,
        remoteFileName: String,
        mimeType: String,
        localFile: File
    ): String = withContext(Dispatchers.IO) {
        upsertContent(
            accessToken = accessToken,
            existingFileId = existingFileId,
            parentFolderId = parentFolderId,
            fileName = remoteFileName,
            mimeType = mimeType,
            bytes = null,
            localFile = localFile
        )
    }

    suspend fun deleteFile(
        accessToken: String,
        fileId: String
    ): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$FILES_ENDPOINT/$fileId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 404) return@withContext true
            val raw = response.body?.string().orEmpty()
            checkDriveResponseErrors(response, raw)
            if (!response.isSuccessful) {
                throw IOException("Erreur suppression Drive (${response.code}) : $raw")
            }
            true
        }
    }

    suspend fun downloadText(accessToken: String, fileId: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$FILES_ENDPOINT/$fileId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                val errBody = response.body?.string().orEmpty()
                checkDriveResponseErrors(response, errBody)
            }
            if (!response.isSuccessful) {
                throw IOException("Erreur téléchargement Drive (${response.code})")
            }
            response.body?.string() ?: ""
        }
    }

    suspend fun downloadToFile(
        accessToken: String,
        fileId: String,
        destinationFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        destinationFile.parentFile?.mkdirs()
        val request = Request.Builder()
            .url("$FILES_ENDPOINT/$fileId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                val errBody = response.body?.string().orEmpty()
                checkDriveResponseErrors(response, errBody)
            }
            if (response.code == 404) return@withContext false
            if (!response.isSuccessful) {
                throw IOException("Erreur téléchargement média Drive (${response.code})")
            }
            val body = response.body ?: return@withContext false
            body.byteStream().use { input ->
                FileOutputStream(destinationFile).use { output ->
                    input.copyTo(output)
                }
            }
            true
        }
    }

    private fun findOrCreateFolder(
        accessToken: String,
        name: String,
        parentId: String
    ): String {
        val escapedName = escapeQueryValue(name)
        val query =
            "name = '$escapedName' and '$parentId' in parents and mimeType = '$FOLDER_MIME' and trashed = false"
        val existingId = searchFirstId(accessToken, query)
        if (!existingId.isNullOrBlank()) return existingId

        val metadata = JSONObject().apply {
            put("name", name)
            put("mimeType", FOLDER_MIME)
            put("parents", JSONArray().apply { put(parentId) })
        }
        val request = Request.Builder()
            .url("$FILES_ENDPOINT?fields=id,name")
            .header("Authorization", "Bearer $accessToken")
            .post(metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            checkDriveResponseErrors(response, raw)
            if (!response.isSuccessful) {
                throw IOException("Impossible de créer le dossier « $name » (${response.code}) : $raw")
            }
            return JSONObject(raw).getString("id")
        }
    }

    private fun searchFirstId(accessToken: String, query: String): String? {
        val url = FILES_ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name,modifiedTime)")
            .addQueryParameter("pageSize", "5")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            checkDriveResponseErrors(response, raw)
            if (!response.isSuccessful) {
                throw IOException("Erreur recherche Drive (${response.code}) : $raw")
            }
            val files = JSONObject(raw).optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            return files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
        }
    }

    private fun upsertContent(
        accessToken: String,
        existingFileId: String?,
        parentFolderId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray?,
        localFile: File?
    ): String {
        val resolvedExistingId = existingFileId ?: findFileInFolderSync(accessToken, parentFolderId, fileName)

        if (!resolvedExistingId.isNullOrBlank()) {
            val patchResult = executeMultipartUpload(
                accessToken = accessToken,
                url = "$UPLOAD_ENDPOINT/$resolvedExistingId?uploadType=multipart&fields=id,name",
                method = "PATCH",
                metadata = JSONObject().apply {
                    put("name", fileName)
                    put("mimeType", mimeType)
                },
                mimeType = mimeType,
                bytes = bytes,
                localFile = localFile
            )
            if (patchResult != null) return patchResult
        }

        val postResult = executeMultipartUpload(
            accessToken = accessToken,
            url = "$UPLOAD_ENDPOINT?uploadType=multipart&fields=id,name",
            method = "POST",
            metadata = JSONObject().apply {
                put("name", fileName)
                put("mimeType", mimeType)
                put("parents", JSONArray().apply { put(parentFolderId) })
            },
            mimeType = mimeType,
            bytes = bytes,
            localFile = localFile
        )
        return postResult ?: throw IOException("Échec de l'envoi vers Google Drive pour $fileName.")
    }

    private fun findFileInFolderSync(
        accessToken: String,
        parentFolderId: String,
        fileName: String
    ): String? {
        val escapedName = escapeQueryValue(fileName)
        val query =
            "name = '$escapedName' and '$parentFolderId' in parents and trashed = false and mimeType != '$FOLDER_MIME'"
        return searchFirstId(accessToken, query)
    }

    private fun executeMultipartUpload(
        accessToken: String,
        url: String,
        method: String,
        metadata: JSONObject,
        mimeType: String,
        bytes: ByteArray?,
        localFile: File?
    ): String? {
        val boundary = "scolarid_${UUID.randomUUID()}"
        val partHeader = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString())
            append("\r\n--$boundary\r\n")
            append("Content-Type: $mimeType\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        val partFooter = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        val contentType = "multipart/related; boundary=$boundary".toMediaType()
        val requestBody: RequestBody = if (localFile != null) {
            object : RequestBody() {
                override fun contentType(): MediaType = contentType
                override fun contentLength(): Long =
                    partHeader.size.toLong() + localFile.length() + partFooter.size.toLong()

                override fun writeTo(sink: BufferedSink) {
                    sink.write(partHeader)
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    FileInputStream(localFile).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            sink.write(buffer, 0, read)
                        }
                    }
                    sink.write(partFooter)
                }
            }
        } else {
            val payload = bytes ?: ByteArray(0)
            object : RequestBody() {
                override fun contentType(): MediaType = contentType
                override fun contentLength(): Long =
                    partHeader.size.toLong() + payload.size.toLong() + partFooter.size.toLong()

                override fun writeTo(sink: BufferedSink) {
                    sink.write(partHeader)
                    sink.write(payload)
                    sink.write(partFooter)
                }
            }
        }

        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")

        if (method == "PATCH") builder.patch(requestBody) else builder.post(requestBody)

        client.newCall(builder.build()).execute().use { response ->
            if (method == "PATCH" && response.code == 404) {
                return null
            }
            val raw = response.body?.string().orEmpty()
            checkDriveResponseErrors(response, raw)
            if (!response.isSuccessful) {
                throw IOException("Erreur envoi Drive (${response.code}) : $raw")
            }
            return JSONObject(raw).getString("id")
        }
    }

    private fun checkDriveResponseErrors(response: Response, rawBody: String) {
        val code = response.code
        if (code == 401) {
            throw DriveUnauthorizedException("Session Google Drive expirée (401 : ${response.message}).")
        }
        if (code == 403) {
            val (reason, apiMessage) = extractDriveErrorDetails(rawBody)
            val combined = "$reason $apiMessage".lowercase(Locale.ROOT)
            val isQuotaOrRate = combined.contains("quota") ||
                combined.contains("ratelimit") ||
                combined.contains("user_rate_limit") ||
                combined.contains("dailylimit") ||
                combined.contains("storage")
            if (isQuotaOrRate) {
                throw DriveQuotaExceededException(
                    "Quota Google Drive ou limite de requêtes dépassé ($reason). Libérez de l'espace ou réessayez plus tard."
                )
            }
            throw DriveUnauthorizedException(
                "Accès Google Drive refusé (403 : ${apiMessage.ifBlank { response.message }})."
            )
        }
    }

    private fun extractDriveErrorDetails(rawBody: String): Pair<String, String> {
        if (rawBody.isBlank()) return "" to ""
        return runCatching {
            val errorObj = JSONObject(rawBody).optJSONObject("error") ?: return "" to ""
            val message = errorObj.optString("message")
            val errors = errorObj.optJSONArray("errors")
            val reason = if (errors != null && errors.length() > 0) {
                errors.getJSONObject(0).optString("reason")
            } else ""
            reason to message
        }.getOrDefault("" to "")
    }

    private fun escapeQueryValue(raw: String): String {
        return raw.replace("\\", "\\\\").replace("'", "\\'")
    }
}
