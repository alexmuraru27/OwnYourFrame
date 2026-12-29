package io.github.alexmuraru27.ownyourframe.slideshow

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

    /** Returns the next name, or null at the end of the list. */
    fun next(): String?
    {
        if (index + 1 >= order.size)
        {
            return null
        }
        index++
        return order[index]
    }

    fun previous(): String?
    {
        if (order.isEmpty())
        {
            return null
        }
        index--
        if (index < 0)
        {
            index = order.size - 1
        }
        return order[index]
    }

    private fun orderFor(sortedNames: List<String>, random: Boolean): List<String>
    {
        if (random)
        {
            return sortedNames.shuffled()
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
