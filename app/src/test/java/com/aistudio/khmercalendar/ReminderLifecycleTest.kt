package com.aistudio.khmercalendar

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.aistudio.khmercalendar.alarm.AlarmReceiver
import com.aistudio.khmercalendar.alarm.BootReceiver
import com.aistudio.khmercalendar.alarm.cancelReminder
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.data.LocalData
import com.aistudio.khmercalendar.widget.AgendaRepository
import com.aistudio.khmercalendar.widget.TimerWidgetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A calendar event is stored as a reminder. When its reminder rings the event
 * must stay in the calendar; only alarm-only entries (work-shift reminders, the
 * home-screen countdown timer) are done with once they fire.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderLifecycleTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val now get() = System.currentTimeMillis()

    @Before
    fun clear() = LocalData.eraseAll(context)

    private fun reminder(code: Int, atMs: Long, kind: String, title: String = "Dentist") =
        AppStore.Reminder(code, atMs, title, "", null, false, kind, null)

    /** What the system does when the alarm is due. */
    private fun ring(r: AppStore.Reminder) {
        AlarmReceiver().onReceive(
            context,
            Intent(context, AlarmReceiver::class.java)
                .putExtra("requestCode", r.requestCode)
                .putExtra("title", r.title)
                .putExtra("message", r.message)
                .putExtra("kind", r.kind)
        )
    }

    private fun storedCodes() = AppStore.getReminders(context).map { it.requestCode }.toSet()

    @Test
    fun calendarEventStaysAfterItsReminderRings() {
        val event = reminder(100_001, now - 1_000, "reminder")
        AppStore.saveReminders(context, listOf(event))

        ring(event)

        assertEquals(setOf(100_001), storedCodes())
        // It still rang, and it is still on the widgets for today.
        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications
        assertEquals(1, notifications.size)
        assertEquals(listOf("Dentist"), AgendaRepository.load(context).filter { it.isEvent }.map { it.text })
    }

    @Test
    fun shiftReminderIsDroppedOnceItRings() {
        val shift = reminder(300_001, now - 1_000, "shift", "Work · Day")
        AppStore.saveReminders(context, listOf(shift))

        ring(shift)

        assertTrue(storedCodes().isEmpty())
    }

    @Test
    fun rebootKeepsPastEvents_andRearmsOnlyAlarmsStillToCome() {
        val pastEvent = reminder(100_001, now - 3_600_000, "reminder", "Yesterday's dentist")
        val futureEvent = reminder(100_002, now + 3_600_000, "reminder", "Meeting")
        val pastShift = reminder(300_001, now - 3_600_000, "shift", "Work · Night")
        val pastTimer = reminder(TimerWidgetState.TIMER_REQUEST_CODE, now - 60_000, "timer", "Timer finished!")
        AppStore.saveReminders(context, listOf(pastEvent, futureEvent, pastShift, pastTimer))

        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertEquals(setOf(100_001, 100_002), storedCodes())
        val armedAt = shadowOf(context.getSystemService(AlarmManager::class.java))
            .scheduledAlarms.map { it.triggerAtMs }
        assertTrue("future event re-armed", futureEvent.triggerMs in armedAt)
        assertFalse("past event must not ring again", pastEvent.triggerMs in armedAt)
    }

    @Test
    fun deletingAFiredEventStillRemovesIt() {
        val event = reminder(100_001, now - 1_000, "reminder")
        AppStore.saveReminders(context, listOf(event))
        ring(event)

        // What the day dialog's delete button does.
        cancelReminder(context, event.requestCode)

        assertTrue(storedCodes().isEmpty())
    }
}
