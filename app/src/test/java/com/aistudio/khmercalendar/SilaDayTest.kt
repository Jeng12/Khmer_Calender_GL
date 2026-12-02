package com.aistudio.khmercalendar

import com.aistudio.khmercalendar.alarm.SilaNotifier
import com.aistudio.khmercalendar.calendar.KhmerCalendarHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

class SilaDayTest {

    private fun khmer(date: LocalDate) =
        KhmerCalendarHelper.getKhmerDate(date.year, date.monthValue, date.dayOfMonth)

    private fun days(from: LocalDate, to: LocalDate): Sequence<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }

    @Test
    fun silaDaysAreTheEighthAndFifteenthWaxingTheEighthWaningAndTheLastWaningDay() {
        days(LocalDate.of(2024, 1, 1), LocalDate.of(2028, 12, 31)).forEach { date ->
            val kd = khmer(date)
            // The last waning day is the one before a new month starts (១ កើត).
            val tomorrow = khmer(date.plusDays(1))
            val lastWaningDay = !kd.isWaxing && tomorrow.isWaxing && tomorrow.lunarDayVal == 1
            val expected = if (kd.isWaxing) {
                kd.lunarDayVal == 8 || kd.lunarDayVal == 15
            } else {
                kd.lunarDayVal == 8 || lastWaningDay
            }
            assertEquals("$date (${kd.lunarDayName})", expected, kd.isSilaDay)
            assertEquals(kd.isSilaDay, SilaNotifier.isSilaDay(date))
        }
    }

    @Test
    fun lastWaningDayIsTheFourteenthOrFifteenth() {
        days(LocalDate.of(2025, 1, 1), LocalDate.of(2027, 12, 31))
            .map { khmer(it) }
            .filter { it.isSilaDay && !it.isWaxing && it.lunarDayVal != 8 }
            .forEach { kd -> assertTrue(kd.lunarDayName, kd.lunarDayVal == 14 || kd.lunarDayVal == 15) }
    }

    @Test
    fun silaDaysAreSixToEightDaysApart() {
        val silaDays = days(LocalDate.of(2025, 1, 1), LocalDate.of(2027, 12, 31))
            .filter { SilaNotifier.isSilaDay(it) }
            .toList()
        // Four per lunar month: about 49 a year.
        assertTrue(silaDays.size in 140..155)
        silaDays.zipWithNext().forEach { (a, b) ->
            val gap = ChronoUnit.DAYS.between(a, b)
            assertTrue("$a → $b is $gap days", gap in 6..8)
        }
    }

    @Test
    fun visakBocheaIsASilaDay() {
        val visak = days(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30))
            .first { khmer(it).holiday?.contains("វិសាខបូជា") == true }
        assertTrue(SilaNotifier.isSilaDay(visak))
    }

    @Test
    fun nextTriggerIsSixInTheMorningOfTheNextSilaDay() {
        val silaDay = days(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)).first { SilaNotifier.isSilaDay(it) }

        // Before 06:00 on a Sila day: that same morning.
        assertEquals(silaDay.atTime(6, 0), SilaNotifier.nextTrigger(silaDay.atTime(5, 59)))

        // From 06:00 on: the following Sila day.
        val next = SilaNotifier.nextTrigger(silaDay.atTime(6, 0))
        assertNotNull(next)
        assertTrue(next!!.toLocalDate().isAfter(silaDay))
        assertTrue(SilaNotifier.isSilaDay(next.toLocalDate()))
        assertEquals(SilaNotifier.NOTIFY_TIME, next.toLocalTime())
        days(silaDay.plusDays(1), next.toLocalDate().minusDays(1)).forEach {
            assertFalse("$it was skipped", SilaNotifier.isSilaDay(it))
        }
    }

    @Test
    fun nextTriggerIsAlwaysInTheFuture() {
        var now = LocalDateTime.of(2026, 1, 1, 12, 0)
        repeat(60) {
            val next = SilaNotifier.nextTrigger(now)!!
            assertTrue(next.isAfter(now))
            now = next
        }
    }
}
