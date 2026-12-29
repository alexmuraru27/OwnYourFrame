package io.github.alexmuraru27.ownyourframe.slideshow

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Collage layouts for 1–5 photos and the choice of what the next slide shows. Cells are fractions of the screen.
 * Photos fill their cell (centre crop); a layout is only used when no photo would lose more than [MAX_CROP] of
 * its area. Every layout also exists rotated by 90°, so the same rules work on a frame standing upright.
 */
object Collages
{
    class Cell(val x: Float, val y: Float, val width: Float, val height: Float)
    {
        fun aspect(screenAspect: Float): Float
        {
            return width / height * screenAspect
        }

        fun transposed(): Cell
        {
            return Cell(y, x, height, width)
        }
    }

    class Template(val id: String, val cells: List<Cell>)
    {
        fun transposed(): Template
        {
            return Template("$id-rotated", cells.map { it.transposed() })
        }
    }

    /** [photoForCell] maps each cell of [template] to an index in the candidate photo list. */
    class Choice(val template: Template, val photoForCell: IntArray)

    const val MAX_PHOTOS = 5

    /** The largest share of a photo's area that may be cropped away to fill its cell or the screen. */
    const val MAX_CROP = 0.25f

    /** Chance of a 3–5 photo collage when the settings allow one; other slides show 1 or 2 photos. */
    private const val BIG_COLLAGE_PERCENT = 25

    private const val THIRD = 1f / 3f
    private const val TWO_THIRDS = 2f / 3f

    /** One photo shown whole (letterboxed). */
    val SINGLE = Template("single", listOf(Cell(0f, 0f, 1f, 1f)))

    /** One photo filling the whole screen (centre-cropped, at most [MAX_CROP]). */
    val FILL = Template("fill", listOf(Cell(0f, 0f, 1f, 1f)))

    /** Layouts drawn for a landscape screen; [TEMPLATES] adds their rotated versions. */
    private val LANDSCAPE_TEMPLATES = listOf(
        Template("two-columns", listOf(Cell(0f, 0f, 0.5f, 1f), Cell(0.5f, 0f, 0.5f, 1f))),
        Template("wide-left-narrow-right", listOf(Cell(0f, 0f, 0.6f, 1f), Cell(0.6f, 0f, 0.4f, 1f))),
        Template("narrow-left-wide-right", listOf(Cell(0f, 0f, 0.4f, 1f), Cell(0.4f, 0f, 0.6f, 1f))),
        Template("three-columns", listOf(Cell(0f, 0f, THIRD, 1f), Cell(THIRD, 0f, THIRD, 1f), Cell(TWO_THIRDS, 0f, THIRD, 1f))),
        Template(
            "portrait-left-two-right",
            listOf(Cell(0f, 0f, 0.5f, 1f), Cell(0.5f, 0f, 0.5f, 0.5f), Cell(0.5f, 0.5f, 0.5f, 0.5f))
        ),
        Template(
            "portrait-right-two-left",
            listOf(Cell(0.5f, 0f, 0.5f, 1f), Cell(0f, 0f, 0.5f, 0.5f), Cell(0f, 0.5f, 0.5f, 0.5f))
        ),
        Template(
            "grid",
            listOf(Cell(0f, 0f, 0.5f, 0.5f), Cell(0.5f, 0f, 0.5f, 0.5f), Cell(0f, 0.5f, 0.5f, 0.5f), Cell(0.5f, 0.5f, 0.5f, 0.5f))
        ),
        Template(
            "portrait-left-wide-and-two",
            listOf(Cell(0f, 0f, 0.4f, 1f), Cell(0.4f, 0f, 0.6f, 0.5f), Cell(0.4f, 0.5f, 0.3f, 0.5f), Cell(0.7f, 0.5f, 0.3f, 0.5f))
        ),
        Template(
            "portrait-right-wide-and-two",
            listOf(Cell(0.6f, 0f, 0.4f, 1f), Cell(0f, 0f, 0.6f, 0.5f), Cell(0f, 0.5f, 0.3f, 0.5f), Cell(0.3f, 0.5f, 0.3f, 0.5f))
        ),
        Template(
            "portrait-centre-four-corners",
            listOf(
                Cell(0f, 0f, THIRD, 0.5f),
                Cell(0f, 0.5f, THIRD, 0.5f),
                Cell(THIRD, 0f, THIRD, 1f),
                Cell(TWO_THIRDS, 0f, THIRD, 0.5f),
                Cell(TWO_THIRDS, 0.5f, THIRD, 0.5f)
            )
        ),
        Template(
            "two-over-three",
            listOf(
                Cell(0f, 0f, 0.5f, 0.5f),
                Cell(0.5f, 0f, 0.5f, 0.5f),
                Cell(0f, 0.5f, THIRD, 0.5f),
                Cell(THIRD, 0.5f, THIRD, 0.5f),
                Cell(TWO_THIRDS, 0.5f, THIRD, 0.5f)
            )
        ),
        Template(
            "three-over-two",
            listOf(
                Cell(0f, 0f, THIRD, 0.5f),
                Cell(THIRD, 0f, THIRD, 0.5f),
                Cell(TWO_THIRDS, 0f, THIRD, 0.5f),
                Cell(0f, 0.5f, 0.5f, 0.5f),
                Cell(0.5f, 0.5f, 0.5f, 0.5f)
            )
        )
    )

