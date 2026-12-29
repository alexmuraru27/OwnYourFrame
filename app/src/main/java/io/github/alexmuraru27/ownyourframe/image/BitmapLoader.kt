package io.github.alexmuraru27.ownyourframe.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object BitmapLoader
{
    /**
     * Decodes [file] scaled down to fit inside [maxWidth] x [maxHeight] in either orientation, applying
     * EXIF rotation. Never decodes at full resolution. [software] is needed when the bitmap is re-encoded
     * (thumbnails); otherwise a hardware bitmap avoids keeping a second copy for the GPU.
     */
    fun decodeToFit(file: File, maxWidth: Int, maxHeight: Int, software: Boolean): Bitmap?
    {
        val longLimit = max(maxWidth, maxHeight)
        val shortLimit = min(maxWidth, maxHeight)
        return try
        {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val scale = min(1.0, min(longLimit.toDouble() / max(width, height), shortLimit.toDouble() / min(width, height)))
                val targetWidth = max(1, (width * scale).roundToInt())
                val targetHeight = max(1, (height * scale).roundToInt())
                decoder.setTargetSize(targetWidth, targetHeight)
                decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
                if (software)
                {
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
        }
        catch (e: Exception)
        {
            null
        }
        catch (e: OutOfMemoryError)
        {
            null
        }
    }
}

object ImageProbe
{
    /** Reads only the image header. Returns the file extension for supported photo types, or null. */
    fun photoExtension(file: File): String?
    {
        val options = BitmapFactory.Options()
        options.inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0 || options.outHeight <= 0)
        {
            return null
        }
        return when (options.outMimeType)
        {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> null
        }
    }
}
