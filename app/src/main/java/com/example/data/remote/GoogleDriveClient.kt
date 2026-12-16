package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class DriveUnauthorizedException(message: String) : IOException(message)

data class DriveFolderHierarchy(
    val rootFolderId: String,
    val logoFolderId: String,
    val classesFolderId: String,
    val studentsFolderId: String,
    val photosFolderId: String,
    val cardsPdfFolderId: String
) {
    fun folderIdForSubfolder(subfolderName: String): String = when (subfolderName) {
        SUBFOLDER_LOGO -> logoFolderId
        SUBFOLDER_CLASSES -> classesFolderId
        SUBFOLDER_STUDENTS -> studentsFolderId
        SUBFOLDER_PHOTOS -> photosFolderId
        SUBFOLDER_CARDS_PDF -> cardsPdfFolderId
        else -> rootFolderId
    }

    companion object {
        const val ROOT_FOLDER_NAME = "Cartes scolaires"
        const val SUBFOLDER_LOGO = "Logo"
        const val SUBFOLDER_CLASSES = "Classes"
        const val SUBFOLDER_STUDENTS = "Élèves"
        const val SUBFOLDER_PHOTOS = "Photos"
        const val SUBFOLDER_CARDS_PDF = "Cartes PDF"
    }
}

/**
 * Client REST Google Drive v3 minimaliste fonctionnant uniquement avec le scope `drive.file`.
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
            val photosId = findOrCreateFolder(accessToken, DriveFolderHierarchy.SUBFOLDER_PHOTOS, rootId)
            val cardsPdfId = findOrCreateFolder(accessToken, DriveFolderHierarchy.SUBFOLDER_CARDS_PDF, rootId)

            DriveFolderHierarchy(
                rootFolderId = rootId,
                logoFolderId = logoId,
                classesFolderId = classesId,
                studentsFolderId = studentsId,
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
        upsertBytes(
            accessToken = accessToken,
            existingFileId = existingFileId,
            parentFolderId = parentFolderId,
            fileName = fileName,
            mimeType = "application/json",
            bytes = bytes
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
        val bytes = localFile.readBytes()
        upsertBytes(
            accessToken = accessToken,
            existingFileId = existingFileId,
            parentFolderId = parentFolderId,
            fileName = remoteFileName,
            mimeType = mimeType,
            bytes = bytes
        )
    }

    suspend fun downloadText(accessToken: String, fileId: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$FILES_ENDPOINT/$fileId?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            checkAuthErrors(response.code, response.message)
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
            checkAuthErrors(response.code, response.message)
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
            checkAuthErrors(response.code, response.message)
            val raw = response.body?.string().orEmpty()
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
            checkAuthErrors(response.code, response.message)
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Erreur recherche Drive (${response.code}) : $raw")
            }
            val files = JSONObject(raw).optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            return files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
        }
    }

    private fun upsertBytes(
        accessToken: String,
        existingFileId: String?,
        parentFolderId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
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
                bytes = bytes
            )
            if (patchResult != null) return patchResult
            // Si 404 (supprimé manuellement du Drive), recréer via POST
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
            bytes = bytes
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
        bytes: ByteArray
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

        val fullBody = ByteArray(partHeader.size + bytes.size + partFooter.size)
        System.arraycopy(partHeader, 0, fullBody, 0, partHeader.size)
        System.arraycopy(bytes, 0, fullBody, partHeader.size, bytes.size)
        System.arraycopy(partFooter, 0, fullBody, partHeader.size + bytes.size, partFooter.size)

        val requestBody = fullBody.toRequestBody("multipart/related; boundary=$boundary".toMediaType())
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")

        if (method == "PATCH") builder.patch(requestBody) else builder.post(requestBody)

        client.newCall(builder.build()).execute().use { response ->
            checkAuthErrors(response.code, response.message)
            if (method == "PATCH" && response.code == 404) {
                return null
            }
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Erreur envoi Drive (${response.code}) : $raw")
            }
            return JSONObject(raw).getString("id")
        }
    }

    private fun checkAuthErrors(code: Int, message: String) {
        if (code == 401 || code == 403) {
            throw DriveUnauthorizedException("Session Google Drive expirée ou non autorisée ($code : $message).")
        }
    }

    private fun escapeQueryValue(raw: String): String {
        return raw.replace("\\", "\\\\").replace("'", "\\'")
    }
}