    val TEMPLATES = LANDSCAPE_TEMPLATES + LANDSCAPE_TEMPLATES.filter { it.id != "grid" }.map { it.transposed() }

    /**
     * Chooses the next slide from [aspects] (width / height of the upcoming photos, in playlist order). The first
     * photo is always on it; [Choice.photoForCell] points into [aspects], so later photos may be picked as partners.
     * - Now and then (when [maxCount] allows), a collage of 3 or more of the first photos.
     * - A photo shaped like the screen is shown alone: filling it when [allowFill] and the crop is small, else whole.
     * - A photo shaped the other way (a portrait on a landscape screen, or the reverse) is paired with the next
     *   photo shaped like it, side by side or stacked.
     */
    fun choose(aspects: List<Float>, screenAspect: Float, maxCount: Int, allowFill: Boolean, random: Random): Choice
    {
        val limit = min(maxCount, aspects.size)
        if (limit >= 3 && random.nextInt(100) < BIG_COLLAGE_PERCENT)
        {
            var count = 3 + random.nextInt(limit - 2)
            while (count >= 3)
            {
                val choice = chooseFor(IntArray(count) { it }, aspects, screenAspect, random)
                if (choice != null)
                {
                    return choice
                }
                count--
            }
        }

        if (limit >= 2 && !fitsScreen(aspects[0], screenAspect))
        {
            for (partner in 1 until aspects.size)
            {
                if (fitsScreen(aspects[partner], screenAspect))
                {
                    continue
                }
                val choice = chooseFor(intArrayOf(0, partner), aspects, screenAspect, random)
                if (choice != null)
                {
                    return choice
                }
            }
        }

        if (allowFill && fitsScreen(aspects[0], screenAspect))
        {
            return Choice(FILL, intArrayOf(0))
        }
        return Choice(SINGLE, intArrayOf(0))
    }

    /** True when the photo could fill the whole screen losing at most [MAX_CROP]: it has the screen's shape. */
    fun fitsScreen(photoAspect: Float, screenAspect: Float): Boolean
    {
        return cropFraction(photoAspect, screenAspect) <= MAX_CROP
    }

    /** Share of a photo's area lost when it is centre-cropped to fill a cell. */
    fun cropFraction(photoAspect: Float, cellAspect: Float): Float
    {
        return 1f - min(photoAspect, cellAspect) / max(photoAspect, cellAspect)
    }

    /** A random layout fitting the photos [photos] (indices into [aspects]), or null when none fits. */
    private fun chooseFor(photos: IntArray, aspects: List<Float>, screenAspect: Float, random: Random): Choice?
    {
        val shapes = photos.map { aspects[it] }
        val fitting = ArrayList<Choice>()
        for (template in TEMPLATES)
        {
            if (template.cells.size != photos.size)
            {
                continue
            }
            val placement = bestPlacement(template, shapes, screenAspect)
            if (placement != null)
            {
                fitting.add(Choice(template, IntArray(placement.size) { photos[placement[it]] }))
            }
        }
        if (fitting.isEmpty())
        {
            return null
        }
        return fitting[random.nextInt(fitting.size)]
    }

    /** The photo-to-cell assignment with the least total cropping, or null if any photo would lose too much. */
    private fun bestPlacement(template: Template, aspects: List<Float>, screenAspect: Float): IntArray?
    {
        var best: IntArray? = null
        var bestTotal = Float.MAX_VALUE
        for (permutation in permutations(aspects.size))
        {
            var total = 0f
            var fits = true
            for (cellIndex in template.cells.indices)
            {
                val crop = cropFraction(aspects[permutation[cellIndex]], template.cells[cellIndex].aspect(screenAspect))
                if (crop > MAX_CROP)
                {
                    fits = false
                    break
                }
                total += crop
            }
            if (fits && total < bestTotal)
            {
                bestTotal = total
                best = permutation
            }
        }
        return best
    }

    private fun permutations(size: Int): List<IntArray>
    {
        val result = ArrayList<IntArray>()
        permute(IntArray(size) { it }, 0, result)
        return result
    }

    private fun permute(items: IntArray, start: Int, result: MutableList<IntArray>)
    {
        if (start == items.size)
        {
            result.add(items.copyOf())
            return
        }
        for (index in start until items.size)
        {
            swap(items, start, index)
            permute(items, start + 1, result)
            swap(items, start, index)
        }
    }

    private fun swap(items: IntArray, first: Int, second: Int)
    {
        val temp = items[first]
        items[first] = items[second]
        items[second] = temp
    }
}
