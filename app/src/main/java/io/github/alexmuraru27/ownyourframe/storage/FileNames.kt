package io.github.alexmuraru27.ownyourframe.storage

object FileNames
{
    private val PHOTO_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
    private const val INVALID_FAT_CHARS = "\\/:*?\"<>|"
    private const val MAX_BASE_LENGTH = 64
    private const val FALLBACK_BASE = "photo"

    fun extensionOf(name: String): String
    {
        val dot = name.lastIndexOf('.')
        if (dot < 0)
        {
            return ""
        }
        return name.substring(dot + 1).lowercase()
    }

    /** True for visible photo files that OwnYourFrame shows; hidden and macOS `._` metadata files are excluded. */
    fun isPhotoName(name: String): Boolean
    {
        if (name.startsWith("."))
        {
            return false
        }
        return extensionOf(name) in PHOTO_EXTENSIONS
    }

    /** A name received from a client that may only refer to a file directly in the card root. */
    fun isSafeRootName(name: String): Boolean
    {
        if (name.isEmpty() || name.contains('/') || name.contains('\\') || name.contains('\u0000'))
        {
            return false
        }
        return isPhotoName(name)
    }

    /**
     * Builds a FAT32-safe file name for an upload: strips any path, invalid characters and leading dots,
     * limits the length and uses [extension], which comes from the detected image type.
     */
    fun sanitize(requestedName: String, extension: String): String
    {
        val fileName = requestedName.substringAfterLast('/').substringAfterLast('\\')
        var base = fileName
        val dot = fileName.lastIndexOf('.')
        if (dot > 0)
        {
            base = fileName.substring(0, dot)
        }

        val cleaned = StringBuilder()
        for (ch in base)
        {
            if (ch < ' ' || INVALID_FAT_CHARS.indexOf(ch) >= 0)
            {
                continue
            }
            cleaned.append(ch)
        }

        var result = cleaned.toString().trim().trimStart('.').trimEnd('.', ' ')
        if (result.length > MAX_BASE_LENGTH)
        {
            result = result.substring(0, MAX_BASE_LENGTH).trimEnd('.', ' ')
        }
        if (result.isEmpty())
        {
            result = FALLBACK_BASE
        }
        return "$result.$extension"
    }

    /** Returns [name], or `name-1.ext`, `name-2.ext`, … whichever does not exist yet. */
    fun unique(name: String, exists: (String) -> Boolean): String
    {
        if (!exists(name))
        {
            return name
        }
        val dot = name.lastIndexOf('.')
        val base = name.substring(0, dot)
        val extension = name.substring(dot)
        var counter = 1
        while (true)
        {
            val candidate = "$base-$counter$extension"
            if (!exists(candidate))
            {
                return candidate
            }
            counter++
        }
    }
}
