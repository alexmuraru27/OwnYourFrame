package io.github.alexmuraru27.ownyourframe.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime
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

    @Test
    fun sleepHoursMayRunPastMidnight()
    {
        val sleepAt = 22 * 60
        val wakeAt = 7 * 60
        // A sleep alarm that fires late in the morning (after the boot clock jumped) must not turn the screen off.
        assertFalse(SleepSchedule.isSleepTime(LocalTime.of(11, 0), sleepAt, wakeAt))
        assertTrue(SleepSchedule.isSleepTime(LocalTime.of(22, 0), sleepAt, wakeAt))
        assertTrue(SleepSchedule.isSleepTime(LocalTime.of(3, 30), sleepAt, wakeAt))
        assertFalse(SleepSchedule.isSleepTime(LocalTime.of(7, 0), sleepAt, wakeAt))

        assertTrue(SleepSchedule.isSleepTime(LocalTime.of(14, 0), 13 * 60, 15 * 60))
        assertFalse(SleepSchedule.isSleepTime(LocalTime.of(15, 0), 13 * 60, 15 * 60))
        assertFalse(SleepSchedule.isSleepTime(LocalTime.of(9, 0), 9 * 60, 9 * 60))
    }
}
