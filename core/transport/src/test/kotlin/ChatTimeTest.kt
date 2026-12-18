package io.github.domenicogaudioso.mychat.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ChatTimeTest {
    private val rome = ZoneId.of("Europe/Rome")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) =
        LocalDateTime.of(y, m, d, h, min).atZone(rome).toInstant().toEpochMilli()

    private val now = at(2026, 12, 18, 10, 0)

    @Test
    fun clockShowsHoursAndMinutes() {
        assertEquals("09:05", ChatTime.clock(at(2026, 12, 18, 9, 5), rome))
        assertEquals("", ChatTime.clock(0L, rome))
    }

    @Test
    fun dayLabelsLikeWhatsApp() {
        assertEquals("Oggi", ChatTime.dayLabel(at(2026, 12, 18, 0, 1), now, rome))
        assertEquals("Ieri", ChatTime.dayLabel(at(2026, 12, 17, 23, 59), now, rome))
        assertEquals("Lunedì 14 dicembre", ChatTime.dayLabel(at(2026, 12, 14, 12, 0), now, rome))
        assertEquals("3 marzo 2025", ChatTime.dayLabel(at(2025, 3, 3, 12, 0), now, rome))
    }

    @Test
    fun chatListLabels() {
        assertEquals("08:30", ChatTime.listLabel(at(2026, 12, 18, 8, 30), now, rome))
        assertEquals("Ieri", ChatTime.listLabel(at(2026, 12, 17, 8, 30), now, rome))
        assertEquals("Martedì", ChatTime.listLabel(at(2026, 12, 15, 8, 30), now, rome))
        assertEquals("01/12/26", ChatTime.listLabel(at(2026, 12, 1, 8, 30), now, rome))
    }

    @Test
    fun separatorsAppearWhenTheDayChanges() {
        val times = listOf(at(2026, 12, 17, 22, 0), at(2026, 12, 17, 23, 0), at(2026, 12, 18, 0, 10), at(2026, 12, 18, 9, 0))
        assertTrue(ChatTime.startsNewDay(null, times[0], rome))
        assertFalse(ChatTime.startsNewDay(times[0], times[1], rome))
        assertTrue(ChatTime.startsNewDay(times[1], times[2], rome))
        assertEquals(2, ChatTime.dayBreaks(times, rome))
        assertEquals(0, ChatTime.dayBreaks(listOf(0L, 0L), rome))
    }
}
