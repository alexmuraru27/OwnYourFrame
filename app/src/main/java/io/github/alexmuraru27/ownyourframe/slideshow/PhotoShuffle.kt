package io.github.alexmuraru27.ownyourframe.slideshow

import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.random.Random

/**
 * Shuffles photos so shots from the same moment (bursts, several shots of one scene) end up far apart instead of
 * next to each other. Photos taken within [MOMENT_GAP_SECONDS] of each other form a moment; a moment of k photos
 * gets k evenly spaced stretches of the order, starting at a random offset, one photo per stretch.
 */
object PhotoShuffle
{
    private const val MOMENT_GAP_SECONDS = 20L * 60L

    // Camera file names such as 20260303_205228.jpg, IMG_20260303_205228.jpg or PXL_20260303_205228123.jpg.
    private val TIMESTAMP = Regex("""(\d{4})(\d{2})(\d{2})[_-]?(\d{2})(\d{2})(\d{2})""")

    fun spread(names: List<String>, random: Random): List<String>
    {
        val keys = HashMap<String, Double>()
        for (moment in moments(names))
        {
            val slot = 1.0 / moment.size
            val offset = random.nextDouble()
            for ((position, name) in moment.shuffled(random).withIndex())
            {
                val wobble = (random.nextDouble() - 0.5) * WOBBLE
                keys[name] = (position + offset + wobble) * slot
            }
        }
        return names.sortedBy { keys.getValue(it) }
    }

    /** Groups photos by capture time read from their names; photos without one are moments of their own. */
    private fun moments(names: List<String>): List<List<String>>
    {
        val result = ArrayList<List<String>>()
        val timed = ArrayList<Pair<Long, String>>()
        for (name in names)
        {
            val seconds = captureSeconds(name)
            if (seconds == null)
            {
                result.add(listOf(name))
            }
            else
            {
                timed.add(Pair(seconds, name))
            }
        }
        timed.sortBy { it.first }
        var current = ArrayList<String>()
        var previous = Long.MIN_VALUE
        for ((seconds, name) in timed)
        {
            if (current.isNotEmpty() && seconds - previous > MOMENT_GAP_SECONDS)
            {
                result.add(current)
                current = ArrayList()
            }
            current.add(name)
            previous = seconds
        }
        if (current.isNotEmpty())
        {
            result.add(current)
        }
        return result
    }

    fun captureSeconds(name: String): Long?
    {
        val match = TIMESTAMP.find(name) ?: return null
        val parts = match.groupValues.drop(1).map { it.toInt() }
        return try
        {
            LocalDateTime.of(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5]).toEpochSecond(ZoneOffset.UTC)
        }
        catch (e: java.time.DateTimeException)
        {
            null
        }
    }

    /** Small per-photo variation, in stretches; same-moment photos stay at least 1 - WOBBLE stretches apart. */
    private const val WOBBLE = 0.2
}
