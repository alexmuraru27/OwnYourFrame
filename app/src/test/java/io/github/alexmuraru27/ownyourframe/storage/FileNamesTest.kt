package io.github.alexmuraru27.ownyourframe.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest
{
    @Test
    fun sanitizeStripsPathsInvalidCharactersAndLeadingDots()
    {
        assertEquals("evil.jpg", FileNames.sanitize("../../Android/evil.png", "jpg"))
        assertEquals("ab.png", FileNames.sanitize("C:\\Users\\x\\a<b>.png", "png"))
        assertEquals("hidden.jpg", FileNames.sanitize("...hidden.jpg", "jpg"))
        assertEquals("photo.webp", FileNames.sanitize("?*|.webp", "webp"))
    }

    @Test
    fun sanitizeUsesDetectedExtensionAndLimitsLength()
    {
        assertEquals("holiday.jpg", FileNames.sanitize("holiday.png", "jpg"))
        val long = FileNames.sanitize("a".repeat(200) + ".jpg", "jpg")
        assertEquals(64 + ".jpg".length, long.length)
    }

    @Test
    fun uniqueNeverReturnsAnExistingName()
    {
        val existing = setOf("cat.jpg", "cat-1.jpg")
        assertEquals("cat-2.jpg", FileNames.unique("cat.jpg") { it in existing })
        assertEquals("dog.jpg", FileNames.unique("dog.jpg") { it in existing })
    }

    @Test
    fun safeRootNamesRejectPathsHiddenAndNonPhotoFiles()
    {
        assertTrue(FileNames.isSafeRootName("IMG_0001.JPG"))
        assertFalse(FileNames.isSafeRootName("../IMG_0001.jpg"))
        assertFalse(FileNames.isSafeRootName("DCIM/IMG_0001.jpg"))
        assertFalse(FileNames.isSafeRootName("._IMG_0001.jpg"))
        assertFalse(FileNames.isSafeRootName(".ownyourframe-upload-1.tmp"))
        assertFalse(FileNames.isSafeRootName("autorun.inf"))
    }
}
