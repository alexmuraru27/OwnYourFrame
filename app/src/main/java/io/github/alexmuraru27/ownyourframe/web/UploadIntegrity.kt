package io.github.alexmuraru27.ownyourframe.web

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.CRC32

/**
 * End-to-end upload check: the browser sends the CRC32 of the file, the frame computes it while writing, forces
 * the data onto the card (fsync) and computes it again from the file on the card. App updates use SHA-256 instead,
 * which PowerShell computes with Get-FileHash.
 */
object UploadIntegrity
{
    const val HEADER = "x-content-crc32"
    const val UPDATE_HASH_HEADER = "x-content-sha256"

    class WriteResult(val bytes: Long, val crc32: Long)

    /** Parses the 8-digit hexadecimal CRC32 sent by the browser, or null if it is malformed. */
    fun parseCrc32(header: String?): Long?
    {
        if (header == null || header.length != 8)
        {
            return null
        }
        return header.toLongOrNull(16)
    }

    /** Writes [input] to [target], computing its CRC32 on the way, and syncs it to the storage device. */
    fun writeSynced(input: InputStream, target: File): WriteResult
    {
        val crc = CRC32()
        var written = 0L
        FileOutputStream(target).use { output ->
            val buffer = ByteArray(HttpResponse.STREAM_BUFFER_BYTES)
            while (true)
            {
                val read = input.read(buffer)
                if (read < 0)
                {
                    break
                }
                output.write(buffer, 0, read)
                crc.update(buffer, 0, read)
                written += read
            }
            output.fd.sync()
        }
        return WriteResult(written, crc.value)
    }

    /** CRC32 of the file as stored. */
    fun crc32Of(file: File): Long
    {
        val crc = CRC32()
        FileInputStream(file).use { input ->
            val buffer = ByteArray(HttpResponse.STREAM_BUFFER_BYTES)
            while (true)
            {
                val read = input.read(buffer)
                if (read < 0)
                {
                    break
                }
                crc.update(buffer, 0, read)
            }
        }
        return crc.value
    }

    /** SHA-256 of the file as stored, in lowercase hexadecimal. */
    fun sha256Of(file: File): String
    {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(HttpResponse.STREAM_BUFFER_BYTES)
            while (true)
            {
                val read = input.read(buffer)
                if (read < 0)
                {
                    break
                }
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
