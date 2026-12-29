package io.github.alexmuraru27.ownyourframe.slideshow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaylistTest
{
    @Test
    fun sequentialSyncKeepsPositionAndSkipsDeletedPhotos()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg", "c.jpg", "d.jpg"), random = false)
        assertEquals(listOf("a.jpg", "b.jpg"), playlist.peek(2))
        playlist.take(playlist.peek(2))

        playlist.sync(listOf("a.jpg", "c.jpg", "d.jpg"), random = false)
        assertEquals(listOf("c.jpg"), playlist.peek(1))
    }

    @Test
    fun randomSyncPlaysNewUploadsNext()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg"), random = true)
        playlist.take(playlist.peek(1))

        playlist.sync(listOf("a.jpg", "b.jpg", "new.jpg"), random = true)
        assertEquals(listOf("new.jpg"), playlist.peek(1))
    }

    @Test
    fun peekStopsAtTheEnd()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg"), random = false)
        assertEquals(listOf("a.jpg", "b.jpg"), playlist.peek(4))
        playlist.take(playlist.peek(2))
        assertTrue(playlist.peek(4).isEmpty())
    }

    @Test
    fun takingALaterPhotoKeepsTheSkippedOnesNext()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg", "c.jpg", "d.jpg"), random = false)
        playlist.take(listOf("a.jpg", "c.jpg"))
        assertEquals(listOf("b.jpg", "d.jpg"), playlist.peek(4))
    }

    @Test
    fun shuffleSpreadsShotsOfTheSameMomentApart()
    {
        // 20 bursts of 3 shots one second apart, a day apart from each other, plus 40 photos without a time.
        val names = ArrayList<String>()
        for (day in 1..20)
        {
            for (second in 0..2)
            {
                names.add("IMG_202603%02d_12000%d.jpg".format(day, second))
            }
        }
        for (index in 1..40)
        {
            names.add("photo$index.jpg")
        }

        for (seed in 1..20)
        {
            val order = PhotoShuffle.spread(names, Random(seed))
            assertEquals(names.toSet(), order.toSet())
            for (day in 1..20)
            {
                val positions = order.withIndex().filter { it.value.startsWith("IMG_202603%02d".format(day)) }.map { it.index }
                val closest = positions.zipWithNext { a, b -> b - a }.minOrNull() ?: 0
                // A burst of 3 in 100 photos gets stretches of ~33; even with the wobble they stay well apart.
                assertTrue("burst $day too close: $positions", closest >= 15)
            }
        }
    }

    @Test
    fun captureTimeIsReadFromCommonCameraNames()
    {
        val expected = PhotoShuffle.captureSeconds("20260303_205228.jpg")
        assertEquals(expected, PhotoShuffle.captureSeconds("IMG_20260303_205228.jpg"))
        assertEquals(expected, PhotoShuffle.captureSeconds("PXL_20260303_205228123.jpg"))
        assertEquals(expected, PhotoShuffle.captureSeconds("20260303_205228(0).jpg"))
        assertNull(PhotoShuffle.captureSeconds("holiday.jpg"))
        assertNull(PhotoShuffle.captureSeconds("20261399_999999.jpg"))
    }
}
