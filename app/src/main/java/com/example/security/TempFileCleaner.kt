package com.example.security

import android.content.Context
import java.io.File

/**
 * Supprime les fichiers temporaires (exports, copies de sauvegarde, caches d'extraction)
 * au démarrage de l'application et après chaque export/synchronisation.
 */
object TempFileCleaner {
    fun cleanTemporaryFiles(context: Context, maxAgeMillis: Long = 0L) {
        val now = System.currentTimeMillis()
        val cacheDir = context.cacheDir ?: return
        runCatching {
            val exportsDir = File(cacheDir, "exports")
            if (exportsDir.exists() && exportsDir.isDirectory) {
                exportsDir.listFiles()?.forEach { child ->
                    deleteIfOldEnough(child, now, maxAgeMillis)
                }
            }

            cacheDir.listFiles()?.forEach { child ->
                val name = child.name
                val isTempEntry = name.startsWith("restore_tmp_") ||
                    name.startsWith("drive_sync_") ||
                    name.startsWith("backup_tmp_") ||
                    name.endsWith(".zip", ignoreCase = true) ||
                    name.endsWith(".pdf", ignoreCase = true) ||
                    name.endsWith(".tmp", ignoreCase = true)
                if (isTempEntry) {
                    deleteIfOldEnough(child, now, maxAgeMillis)
                }
            }
        }
    }

    fun deleteQuietly(file: File?) {
        if (file == null) return
        runCatching {
            if (file.isDirectory) file.deleteRecursively() else file.delete()
        }
    }

    private fun deleteIfOldEnough(file: File, nowMillis: Long, maxAgeMillis: Long) {
        if (maxAgeMillis <= 0L || (nowMillis - file.lastModified()) >= maxAgeMillis) {
            runCatching {
                if (file.isDirectory) file.deleteRecursively() else file.delete()
            }
        }
    }
}
