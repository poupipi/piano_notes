package com.pianonotes.score

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.pianonotes.model.ScoreLibraryEntry
import com.pianonotes.model.ScorePiece
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

/**
 * Offline local repository for built-in and user-imported MusicXML (`.musicxml`, `.xml`, `.mxl`) scores.
 * Imported files are validated through [MusicXmlParser] and copied into internal app storage
 * (`filesDir/imported_scores/`) so they remain available 100% offline.
 */
class ScoreRepository(private val context: Context) {

    private val storageDir: File
        get() = File(context.filesDir, "imported_scores").apply { mkdirs() }

    private val cachedImported = linkedMapOf<String, ScorePiece>()

    fun loadLibraryEntries(): List<ScoreLibraryEntry> {
        refreshImportedCache()
        val builtIns = BuiltInScores.allPieces.map { it.toLibraryEntry() }
        val imported = cachedImported.values.map { it.toLibraryEntry() }
        return builtIns + imported
    }

    fun getScoreById(id: String): ScorePiece? {
        BuiltInScores.allPieces.firstOrNull { it.id == id }?.let { return it }
        cachedImported[id]?.let { return it }
        refreshImportedCache()
        return cachedImported[id]
    }

    fun importFromUri(uri: Uri): Result<ScorePiece> {
        return try {
            val displayName = queryDisplayName(uri) ?: "Partition importée"
            val fallbackTitle = displayName
                .substringBeforeLast('.', displayName)
                .replace('_', ' ')
                .trim()
                .ifBlank { "Partition importée" }

            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return Result.failure(IllegalArgumentException("Impossible d'ouvrir le fichier sélectionné."))

            if (rawBytes.size > MAX_SCORE_FILE_BYTES) {
                return Result.failure(IllegalArgumentException("Le fichier est trop volumineux (max 5 Mo)."))
            }

            val id = "imported_${UUID.randomUUID().toString().take(8)}"
            val parsed = MusicXmlParser.parse(
                inputStream = ByteArrayInputStream(rawBytes),
                fallbackTitle = fallbackTitle,
                id = id,
                isBuiltIn = false
            )

            val ext = when {
                displayName.endsWith(".mxl", ignoreCase = true) -> "mxl"
                displayName.endsWith(".xml", ignoreCase = true) -> "xml"
                else -> "musicxml"
            }
            val destFile = File(storageDir, "$id.$ext")
            destFile.writeBytes(rawBytes)
            cachedImported[id] = parsed
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun importFromGoogleDriveLink(rawLink: String): Result<ScorePiece> {
        return try {
            val downloaded = GoogleDriveImporter.downloadFromLink(rawLink)
            val displayName = downloaded.suggestedFilename
            val fallbackTitle = displayName
                .substringBeforeLast('.', displayName)
                .replace('_', ' ')
                .trim()
                .ifBlank { "Partition Google Drive" }

            val id = "imported_${UUID.randomUUID().toString().take(8)}"
            val parsed = MusicXmlParser.parse(
                inputStream = ByteArrayInputStream(downloaded.bytes),
                fallbackTitle = fallbackTitle,
                id = id,
                isBuiltIn = false
            )

            val isZip = downloaded.bytes.size >= 4 &&
                downloaded.bytes[0] == 0x50.toByte() &&
                downloaded.bytes[1] == 0x4B.toByte()
            val ext = when {
                isZip || displayName.endsWith(".mxl", ignoreCase = true) -> "mxl"
                displayName.endsWith(".xml", ignoreCase = true) -> "xml"
                else -> "musicxml"
            }
            val destFile = File(storageDir, "$id.$ext")
            destFile.writeBytes(downloaded.bytes)
            cachedImported[id] = parsed
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun deleteImportedScore(id: String): Boolean {
        if (!id.startsWith("imported_")) return false
        cachedImported.remove(id)
        val matchingFiles = storageDir.listFiles { file ->
            file.isFile && file.nameWithoutExtension == id
        }.orEmpty()
        var deleted = false
        for (file in matchingFiles) {
            if (file.delete()) deleted = true
        }
        return deleted
    }

    private fun refreshImportedCache() {
        val files = storageDir.listFiles { file ->
            file.isFile && (
                file.extension.equals("musicxml", ignoreCase = true) ||
                    file.extension.equals("xml", ignoreCase = true) ||
                    file.extension.equals("mxl", ignoreCase = true)
                )
        }?.sortedByDescending { it.lastModified() }.orEmpty()

        val activeIds = files.map { it.nameWithoutExtension }.toSet()
        cachedImported.keys.retainAll(activeIds)

        for (file in files) {
            val id = file.nameWithoutExtension
            if (cachedImported.containsKey(id)) continue
            runCatching {
                file.inputStream().use { stream ->
                    MusicXmlParser.parse(
                        inputStream = stream,
                        fallbackTitle = id,
                        id = id,
                        isBuiltIn = false
                    )
                }
            }.onSuccess { piece ->
                cachedImported[id] = piece
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    companion object {
        private const val MAX_SCORE_FILE_BYTES = 5 * 1024 * 1024 // 5 MB
    }
}
