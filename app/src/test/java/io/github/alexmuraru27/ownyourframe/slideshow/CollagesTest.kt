package io.github.alexmuraru27.ownyourframe.slideshow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CollagesTest
{
    private val screen = 1280f / 800f
    private val portrait = 3f / 4f
    private val landscape = 4f / 3f
    private val wide = 16f / 9f

    @Test
    fun everyChosenLayoutKeepsCroppingWithinTheLimit()
    {
        val random = Random(42)
        val shapes = listOf(portrait, landscape, wide, 1f, 9f / 16f)
        repeat(500) {
            val aspects = List(5) { shapes[random.nextInt(shapes.size)] }
            val choice = Collages.choose(aspects, screen, 5, true, random)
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

    @Test
    fun fourLandscapesUseTheGrid()
    {
        val choice = Collages.choose(listOf(wide, wide, landscape, wide), screen, 4, false, Random(1))
        assertEquals("grid", choice.template.id)
    }

    @Test
    fun portraitsGoIntoTallCells()
    {
        val choice = Collages.choose(listOf(landscape, portrait, landscape), screen, 3, false, Random(1))
        assertEquals(3, choice.template.cells.size)
        val portraitCell = choice.template.cells[choice.photoForCell.indexOf(1)]
        assertTrue(portraitCell.aspect(screen) < 1f)
    }

    @Test
    fun photosThatFitNoLayoutAreShownAlone()
    {
        val panorama = 4f
        val choice = Collages.choose(listOf(panorama, panorama), screen, 2, false, Random(1))
        assertSame(Collages.SINGLE, choice.template)
    }

    @Test
    fun fillOnlyZoomsPhotosThatLoseLittle()
    {
        assertSame(Collages.FILL, Collages.choose(listOf(wide), screen, 1, true, Random(1)).template)
        assertSame(Collages.SINGLE, Collages.choose(listOf(portrait), screen, 1, true, Random(1)).template)
        assertSame(Collages.SINGLE, Collages.choose(listOf(wide), screen, 1, false, Random(1)).template)
    }

    @Test
    fun preferredCountNeverExceedsTheLimit()
    {
        val random = Random(7)
        repeat(200) {
            assertTrue(Collages.preferredCount(random, 3) in 1..3)
        }
        assertEquals(1, Collages.preferredCount(random, 1))
    }
}
