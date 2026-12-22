package com.pianonotes.score

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

data class DownloadedScoreFile(
    val bytes: ByteArray,
    val suggestedFilename: String
)

/**
 * Downloads MusicXML (`.musicxml`, `.xml`, `.mxl`) files from Google Drive share links
 * (or direct HTTPS URLs) without requiring Google Play Services / OAuth — works natively
 * on Amazon Fire tablets and all Android devices.
 */
object GoogleDriveImporter {

    private const val MAX_FILE_BYTES = 5 * 1024 * 1024 // 5 MB
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5

    private val DRIVE_FILE_D_REGEX = Regex(
        """https?://drive\.google\.com/file/d/([A-Za-z0-9_-]{10,})""",
        RegexOption.IGNORE_CASE
    )
    private val DRIVE_ID_PARAM_REGEX = Regex(
        """https?://drive(?:\.usercontent)?\.google\.com/[^\s]*?[?&]id=([A-Za-z0-9_-]{10,})""",
        RegexOption.IGNORE_CASE
    )
    private val DRIVE_FOLDER_REGEX = Regex(
        """https?://drive\.google\.com/drive/(?:u/\d+/)?folders/([A-Za-z0-9_-]{10,})""",
        RegexOption.IGNORE_CASE
    )
    private val GENERIC_HTTPS_URL_REGEX = Regex(
        """https://[^\s"'<>]+""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Extracts a Google Drive file ID from any common share URL (even if pasted inside surrounding text).
     */
    fun extractGoogleDriveFileId(rawInput: String): String? {
        val text = rawInput.trim()
        DRIVE_FILE_D_REGEX.find(text)?.groupValues?.getOrNull(1)?.let { return it }
        DRIVE_ID_PARAM_REGEX.find(text)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    /**
     * Converts a pasted Google Drive share link (or direct HTTPS MusicXML link) into a direct download URL.
     */
    fun resolveDownloadUrl(rawInput: String): String {
        val text = rawInput.trim()
        if (text.isEmpty()) {
            throw IllegalArgumentException("Veuillez coller un lien Google Drive.")
        }
        if (DRIVE_FOLDER_REGEX.containsMatchIn(text)) {
            throw IllegalArgumentException(
                "Ce lien pointe vers un dossier Google Drive. Partagez directement le fichier (.musicxml, .xml ou .mxl)."
            )
        }
        val fileId = extractGoogleDriveFileId(text)
        if (fileId != null) {
            return "https://drive.google.com/uc?export=download&id=$fileId"
        }
        val directUrl = GENERIC_HTTPS_URL_REGEX.find(text)?.value
            ?: throw IllegalArgumentException(
                "Lien invalide. Collez un lien Google Drive (https://drive.google.com/file/d/...) ou un lien HTTPS vers un fichier MusicXML."
            )
        return directUrl
    }

    /**
     * Extracts a clean filename from an HTTP `Content-Disposition` header if present.
     */
    fun parseFilenameFromContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        // RFC 5987 filename*=UTF-8''...
        val utf8Match = Regex("""filename\*\s*=\s*(?:UTF-8''|utf-8'')([^;\r\n]+)""").find(header)
        if (utf8Match != null) {
            val encoded = utf8Match.groupValues[1].trim().trim('"')
            return runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrNull()?.takeIf { it.isNotBlank() }
        }
        // Standard filename="..." or filename=...
        val plainMatch = Regex("""filename\s*=\s*"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun downloadFromLink(rawInput: String): DownloadedScoreFile {
        var currentUrl = resolveDownloadUrl(rawInput)
        var redirects = 0

        while (redirects <= MAX_REDIRECTS) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "PianoDeNoel-Android/1.0")
            }

            try {
                val status = connection.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalArgumentException("Redirection Google Drive incomplète.")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }

                if (status == 401 || status == 403) {
                    throw IllegalArgumentException(
                        "Ce fichier Google Drive est privé. Dans Google Drive, activez « Tous les utilisateurs disposant du lien » (Lecteur), puis réessayez."
                    )
                }
                if (status == 404) {
                    throw IllegalArgumentException("Fichier introuvable sur Google Drive (vérifiez le lien).")
                }
                if (status !in 200..299) {
                    throw IllegalArgumentException("Erreur de téléchargement (HTTP $status).")
                }

                val contentType = connection.contentType.orEmpty().lowercase()
                val disposition = connection.getHeaderField("Content-Disposition")
                val filename = parseFilenameFromContentDisposition(disposition)
                    ?: currentUrl.substringBefore('?').substringAfterLast('/').takeIf {
                        it.endsWith(".musicxml", ignoreCase = true) ||
                            it.endsWith(".xml", ignoreCase = true) ||
                            it.endsWith(".mxl", ignoreCase = true)
                    }
                    ?: "Partition Google Drive.musicxml"

                val bytes = readBytesLimited(connection)
                if (bytes.isEmpty()) {
                    throw IllegalArgumentException("Le fichier téléchargé est vide.")
                }

                if (looksLikeHtmlPage(contentType, bytes)) {
                    throw IllegalArgumentException(
                        "Google Drive a renvoyé une page de connexion au lieu du fichier. " +
                            "Vérifiez que le partage est réglé sur « Tous les utilisateurs disposant du lien » (Lecteur)."
                    )
                }

                return DownloadedScoreFile(bytes = bytes, suggestedFilename = filename)
            } finally {
                connection.disconnect()
            }
        }

        throw IllegalArgumentException("Trop de redirections lors du téléchargement depuis Google Drive.")
    }

    private fun readBytesLimited(connection: HttpURLConnection): ByteArray {
        val baos = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_FILE_BYTES) {
                    throw IllegalArgumentException("Le fichier est trop volumineux (max 5 Mo).")
                }
                baos.write(buffer, 0, read)
            }
        }
        return baos.toByteArray()
    }

    private fun looksLikeHtmlPage(contentType: String, bytes: ByteArray): Boolean {
        if (contentType.contains("text/html")) return true
        val prefix = String(bytes, 0, minOf(bytes.size, 256), Charsets.UTF_8).trimStart().lowercase()
        return prefix.startsWith("<!doctype html") || prefix.startsWith("<html")
    }
}
