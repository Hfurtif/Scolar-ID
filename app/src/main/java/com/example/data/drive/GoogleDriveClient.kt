package com.example.data.drive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class DriveAccountInfo(
    val email: String?,
    val displayName: String?
)

data class DriveFileMeta(
    val id: String,
    val name: String,
    val mimeType: String,
    val appProperties: Map<String, String> = emptyMap()
)

data class DriveSchoolFolders(
    val rootFolderId: String,
    val backupFolderId: String,
    val cardsFolderId: String,
    val teachersFolderId: String
)

/**
 * Client HTTP léger et en streaming pour Google Drive REST API v3 (scope drive.file).
 * Aucun fichier n'est chargé en mémoire via readBytes() : les envois utilisent setFixedLengthStreamingMode.
 */
class GoogleDriveClient {

    companion object {
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val DRIVE_ABOUT_URL = "https://www.googleapis.com/drive/v3/about?fields=user(displayName,emailAddress)"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
    }

    suspend fun fetchAccountInfo(accessToken: String): Result<DriveAccountInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openAuthorizedConnection(DRIVE_ABOUT_URL, "GET", accessToken)
            val json = readSuccessJson(conn)
            val userObj = json.optJSONObject("user")
            DriveAccountInfo(
                email = userObj?.optString("emailAddress")?.takeIf { it.isNotBlank() },
                displayName = userObj?.optString("displayName")?.takeIf { it.isNotBlank() }
            )
        }
    }

    suspend fun ensureSchoolFolderHierarchy(
        accessToken: String,
        schoolId: String,
        schoolName: String,
        cachedRootFolderId: String?
    ): Result<DriveSchoolFolders> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanSchoolName = schoolName.trim().ifBlank { "Mon École" }
            val desiredRootName = "Cartes scolaires – $cleanSchoolName"

            val rootFolder = resolveOrCreateRootFolder(
                accessToken = accessToken,
                schoolId = schoolId,
                desiredName = desiredRootName,
                cachedRootId = cachedRootFolderId
            )

            val children = listChildrenInternal(accessToken, rootFolder.id)
                .filter { it.mimeType == FOLDER_MIME }

            val backupFolder = findOrCreateSubfolder(
                accessToken = accessToken,
                parentId = rootFolder.id,
                existingFolders = children,
                desiredName = "Sauvegarde",
                role = "backup_folder"
            )
            val cardsFolder = findOrCreateSubfolder(
                accessToken = accessToken,
                parentId = rootFolder.id,
                existingFolders = children,
                desiredName = "Cartes",
                role = "cards_folder"
            )
            val teachersFolder = findOrCreateSubfolder(
                accessToken = accessToken,
                parentId = rootFolder.id,
                existingFolders = children,
                desiredName = "Enseignants",
                role = "teachers_folder"
            )

            DriveSchoolFolders(
                rootFolderId = rootFolder.id,
                backupFolderId = backupFolder.id,
                cardsFolderId = cardsFolder.id,
                teachersFolderId = teachersFolder.id
            )
        }
    }

    suspend fun listChildren(
        accessToken: String,
        folderId: String
    ): Result<List<DriveFileMeta>> = withContext(Dispatchers.IO) {
        runCatching {
            listChildrenInternal(accessToken, folderId)
        }
    }

    /**
     * Crée ou écrase un fichier dans Google Drive en streaming sans charger son contenu en RAM.
     */
    suspend fun upsertStreamingFile(
        accessToken: String,
        parentFolderId: String,
        existingFileId: String?,
        fileName: String,
        mimeType: String,
        localFile: File,
        appProperties: Map<String, String>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(localFile.exists() && localFile.isFile) {
                "Fichier local introuvable pour l'envoi Drive : ${localFile.name}"
            }

            val metadata = JSONObject().apply {
                put("name", fileName)
                put("mimeType", mimeType)
                if (existingFileId.isNullOrBlank()) {
                    put("parents", JSONArray().put(parentFolderId))
                }
                if (appProperties.isNotEmpty()) {
                    put("appProperties", JSONObject().apply {
                        appProperties.forEach { (k, v) -> put(k, v) }
                    })
                }
            }.toString()

            val boundary = "scolarid_${UUID.randomUUID().toString().replace("-", "")}"
            val headerPart = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadata).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Type: ").append(mimeType).append("\r\n\r\n")
            }.toByteArray(Charsets.UTF_8)
            val footerPart = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

            val fileLength = localFile.length()
            val totalLength = headerPart.size.toLong() + fileLength + footerPart.size.toLong()

            val url = if (!existingFileId.isNullOrBlank()) {
                val encodedId = URLEncoder.encode(existingFileId, "UTF-8")
                "$DRIVE_UPLOAD_URL/$encodedId?uploadType=multipart&fields=id"
            } else {
                "$DRIVE_UPLOAD_URL?uploadType=multipart&fields=id"
            }
            val method = if (!existingFileId.isNullOrBlank()) "PATCH" else "POST"

            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 20_000
                readTimeout = 60_000
                doOutput = true
                doInput = true
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
                setFixedLengthStreamingMode(totalLength)
            }

            BufferedOutputStream(conn.outputStream, 16 * 1024).use { out ->
                out.write(headerPart)
                val buffer = ByteArray(16 * 1024)
                BufferedInputStream(FileInputStream(localFile), 16 * 1024).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                }
                out.write(footerPart)
                out.flush()
            }

            val responseJson = readSuccessJson(conn)
            responseJson.optString("id").takeIf { it.isNotBlank() }
                ?: existingFileId
                ?: error("Identifiant de fichier non renvoyé par Google Drive.")
        }
    }

    suspend fun trashFile(accessToken: String, fileId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(fileId, "UTF-8")
            val conn = openAuthorizedConnection("$DRIVE_FILES_URL/$encodedId", "PATCH", accessToken).apply {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val payload = JSONObject().put("trashed", true).toString().toByteArray(Charsets.UTF_8)
            conn.outputStream.use { it.write(payload) }
            readSuccessJson(conn)
            Unit
        }
    }

    private fun resolveOrCreateRootFolder(
        accessToken: String,
        schoolId: String,
        desiredName: String,
        cachedRootId: String?
    ): DriveFileMeta {
        // 1. Vérifier l'ID en cache
        if (!cachedRootId.isNullOrBlank()) {
            val existing = getFileMetadata(accessToken, cachedRootId)
            if (existing != null) {
                if (existing.name != desiredName) {
                    renameFile(accessToken, existing.id, desiredName)
                    return existing.copy(name = desiredName)
                }
                return existing
            }
        }

        // 2. Rechercher par appProperties (évite les doublons même après réinstallation)
        val escapedSchoolId = escapeQueryValue(schoolId)
        val byPropertyQuery = "mimeType='$FOLDER_MIME' and trashed=false and appProperties has { key='scolaridRole' and value='school_root' } and appProperties has { key='schoolId' and value='$escapedSchoolId' }"
        val foundByProp = searchFilesInternal(accessToken, byPropertyQuery).firstOrNull()
        if (foundByProp != null) {
            if (foundByProp.name != desiredName) {
                renameFile(accessToken, foundByProp.id, desiredName)
                return foundByProp.copy(name = desiredName)
            }
            return foundByProp
        }

        // 3. Rechercher par nom exact dans Mon Drive
        val escapedName = escapeQueryValue(desiredName)
        val byNameQuery = "mimeType='$FOLDER_MIME' and trashed=false and 'root' in parents and name='$escapedName'"
        val foundByName = searchFilesInternal(accessToken, byNameQuery).firstOrNull()
        if (foundByName != null) {
            return foundByName
        }

        // 4. Créer le dossier racine
        return createFolder(
            accessToken = accessToken,
            parentId = null,
            name = desiredName,
            appProperties = mapOf(
                "scolaridRole" to "school_root",
                "schoolId" to schoolId
            )
        )
    }

    private fun findOrCreateSubfolder(
        accessToken: String,
        parentId: String,
        existingFolders: List<DriveFileMeta>,
        desiredName: String,
        role: String
    ): DriveFileMeta {
        val byRole = existingFolders.firstOrNull { it.appProperties["scolaridRole"] == role }
        if (byRole != null) {
            if (byRole.name != desiredName) {
                renameFile(accessToken, byRole.id, desiredName)
                return byRole.copy(name = desiredName)
            }
            return byRole
        }

        val byName = existingFolders.firstOrNull { it.name.equals(desiredName, ignoreCase = true) }
        if (byName != null) return byName

        return createFolder(
            accessToken = accessToken,
            parentId = parentId,
            name = desiredName,
            appProperties = mapOf("scolaridRole" to role)
        )
    }

    private fun createFolder(
        accessToken: String,
        parentId: String?,
        name: String,
        appProperties: Map<String, String>
    ): DriveFileMeta {
        val payload = JSONObject().apply {
            put("name", name)
            put("mimeType", FOLDER_MIME)
            if (!parentId.isNullOrBlank()) {
                put("parents", JSONArray().put(parentId))
            }
            if (appProperties.isNotEmpty()) {
                put("appProperties", JSONObject().apply {
                    appProperties.forEach { (k, v) -> put(k, v) }
                })
            }
        }.toString().toByteArray(Charsets.UTF_8)

        val conn = openAuthorizedConnection(
            "$DRIVE_FILES_URL?fields=id,name,mimeType,appProperties",
            "POST",
            accessToken
        ).apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        conn.outputStream.use { it.write(payload) }
        val json = readSuccessJson(conn)
        return parseFileMeta(json)
    }

    private fun renameFile(accessToken: String, fileId: String, newName: String) {
        val encodedId = URLEncoder.encode(fileId, "UTF-8")
        val payload = JSONObject().put("name", newName).toString().toByteArray(Charsets.UTF_8)
        val conn = openAuthorizedConnection("$DRIVE_FILES_URL/$encodedId?fields=id,name", "PATCH", accessToken).apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        conn.outputStream.use { it.write(payload) }
        readSuccessJson(conn)
    }

    private fun getFileMetadata(accessToken: String, fileId: String): DriveFileMeta? {
        val encodedId = URLEncoder.encode(fileId, "UTF-8")
        val conn = openAuthorizedConnection(
            "$DRIVE_FILES_URL/$encodedId?fields=id,name,mimeType,trashed,appProperties",
            "GET",
            accessToken
        )
        return try {
            val json = readSuccessJson(conn)
            if (json.optBoolean("trashed", false)) null else parseFileMeta(json)
        } catch (httpErr: DriveHttpException) {
            if (httpErr.statusCode == 404) null else throw httpErr
        }
    }

    private fun listChildrenInternal(accessToken: String, folderId: String): List<DriveFileMeta> {
        val escapedId = escapeQueryValue(folderId)
        val query = "'$escapedId' in parents and trashed=false"
        return searchFilesInternal(accessToken, query)
    }

    private fun searchFilesInternal(accessToken: String, query: String): List<DriveFileMeta> {
        val results = mutableListOf<DriveFileMeta>()
        var pageToken: String? = null
        do {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val tokenPart = if (!pageToken.isNullOrBlank()) {
                "&pageToken=${URLEncoder.encode(pageToken, "UTF-8")}"
            } else ""
            val url = "$DRIVE_FILES_URL?q=$encodedQuery&pageSize=100&fields=nextPageToken,files(id,name,mimeType,appProperties)$tokenPart"
            val conn = openAuthorizedConnection(url, "GET", accessToken)
            val json = readSuccessJson(conn)
            val arr = json.optJSONArray("files") ?: JSONArray()
            for (i in 0 until arr.length()) {
                results.add(parseFileMeta(arr.getJSONObject(i)))
            }
            pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() && it != "null" }
        } while (!pageToken.isNullOrBlank())
        return results
    }

    private fun parseFileMeta(obj: JSONObject): DriveFileMeta {
        val propsObj = obj.optJSONObject("appProperties")
        val props = mutableMapOf<String, String>()
        if (propsObj != null) {
            val keys = propsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                props[key] = propsObj.optString(key)
            }
        }
        return DriveFileMeta(
            id = obj.optString("id"),
            name = obj.optString("name"),
            mimeType = obj.optString("mimeType"),
            appProperties = props
        )
    }

    private fun openAuthorizedConnection(url: String, method: String, accessToken: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 30_000
            doInput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
    }

    private fun readSuccessJson(conn: HttpURLConnection): JSONObject {
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw DriveAuthHelper.mapDriveHttpError(code, body)
            }
            if (body.isBlank()) JSONObject() else JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun escapeQueryValue(value: String): String {
        return value.replace("\\", "\\\\").replace("'", "\\'")
    }
}
