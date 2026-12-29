package io.github.alexmuraru27.ownyourframe.display

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepScheduleTest
{
    private val zone = ZoneId.of("Europe/Bucharest")

    @Test
    fun nextOccurrenceIsLaterTodayOrTomorrow()
    {
        val evening = ZonedDateTime.of(2026, 12, 29, 21, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2026, 12, 29, 22, 0, 0, 0, zone), SleepSchedule.nextOccurrence(evening, 22 * 60))
        assertEquals(ZonedDateTime.of(2026, 12, 30, 7, 0, 0, 0, zone), SleepSchedule.nextOccurrence(evening, 7 * 60))
    }

    @Test
    fun exactlyNowMeansTomorrow()
    {
        val now = ZonedDateTime.of(2026, 12, 29, 22, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2026, 12, 30, 22, 0, 0, 0, zone), SleepSchedule.nextOccurrence(now, 22 * 60))
    }
}
