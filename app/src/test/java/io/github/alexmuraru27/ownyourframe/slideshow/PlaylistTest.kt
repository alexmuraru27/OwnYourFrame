package io.github.alexmuraru27.ownyourframe.slideshow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTest
{
    @Test
    fun sequentialSyncKeepsPositionAndSkipsDeletedPhotos()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg", "c.jpg", "d.jpg"), random = false)
        assertEquals(listOf("a.jpg", "b.jpg"), playlist.peek(2))
        playlist.advance(2)

        playlist.sync(listOf("a.jpg", "c.jpg", "d.jpg"), random = false)
        assertEquals(listOf("c.jpg"), playlist.peek(1))
    }

    @Test
    fun randomSyncPlaysNewUploadsNext()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg"), random = true)
        playlist.advance(1)

        playlist.sync(listOf("a.jpg", "b.jpg", "new.jpg"), random = true)
        assertEquals(listOf("new.jpg"), playlist.peek(1))
    }

    @Test
    fun peekStopsAtTheEnd()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg"), random = false)
        assertEquals(listOf("a.jpg", "b.jpg"), playlist.peek(4))
        playlist.advance(2)
        assertTrue(playlist.peek(4).isEmpty())
    }
}
