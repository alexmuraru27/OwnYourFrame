package io.github.alexmuraru27.ownyourframe.slideshow

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import io.github.alexmuraru27.ownyourframe.image.BitmapLoader
import java.io.File

/** The photos of one slide and the layout that shows them. */
class Slide(val names: List<String>, val choice: Collages.Choice)

/**
 * Draws a slide into one screen-sized bitmap. A single photo is shown whole (letterboxed) or fills the screen;
 * collage cells are filled with centre-cropped photos, each decoded only at its cell size, one at a time.
 */
object SlideRenderer
{
    private const val GAP_FRACTION = 0.008f
    private const val CORNER_FRACTION = 0.012f

    fun render(slide: Slide, files: List<File>, width: Int, height: Int): Bitmap?
    {
        if (slide.choice.template === Collages.SINGLE)
        {
            return BitmapLoader.decodeToFit(files[0], width, height, software = false)
        }

        val collage = try
        {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        }
        catch (e: OutOfMemoryError)
        {
            return null
        }
        val canvas = Canvas(collage)
        canvas.drawColor(Color.BLACK)
        var gap = width * GAP_FRACTION
        var corner = width * CORNER_FRACTION
        if (slide.choice.template === Collages.FILL)
        {
            gap = 0f
            corner = 0f
        }

        val cells = slide.choice.template.cells
        for (cellIndex in cells.indices)
        {
            val cell = cells[cellIndex]
            val target = RectF(
                cell.x * width + gap / 2,
                cell.y * height + gap / 2,
                (cell.x + cell.width) * width - gap / 2,
                (cell.y + cell.height) * height - gap / 2
            )
            val file = files[slide.choice.photoForCell[cellIndex]]
            val photo = BitmapLoader.decodeToCover(file, target.width().toInt(), target.height().toInt())
            if (photo == null)
            {
                collage.recycle()
                return null
            }
            drawCentreCropped(canvas, photo, target, corner)
            photo.recycle()
        }
        return collage
    }

    /** Fills [target] with the middle of [photo], keeping its proportions, with rounded corners. */
    private fun drawCentreCropped(canvas: Canvas, photo: Bitmap, target: RectF, corner: Float)
    {
        val targetAspect = target.width() / target.height()
        val photoAspect = photo.width.toFloat() / photo.height
        val source = RectF(0f, 0f, photo.width.toFloat(), photo.height.toFloat())
        if (photoAspect > targetAspect)
        {
            val keptWidth = photo.height * targetAspect
            source.inset((photo.width - keptWidth) / 2, 0f)
        }
        else
        {
            val keptHeight = photo.width / targetAspect
            source.inset(0f, (photo.height - keptHeight) / 2)
        }

        val matrix = Matrix()
        matrix.setRectToRect(source, target, Matrix.ScaleToFit.FILL)
        val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(matrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = shader
        canvas.drawRoundRect(target, corner, corner, paint)
    }
}
