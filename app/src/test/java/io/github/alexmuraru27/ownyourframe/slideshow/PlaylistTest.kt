package io.github.alexmuraru27.ownyourframe.slideshow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistTest
{
    @Test
    fun sequentialSyncKeepsPositionAndSkipsDeletedPhotos()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg", "c.jpg", "d.jpg"), random = false)
        assertEquals("a.jpg", playlist.next())
        assertEquals("b.jpg", playlist.next())

        playlist.sync(listOf("a.jpg", "c.jpg", "d.jpg"), random = false)
        assertEquals("c.jpg", playlist.next())
    }

    @Test
    fun randomSyncPlaysNewUploadsNext()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg", "b.jpg"), random = true)
        playlist.next()

        playlist.sync(listOf("a.jpg", "b.jpg", "new.jpg"), random = true)
        assertEquals("new.jpg", playlist.next())
    }

    @Test
    fun nextReturnsNullAtTheEnd()
    {
        val playlist = Playlist()
        playlist.reset(listOf("a.jpg"), random = false)
        assertEquals("a.jpg", playlist.next())
        assertNull(playlist.next())
    }
}
