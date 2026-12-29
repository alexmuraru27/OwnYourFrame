package io.github.alexmuraru27.ownyourframe.slideshow

import kotlin.random.Random

/** Playback order over photo names. Keeps its position when the library changes underneath it. */
class Playlist
{
    private var order: List<String> = emptyList()
    private var index = -1

    val isEmpty: Boolean
        get() = order.isEmpty()

    fun reset(sortedNames: List<String>, random: Boolean)
    {
        order = orderFor(sortedNames, random)
        index = -1
    }

    /**
     * Applies an updated library. Deleted photos disappear; new photos are played next in random mode
     * and at their sorted position in sequential mode.
     */
    fun sync(sortedNames: List<String>, random: Boolean)
    {
        val current = order.getOrNull(index)
        if (!random)
        {
            order = sortedNames
            index = sequentialIndexOf(sortedNames, current)
            return
        }

        val present = HashSet(sortedNames)
        val known = HashSet(order)
        val played = order.subList(0, index + 1).filter { it in present }
        val remaining = order.subList(index + 1, order.size).filter { it in present }
        val added = sortedNames.filter { it !in known }.shuffled()
        order = played + added + remaining
        index = played.size - 1
    }

    /** The next up to [count] names, without consuming them. Empty at the end of the list. */
    fun peek(count: Int): List<String>
    {
        val from = index + 1
        val to = minOf(order.size, from + count)
        if (from >= to)
        {
            return emptyList()
        }
        return order.subList(from, to).toList()
    }

    /** Consumes [names] from the upcoming photos; photos they skipped over stay next in line, in order. */
    fun take(names: Collection<String>)
    {
        val upcoming = order.subList(index + 1, order.size)
        val taken = upcoming.filter { it in names }
        val rest = upcoming.filter { it !in names }
        order = order.subList(0, index + 1) + taken + rest
        index += taken.size
    }

    private fun orderFor(sortedNames: List<String>, random: Boolean): List<String>
    {
        if (random)
        {
            return PhotoShuffle.spread(sortedNames, Random.Default)
        }
        return sortedNames
    }

    private fun sequentialIndexOf(sortedNames: List<String>, current: String?): Int
    {
        if (current == null)
        {
            return -1
        }
        val found = sortedNames.binarySearch(current, String.CASE_INSENSITIVE_ORDER)
        if (found >= 0)
        {
            return found
        }
        val insertionPoint = -(found + 1)
        return insertionPoint - 1
    }
}
