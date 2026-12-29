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
            val aspects = List(4) { shapes[random.nextInt(shapes.size)] }
            val choice = Collages.choose(aspects, screen, 4, random)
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
        val choice = Collages.choose(listOf(wide, wide, landscape, wide), screen, 4, Random(1))
        assertEquals("grid", choice.template.id)
    }

    @Test
    fun portraitsGoIntoTallCells()
    {
        val choice = Collages.choose(listOf(landscape, portrait, landscape), screen, 3, Random(1))
        assertEquals(3, choice.template.cells.size)
        val portraitCell = choice.template.cells[choice.photoForCell.indexOf(1)]
        assertTrue(portraitCell.aspect(screen) < 1f)
    }

    @Test
    fun photosThatFitNoLayoutAreShownAlone()
    {
        val panorama = 4f
        val choice = Collages.choose(listOf(panorama, panorama), screen, 2, Random(1))
        assertSame(Collages.SINGLE, choice.template)
    }
}
