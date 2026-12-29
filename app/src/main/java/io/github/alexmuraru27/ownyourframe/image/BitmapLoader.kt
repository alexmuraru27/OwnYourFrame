package io.github.alexmuraru27.ownyourframe.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.util.Size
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

    /**
     * Decodes [file] just large enough to cover [width] x [height] (the caller centre-crops it), applying EXIF
     * rotation. Software-backed so it can be drawn into a collage canvas.
     */
    fun decodeToCover(file: File, width: Int, height: Int): Bitmap?
    {
        val shown = PhotoShape.displayedSize(file) ?: return null
        // A uniform scale is the same before and after rotation, so it works however the decoder reports the size.
        val scale = min(1.0, max(width.toDouble() / shown.width, height.toDouble() / shown.height))
        return try
        {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val targetWidth = max(1, (info.size.width * scale).roundToInt())
                val targetHeight = max(1, (info.size.height * scale).roundToInt())
                decoder.setTargetSize(targetWidth, targetHeight)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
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

/** Reads a photo's displayed size from its header and EXIF data, without decoding pixels. */
object PhotoShape
{
    /** Width and height as displayed (after EXIF rotation), or null if the file is not a readable image. */
    fun displayedSize(file: File): Size?
    {
        val options = BitmapFactory.Options()
        options.inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0 || options.outHeight <= 0)
        {
            return null
        }
        if (isRotated(file))
        {
            return Size(options.outHeight, options.outWidth)
        }
        return Size(options.outWidth, options.outHeight)
    }

    private fun isRotated(file: File): Boolean
    {
        val orientation = try
        {
            ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        catch (e: Exception)
        {
            ExifInterface.ORIENTATION_NORMAL
        }
        return orientation in ROTATED_ORIENTATIONS
    }

    private val ROTATED_ORIENTATIONS = setOf(
        ExifInterface.ORIENTATION_ROTATE_90,
        ExifInterface.ORIENTATION_ROTATE_270,
        ExifInterface.ORIENTATION_TRANSPOSE,
        ExifInterface.ORIENTATION_TRANSVERSE
    )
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
