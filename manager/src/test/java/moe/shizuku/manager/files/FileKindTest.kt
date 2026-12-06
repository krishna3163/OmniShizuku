package moe.shizuku.manager.files

import org.junit.Assert.assertEquals
import org.junit.Test

class FileKindTest {

    @Test
    fun classifiesCommonExtensionsAndDirectoriesAccurately() {
        assertEquals(FileKind.FOLDER, kindOf("photo.jpg", directory = true))
        assertEquals(FileKind.IMAGE, kindOf("screen.webp", directory = false))
        assertEquals(FileKind.VIDEO, kindOf("clip.mkv", directory = false))
        assertEquals(FileKind.AUDIO, kindOf("track.flac", directory = false))
        assertEquals(FileKind.ARCHIVE, kindOf("backup.zip", directory = false))
        assertEquals(FileKind.PACKAGE, kindOf("bundle.apks", directory = false))
        assertEquals(FileKind.DOCUMENT, kindOf("report.pdf", directory = false))
        assertEquals(FileKind.CODE, kindOf("MainActivity.kt", directory = false))
        assertEquals(FileKind.FONT, kindOf("font.ttf", directory = false))
        assertEquals(FileKind.OTHER, kindOf("blob.unknownbin", directory = false))
    }
}
