package dev.guacandroid
import org.junit.Assert.*
import org.junit.Test
class FileNameTest {
    @Test fun remoteNamesCannotChoosePathsOrEscapeTheDocumentPicker() {
        assertEquals("test.txt",RemoteFiles.safeName("../../test.txt"))
        assertEquals("file.txt",RemoteFiles.safeName("C:\\private\\file.txt"))
        assertEquals("download.bin",RemoteFiles.safeName(".."))
        assertFalse(RemoteFiles.safeName("bad\u0000name").contains('\u0000'))
        assertTrue(RemoteFiles.safeName("x".repeat(300)).length<=100)
        val first=RemoteFiles.uploadName("test.txt");val second=RemoteFiles.uploadName("test.txt")
        assertTrue(first.endsWith(".txt"));assertNotEquals(first,second);assertTrue(first.length<=128)
    }
}
