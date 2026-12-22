package com.pianonotes

import com.pianonotes.score.GoogleDriveImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class GoogleDriveImporterTest {

    @Test
    fun extractsFileIdFromAllCommonGoogleDriveLinkFormats() {
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz",
            GoogleDriveImporter.extractGoogleDriveFileId(
                "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view?usp=sharing"
            )
        )
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz",
            GoogleDriveImporter.extractGoogleDriveFileId(
                "https://drive.google.com/open?id=1AbCdEfGhIjKlMnOpQrStUvWxYz"
            )
        )
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz",
            GoogleDriveImporter.extractGoogleDriveFileId(
                "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrStUvWxYz"
            )
        )
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz",
            GoogleDriveImporter.extractGoogleDriveFileId(
                "Voici la partition : https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view?usp=drivesdk"
            )
        )
        assertNull(
            GoogleDriveImporter.extractGoogleDriveFileId("https://example.com/score.musicxml")
        )
    }

    @Test
    fun resolvesDirectDownloadUrlsAndRejectsFolderLinks() {
        assertEquals(
            "https://drive.google.com/uc?export=download&id=1AbCdEfGhIjKlMnOpQrStUvWxYz",
            GoogleDriveImporter.resolveDownloadUrl(
                "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view?usp=sharing"
            )
        )
        assertEquals(
            "https://example.com/songs/noel.mxl",
            GoogleDriveImporter.resolveDownloadUrl("https://example.com/songs/noel.mxl")
        )
        assertThrows(IllegalArgumentException::class.java) {
            GoogleDriveImporter.resolveDownloadUrl(
                "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQrStUvWxYz?usp=sharing"
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            GoogleDriveImporter.resolveDownloadUrl("pas un lien")
        }
    }

    @Test
    fun parsesContentDispositionFilenamesIncludingUtf8() {
        assertEquals(
            "Vive_le_vent.mxl",
            GoogleDriveImporter.parseFilenameFromContentDisposition(
                """attachment; filename="Vive_le_vent.mxl""""
            )
        )
        assertEquals(
            "Frère Jacques.musicxml",
            GoogleDriveImporter.parseFilenameFromContentDisposition(
                """attachment; filename="Frere.musicxml"; filename*=UTF-8''Fr%C3%A8re%20Jacques.musicxml"""
            )
        )
        assertNull(GoogleDriveImporter.parseFilenameFromContentDisposition(null))
    }
}
