package io.github.alexmuraru27.ownyourframe.slideshow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CollagesTest
{
    private val lying = 1280f / 800f
    private val standing = 800f / 1280f
    private val portrait = 3f / 4f
    private val landscape = 4f / 3f
    private val wide = 16f / 9f

    @Test
    fun everyChosenLayoutKeepsCroppingWithinTheLimit()
    {
        val random = Random(42)
        val shapes = listOf(portrait, landscape, wide, 1f, 9f / 16f, 3f)
        for (screen in listOf(lying, standing))
        {
            repeat(500) {
                val aspects = List(8) { shapes[random.nextInt(shapes.size)] }
                val choice = Collages.choose(aspects, screen, 5, true, random)
                assertTrue(0 in choice.photoForCell)
                assertTrue(choice.photoForCell.size <= Collages.MAX_PHOTOS)
                if (choice.template === Collages.SINGLE)
                {
                    return@repeat
                }
                for ((cellIndex, cell) in choice.template.cells.withIndex())
                {
                    val crop = Collages.cropFraction(aspects[choice.photoForCell[cellIndex]], cell.aspect(screen))
                    assertTrue("${choice.template.id} crops $crop", crop <= Collages.MAX_CROP)
                }
            }
        }
    }

    @Test
    fun lyingFrameShowsLandscapesAloneAndPairsPortraits()
    {
        val alone = Collages.choose(listOf(landscape, portrait, portrait), lying, 2, true, Random(1))
        assertSame(Collages.FILL, alone.template)

        // The partner is the next portrait, even with landscapes in between.
        val pair = Collages.choose(listOf(portrait, landscape, wide, portrait), lying, 2, true, Random(1))
        assertEquals(setOf(0, 3), pair.photoForCell.toSet())
        assertTrue(pair.template.cells.all { it.height == 1f })
    }

    @Test
    fun standingFrameShowsPortraitsAloneAndStacksLandscapes()
    {
        val alone = Collages.choose(listOf(portrait, landscape, landscape), standing, 2, true, Random(1))
        assertSame(Collages.FILL, alone.template)

        val pair = Collages.choose(listOf(landscape, portrait, wide), standing, 2, true, Random(1))
        assertEquals(setOf(0, 2), pair.photoForCell.toSet())
        assertTrue(pair.template.cells.all { it.width == 1f })
    }

    @Test
    fun photoWithoutPartnerIsShownWhole()
    {
        val choice = Collages.choose(listOf(portrait, landscape, landscape), lying, 2, true, Random(1))
        assertSame(Collages.SINGLE, choice.template)
        val panorama = 8f
        assertSame(Collages.SINGLE, Collages.choose(listOf(panorama, panorama), lying, 2, true, Random(1)).template)
    }

    @Test
    fun biggerCollagesAppearSometimes()
    {
        val random = Random(3)
        val aspects = listOf(landscape, portrait, landscape, wide, portrait, landscape)
        var big = 0
        repeat(400) {
            if (Collages.choose(aspects, lying, 5, true, random).template.cells.size >= 3)
            {
                big++
            }
        }
        assertTrue("$big big collages", big in 40..160)
        repeat(100) {
            assertTrue(Collages.choose(aspects, lying, 2, true, random).template.cells.size <= 2)
        }
    }

    @Test
    fun fillOnlyZoomsPhotosThatLoseLittle()
    {
        assertSame(Collages.FILL, Collages.choose(listOf(wide), lying, 1, true, Random(1)).template)
        assertSame(Collages.SINGLE, Collages.choose(listOf(portrait), lying, 1, true, Random(1)).template)
        assertSame(Collages.SINGLE, Collages.choose(listOf(wide), lying, 1, false, Random(1)).template)
    }
}
