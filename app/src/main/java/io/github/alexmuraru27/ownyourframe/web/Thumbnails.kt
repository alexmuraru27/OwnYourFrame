package io.github.alexmuraru27.ownyourframe.web

import android.graphics.Bitmap
import io.github.alexmuraru27.ownyourframe.image.BitmapLoader
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Small JPEG thumbnails for the web gallery, cached in the app's private cache directory (never on the card).
 * Generated one at a time to keep memory use low.
 */
class Thumbnails(cacheDir: File)
{
    private val directory = File(cacheDir, "thumbs")
    private val lock = Any()
    private var writesSinceTrim = 0

    fun get(photo: File): File?
    {
        val cached = File(directory, key(photo) + ".jpg")
        if (cached.exists())
        {
            return cached
        }
        synchronized(lock) {
            if (cached.exists())
            {
                return cached
            }
            if (!generate(photo, cached))
            {
                return null
            }
            writesSinceTrim++
            if (writesSinceTrim >= TRIM_EVERY_WRITES)
            {
                writesSinceTrim = 0
                trim()
            }
            return cached
        }
    }

    private fun generate(photo: File, target: File): Boolean
    {
        val bitmap = BitmapLoader.decodeToFit(photo, SIZE_PIXELS, SIZE_PIXELS, software = true) ?: return false
        directory.mkdirs()
        val temp = File(directory, target.name + ".tmp")
        try
        {
            FileOutputStream(temp).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            }
            return temp.renameTo(target)
        }
        finally
        {
            bitmap.recycle()
            temp.delete()
        }
    }

    /** Deletes the oldest thumbnails once the cache grows past its limit. */
    private fun trim()
    {
        val files = directory.listFiles() ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_CACHE_BYTES)
        {
            return
        }
        files.sortBy { it.lastModified() }
        for (file in files)
        {
            if (total <= TRIM_TARGET_BYTES)
            {
                break
            }
            total -= file.length()
            file.delete()
        }
    }

    private fun key(photo: File): String
    {
        val identity = "${photo.name}:${photo.lastModified()}:${photo.length()}"
        val digest = MessageDigest.getInstance("SHA-1").digest(identity.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object
    {
        private const val SIZE_PIXELS = 256
        private const val JPEG_QUALITY = 80
        private const val TRIM_EVERY_WRITES = 50
        private const val MAX_CACHE_BYTES = 32L * 1024 * 1024
        private const val TRIM_TARGET_BYTES = 24L * 1024 * 1024
    }
}
