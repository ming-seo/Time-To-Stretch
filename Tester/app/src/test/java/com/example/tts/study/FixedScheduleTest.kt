package com.example.tts.study

import com.example.tts.stretch.StretchKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixedScheduleTest {

    private val hour = 60 * 60_000L

    @Test
    fun `due once the interval has passed`() {
        assertFalse(FixedSchedule.isDue(now = hour - 1, since = 0, intervalMs = hour))
        assertTrue(FixedSchedule.isDue(now = hour, since = 0, intervalMs = hour))
    }

    @Test
    fun `minutes left round up`() {
        assertEquals(60, FixedSchedule.minutesLeft(now = 0, since = 0, intervalMs = hour))
        assertEquals(1, FixedSchedule.minutesLeft(now = hour - 1_000, since = 0, intervalMs = hour))
        assertEquals(0, FixedSchedule.minutesLeft(now = hour + 5_000, since = 0, intervalMs = hour))
    }

    @Test
    fun `neck and full body take turns`() {
        assertEquals(StretchKind.BODY, FixedSchedule.after(StretchKind.NECK))
        assertEquals(StretchKind.NECK, FixedSchedule.after(StretchKind.BODY))
    }
}
