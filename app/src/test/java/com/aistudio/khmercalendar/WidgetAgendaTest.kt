package com.aistudio.khmercalendar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aistudio.khmercalendar.alarm.scheduleReminder
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.data.LocalData
import com.aistudio.khmercalendar.widget.AgendaRepository
import com.aistudio.khmercalendar.widget.TimerWidgetState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetAgendaTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }

    @Before
    fun clear() = LocalData.eraseAll(context)

    @Test
    fun eachNoteOfADayIsItsOwnLine() {
        val (y, m, d) = Triple(tomorrow.get(Calendar.YEAR), tomorrow.get(Calendar.MONTH) + 1, tomorrow.get(Calendar.DAY_OF_MONTH))
        AppStore.addNote(context, y, m, d, "Buy rice")
        AppStore.addNote(context, y, m, d, "Call mum")
        AppStore.addNote(context, y, m, d, "Pay rent")

        val notes = AgendaRepository.load(context).filter { !it.isEvent }
        assertEquals(listOf("Buy rice", "Call mum", "Pay rent"), notes.map { it.text })
        notes.forEach { assertEquals(d, it.day) }
    }

    @Test
    fun countdownTimerAndShiftAlarmsAreNotEvents() {
        val inOneHour = System.currentTimeMillis() + 3_600_000L
        scheduleReminder(context, 100_001, inOneHour, "Dentist", "")
        scheduleReminder(context, TimerWidgetState.TIMER_REQUEST_CODE, inOneHour, "Timer finished!", "", kind = "timer")
        scheduleReminder(context, 300_001, inOneHour, "Night shift", "", kind = "shift")

        val events = AgendaRepository.load(context).filter { it.isEvent }
        assertEquals(listOf("Dentist"), events.map { it.text })
    }
}
