package io.github.alexmuraru27.ownyourframe.slideshow

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Collage layouts for 1–5 photos and the choice of which layout fits the next photos best.
 * Cells are fractions of the screen. Photos fill their cell (centre crop); a layout is only used when no photo
 * would lose more than [MAX_CROP] of its area, so portraits land in tall cells and landscapes in wide ones.
 */
object Collages
{
    class Cell(val x: Float, val y: Float, val width: Float, val height: Float)
    {
        fun aspect(screenAspect: Float): Float
        {
            return width / height * screenAspect
        }
    }

    class Template(val id: String, val cells: List<Cell>)

    /** [photoForCell] maps each cell of [template] to an index in the candidate photo list. */
    class Choice(val template: Template, val photoForCell: IntArray)

    const val MAX_PHOTOS = 5

    /** The largest share of a photo's area that may be cropped away to fill its cell. */
    const val MAX_CROP = 0.3f

    private const val THIRD = 1f / 3f
    private const val TWO_THIRDS = 2f / 3f

    /** One photo shown whole (letterboxed). */
    val SINGLE = Template("single", listOf(Cell(0f, 0f, 1f, 1f)))

    /** One photo filling the whole screen (centre-cropped, at most [MAX_CROP]). */
    val FILL = Template("fill", listOf(Cell(0f, 0f, 1f, 1f)))

    val TEMPLATES = listOf(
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

    /** Relative chance of aiming for 1, 2, 3, 4 or 5 photos on the next slide. */
    private val COUNT_WEIGHTS = intArrayOf(35, 30, 20, 15, 10)

    /** A random photo count between 1 and [maxCount], favouring fewer photos. */
    fun preferredCount(random: Random, maxCount: Int): Int
    {
        val weights = COUNT_WEIGHTS.copyOf(maxCount.coerceIn(1, MAX_PHOTOS))
        var roll = random.nextInt(weights.sum())
        for (index in weights.indices)
        {
            roll -= weights[index]
            if (roll < 0)
            {
                return index + 1
            }
        }
        return 1
    }

    /**
     * Chooses a layout for the first photos of [aspects] (width / height, in playlist order). Starts at
     * [preferredCount] photos and uses fewer when no layout fits them without heavy cropping. A single photo fills the
     * screen when [allowFill] is set and that crops at most [MAX_CROP]; otherwise it is shown whole.
     */
    fun choose(aspects: List<Float>, screenAspect: Float, preferredCount: Int, allowFill: Boolean, random: Random): Choice
    {
        var count = min(preferredCount, aspects.size)
        while (count > 1)
        {
            val choice = chooseFor(aspects.subList(0, count), screenAspect, random)
            if (choice != null)
            {
                return choice
            }
            count--
        }
        if (allowFill && cropFraction(aspects[0], screenAspect) <= MAX_CROP)
        {
            return Choice(FILL, intArrayOf(0))
        }
        return Choice(SINGLE, intArrayOf(0))
    }

    /** Share of a photo's area lost when it is centre-cropped to fill a cell. */
    fun cropFraction(photoAspect: Float, cellAspect: Float): Float
    {
        return 1f - min(photoAspect, cellAspect) / max(photoAspect, cellAspect)
    }

    private fun chooseFor(aspects: List<Float>, screenAspect: Float, random: Random): Choice?
    {
        val fitting = ArrayList<Choice>()
        for (template in TEMPLATES)
        {
            if (template.cells.size != aspects.size)
            {
                continue
            }
            val placement = bestPlacement(template, aspects, screenAspect)
            if (placement != null)
            {
                fitting.add(Choice(template, placement))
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
