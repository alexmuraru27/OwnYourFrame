package io.github.alexmuraru27.ownyourframe.storage

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import java.io.File
import java.util.UUID

/**
 * The photos stored directly at the root of the removable SD card.
 * Only file names are kept in memory; everything else is read from the card on demand.
 */
class PhotoLibrary(private val context: Context)
{
    enum class Status
    {
        NO_PERMISSION,
        NO_CARD,
        READY
    }

    class Snapshot(val status: Status, val root: File?, val names: List<String>, val version: Long)

    /** Cheap change detector: two filesystem calls, no directory listing. */
    private data class Fingerprint(val hasPermission: Boolean, val rootPath: String?, val rootModified: Long, val freeBytes: Long)

    private val lock = Any()
    private var status = Status.NO_CARD
    private var root: File? = null
    private var names: List<String> = emptyList()
    private var version = 0L
    private var fingerprint: Fingerprint? = null

    fun snapshot(): Snapshot
    {
        synchronized(lock) {
            return Snapshot(status, root, names, version)
        }
    }

    /** Rescans only when the card root's modified time, the free space, the card or the permission changed. */
    fun refreshIfChanged()
    {
        val current = currentFingerprint()
        val previous = synchronized(lock) { fingerprint }
        if (current != previous)
        {
            refresh()
        }
    }

    /** Rescans the card root. Runs on a background thread. */
    fun refresh()
    {
        val newFingerprint = currentFingerprint()
        val newStatus: Status
        var newRoot: File? = null
        var newNames: List<String> = emptyList()
        var listed = true

        if (!newFingerprint.hasPermission)
        {
            newStatus = Status.NO_PERMISSION
        }
        else
        {
            newRoot = newFingerprint.rootPath?.let { File(it) }
            if (newRoot == null)
            {
                newStatus = Status.NO_CARD
            }
            else
            {
                newStatus = Status.READY
                val scanned = scan(newRoot)
                if (scanned == null)
                {
                    listed = false
                }
                else
                {
                    newNames = scanned
                }
            }
        }

        synchronized(lock) {
            status = newStatus
            root = newRoot
            names = newNames
            // A card that could not be listed (e.g. while permissions settle) must be rescanned on the next check.
            fingerprint = if (listed) newFingerprint else null
            version++
        }
    }

    private fun currentFingerprint(): Fingerprint
    {
        if (!Environment.isExternalStorageManager())
        {
            return Fingerprint(false, null, 0L, 0L)
        }
        val cardRoot = findCardRoot() ?: return Fingerprint(true, null, 0L, 0L)
        return Fingerprint(true, cardRoot.path, cardRoot.lastModified(), cardRoot.usableSpace)
    }

    /** Resolves a client-supplied name to a photo currently in the library, or null. */
    fun fileFor(name: String): File?
    {
        if (!FileNames.isSafeRootName(name))
        {
            return null
        }
        synchronized(lock) {
            val currentRoot = root ?: return null
            if (findIndex(names, name) < 0)
            {
                return null
            }
            return File(currentRoot, name)
        }
    }

    fun newTempFile(): File?
    {
        val currentRoot = synchronized(lock) { root } ?: return null
        return File(currentRoot, "$TEMP_PREFIX${UUID.randomUUID()}.tmp")
    }

    /** Moves a completed upload to its final, never-overwriting name. Returns the stored name or null. */
    fun commit(temp: File, sanitizedName: String): String?
    {
        synchronized(lock) {
            val currentRoot = root ?: return null
            val finalName = FileNames.unique(sanitizedName) { File(currentRoot, it).exists() }
            if (!temp.renameTo(File(currentRoot, finalName)))
            {
                return null
            }
            val updated = ArrayList<String>(names.size + 1)
            updated.addAll(names)
            val insertAt = -(findIndex(names, finalName) + 1)
            updated.add(insertAt.coerceIn(0, updated.size), finalName)
            names = updated
            version++
            updateFingerprint(currentRoot)
            return finalName
        }
    }

    fun delete(name: String): Boolean
    {
        val file = fileFor(name) ?: return false
        synchronized(lock) {
            if (file.exists() && !file.delete())
            {
                return false
            }
            val index = findIndex(names, name)
            if (index >= 0)
            {
                val updated = ArrayList(names)
                updated.removeAt(index)
                names = updated
                version++
            }
            updateFingerprint(file.parentFile)
            return true
        }
    }

    /** Our own uploads and deletes already updated [names]; record the new fingerprint so they do not trigger a rescan. Call with [lock] held. */
    private fun updateFingerprint(cardRoot: File?)
    {
        val previous = fingerprint
        if (previous != null && cardRoot != null)
        {
            fingerprint = previous.copy(rootModified = cardRoot.lastModified(), freeBytes = cardRoot.usableSpace)
        }
    }

    private fun findCardRoot(): File?
    {
        val storageManager = context.getSystemService(StorageManager::class.java)
        for (volume in storageManager.storageVolumes)
        {
            if (volume.isRemovable && volume.state == Environment.MEDIA_MOUNTED)
            {
                val directory = volume.directory
                if (directory != null && directory.canRead())
                {
                    return directory
                }
            }
        }
        return null
    }

    /** Photo names at the card root, or null when the root cannot be listed right now. */
    private fun scan(cardRoot: File): List<String>?
    {
        val entries = cardRoot.list() ?: return null
        val result = ArrayList<String>()
        for (entry in entries)
        {
            if (entry.startsWith(TEMP_PREFIX))
            {
                // Leftover from an interrupted upload; recent ones may still be in progress.
                val temp = File(cardRoot, entry)
                if (System.currentTimeMillis() - temp.lastModified() > STALE_UPLOAD_MILLIS)
                {
                    temp.delete()
                }
                continue
            }
            if (FileNames.isPhotoName(entry))
            {
                result.add(entry)
            }
        }
        result.sortWith(String.CASE_INSENSITIVE_ORDER)
        return result
    }

    companion object
    {
        /** Hidden prefix for uploads in progress; ignored by the slideshow and cleaned up on every scan. */
        const val TEMP_PREFIX = ".ownyourframe-upload-"
        private const val STALE_UPLOAD_MILLIS = 10L * 60L * 1000L

        fun findIndex(sortedNames: List<String>, name: String): Int
        {
            return sortedNames.binarySearch(name, String.CASE_INSENSITIVE_ORDER)
        }
    }
}
