package com.aistudio.khmercalendar

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aistudio.khmercalendar.alarm.deleteSyncedEvent
import com.aistudio.khmercalendar.alarm.disarmAlarm
import com.aistudio.khmercalendar.alarm.rearmReminders
import com.aistudio.khmercalendar.alarm.scheduleReminder
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.data.CalendarApiEvent
import com.aistudio.khmercalendar.data.CalendarApiMonthOverlays
import com.aistudio.khmercalendar.data.LocalData
import com.aistudio.khmercalendar.data.SyncRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * Events that reach the phone through cloud sync (made on another device or
 * the web) must ring like the ones made on the phone, and their alarm must
 * follow the event when it changes or is deleted.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncedEventAlarmTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun clear() = LocalData.eraseAll(context)

    private fun inDays(days: Long, hour: Int = 9): OffsetDateTime =
        OffsetDateTime.now().plusDays(days).withHour(hour).withMinute(0).withSecond(0).withNano(0)

    private fun OffsetDateTime.ms() = toInstant().toEpochMilli()

    private fun event(
        id: String,
        start: OffsetDateTime,
        title: String = "Meeting",
        remindBefore: Int? = 0,
        allDay: Boolean = false,
        description: String? = null
    ) = CalendarApiEvent(
        id = id,
        title = title,
        description = description,
        startsAt = start.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
        endsAt = null,
        allDay = allDay,
        location = null,
        color = null,
        reminderMinutesBefore = remindBefore
    )

    /** What a month refresh does with the events the server returned. */
    private fun sync(vararg events: CalendarApiEvent) {
        val first = OffsetDateTime.parse(events.first().startsAt)
        SyncRepository.materializeMonthOverlays(
            context,
            CalendarApiMonthOverlays(first.year, first.monthValue, emptyList(), events.toList(), emptyList(), emptyList())
        )
    }

    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private fun armedAt() = alarms.map { it.triggerAtMs }

    @Test
    fun eventFromAnotherDevice_ringsAtItsStart_withTheUsersRingtone() {
        AppStore.setRingtoneUri(context, "content://media/internal/audio/media/7")
        AppStore.setInsistent(context, true)
        val start = inDays(2)

        sync(event("web-1", start))

        assertEquals(listOf(start.ms()), armedAt())
        val stored = AppStore.getReminders(context).single()
        assertEquals("web-1", stored.remoteEventId)
        assertEquals(start.ms(), stored.triggerMs)
        assertEquals("content://media/internal/audio/media/7", stored.ringtoneUri)
        assertTrue(stored.insistent)
        val ring = shadowOf(alarms.single().operation).savedIntent
        assertEquals("Meeting", ring.getStringExtra("title"))
        assertEquals("content://media/internal/audio/media/7", ring.getStringExtra("ringtoneUri"))
    }

    @Test
    fun remindsAsManyMinutesBeforeAsTheEventAsks() {
        val start = inDays(2)

        sync(event("web-1", start, remindBefore = 30))

        assertEquals(listOf(start.ms() - 30 * 60_000L), armedAt())
        // The calendar still shows the event at its own time.
        assertEquals(start.ms(), AppStore.getReminders(context).single().triggerMs)
    }

    @Test
    fun movingTheEvent_movesItsAlarm() {
        val first = inDays(2)
        val moved = inDays(3, hour = 14)

        sync(event("web-1", first))
        sync(event("web-1", moved))

        assertEquals(listOf(moved.ms()), armedAt())
        assertEquals(1, AppStore.getReminders(context).size)
    }

    @Test
    fun unchangedEvent_isNotArmedAgainOnEverySync() {
        val start = inDays(2)
        sync(event("web-1", start))
        // Take the alarm away behind the app's back: an unchanged event must
        // not be re-armed by the next sync.
        disarmAlarm(context, AppStore.getReminders(context).single().requestCode)

        sync(event("web-1", start))

        assertTrue(armedAt().isEmpty())
    }

    @Test
    fun eventInThePast_isKeptWithoutAnAlarm() {
        sync(event("web-1", OffsetDateTime.now().minusHours(2).withNano(0)))

        assertTrue(armedAt().isEmpty())
        assertEquals(1, AppStore.getReminders(context).size)
    }

    @Test
    fun eventMovedIntoThePast_losesItsAlarm() {
        sync(event("web-1", inDays(2)))
        sync(event("web-1", OffsetDateTime.now().minusHours(2).withNano(0)))

        assertTrue(armedAt().isEmpty())
    }

    @Test
    fun allDayEvent_doesNotRingAtMidnight() {
        sync(event("web-1", inDays(2, hour = 0), allDay = true))
        rearmReminders(context)

        assertTrue(armedAt().isEmpty())
        assertTrue(AppStore.getReminders(context).single().silent)
    }

    @Test
    fun eventDeletedThroughSync_losesItsAlarm() {
        sync(event("web-1", inDays(2)))

        deleteSyncedEvent(context, "web-1")

        assertTrue(armedAt().isEmpty())
        assertTrue(AppStore.getReminders(context).isEmpty())
    }

    @Test
    fun ownEvent_keepsItsOneAlarmWhenItComesBackFromTheServer() {
        val start = inDays(2)
        scheduleReminder(context, 100_001, start.ms(), "Dentist", "Monday")

        // The server's copy of the event this phone uploaded.
        sync(event("srv-9", start, title = "Dentist", description = "Monday"))

        assertEquals(listOf(start.ms()), armedAt())
        val stored = AppStore.getReminders(context).single()
        assertEquals(100_001, stored.requestCode)
        assertEquals("srv-9", stored.remoteEventId)
    }

    @Test
    fun appStart_rearmsRemindersStillToCome_only() {
        val now = System.currentTimeMillis()
        fun r(code: Int, at: Long, kind: String = "reminder", silent: Boolean = false) =
            AppStore.Reminder(code, at, "R$code", "", null, false, kind, null, silent = silent)
        AppStore.saveReminders(
            context,
            listOf(
                r(1, now + 3_600_000),                   // synced earlier, never armed
                r(2, now + 3_600_000, silent = true),    // all-day event
                r(3, now - 3_600_000),                   // already rang
                r(4, now + 7_200_000, kind = "shift")    // regenerated by the work schedule
            )
        )

        rearmReminders(context)

        assertEquals(listOf(now + 3_600_000), armedAt())
    }
}
