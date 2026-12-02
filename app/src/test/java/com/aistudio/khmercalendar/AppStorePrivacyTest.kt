package com.aistudio.khmercalendar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aistudio.khmercalendar.data.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppStorePrivacyTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CalendarApiRepository.setAuthSession(null)
        AuthStore.clearForTests(context)
        AppStore.clearLocalUserData(context)
        AppStore.setCloudSyncEnabled(context, true)
    }

    @After
    fun tearDown() {
        AppStore.clearLocalUserData(context)
        AuthStore.clearForTests(context)
        CalendarApiRepository.setAuthSession(null)
        AppStore.setCloudSyncEnabled(context, true)
    }

    @Test
    fun cloudSyncTogglePersists() {
        AuthStore.saveSessionForTests(
            context,
            AuthStore.Session("api-user-1", "First User", "first@example.com", "token-one")
        )
        assertTrue(AppStore.isCloudSyncEnabled(context))

        AppStore.setCloudSyncEnabled(context, false)

        assertFalse(AppStore.isCloudSyncEnabled(context))
        assertFalse(AppStore.isCloudSyncPreferred(context))
    }

    @Test
    fun guestsNeverSyncEvenWhenSyncIsSwitchedOn() {
        // No account: the app works offline and nothing is uploaded.
        assertTrue(AppStore.isCloudSyncPreferred(context))
        assertFalse(AppStore.isCloudSyncEnabled(context))
    }

    @Test
    fun signingOutKeepsLocalDataButStopsSync() {
        AuthStore.saveSessionForTests(
            context,
            AuthStore.Session("api-user-1", "First User", "first@example.com", "token-one")
        )
        AppStore.addNote(context, 2026, 6, 28, "Keep me")

        AuthStore.signOut(context)

        assertNull(AuthStore.currentSession(context))
        assertFalse(AppStore.isCloudSyncEnabled(context))
        assertEquals(1, AppStore.getNotes(context, 2026, 6, 28).size)
    }

    @Test
    fun signingBackIntoTheSameAccountKeepsLocalData() {
        val session = AuthStore.Session("api-user-1", "First User", "first@example.com", "token-one")
        AuthStore.saveSessionForTests(context, session)
        AppStore.addNote(context, 2026, 6, 28, "Keep me")
        AuthStore.signOut(context)

        AuthStore.saveSessionForTests(context, session)

        assertEquals(1, AppStore.getNotes(context, 2026, 6, 28).size)
    }

    @Test
    fun eraseAllRemovesUserDataAndForgetAccountClearsSession() {
        AuthStore.saveSessionForTests(
            context,
            AuthStore.Session("api-user-1", "First User", "first@example.com", "token-one")
        )
        AppStore.addNote(context, 2026, 6, 28, "Private note")

        AuthStore.forgetAccount(context)
        LocalData.eraseAll(context)

        assertNull(AuthStore.currentSession(context))
        assertTrue(AppStore.getNotes(context, 2026, 6, 28).isEmpty())
    }

    @Test
    fun clearLocalUserDataRemovesCalendarProfileAndHolidayCacheButKeepsSyncChoice() {
        AppStore.setCloudSyncEnabled(context, false)
        AppStore.addNote(context, 2026, 6, 28, "Private note")
        AppStore.addCustomHoliday(context, 6, 28, "Holiday", "Holiday")
        AppStore.saveCachedHolidays(context, 2026, "[]")
        assertTrue(AppStore.getCachedHolidaysSavedAt(context, 2026) > 0L)
        AppStore.saveShiftCycle(
            context,
            AppStore.ShiftCycle(
                systemType = 2,
                shifts = AppStore.presetShifts(2),
                dayAssignments = List(AppStore.CYCLE_SLOTS) { index -> if (index == 0) "day" else null },
                remind = true,
                reminderMinutesBefore = 30
            )
        )

        AppStore.clearLocalUserData(context)

        assertTrue(AppStore.getNotes(context, 2026, 6, 28).isEmpty())
        assertTrue(AppStore.getCustomHolidays(context).isEmpty())
        assertNull(AppStore.getCachedHolidays(context, 2026))
        assertEquals(0L, AppStore.getCachedHolidaysSavedAt(context, 2026))
        assertNull(AppStore.getShiftCycle(context))
        assertFalse(AppStore.isCloudSyncEnabled(context))
    }

    @Test
    fun customHolidayRemoteEventIdPersistsAndDeleteReturnsHoliday() {
        val holiday = AppStore.addCustomHoliday(context, 6, 28, "Holiday", "Holiday")!!

        AppStore.setCustomHolidayRemoteEventId(context, holiday.id, "remote-123")

        val stored = AppStore.getCustomHolidays(context).single()
        assertEquals("remote-123", stored.remoteHolidayEventId)
        val deleted = AppStore.deleteCustomHoliday(context, stored.id)
        assertEquals("remote-123", deleted?.remoteHolidayEventId)
        assertTrue(AppStore.getCustomHolidays(context).isEmpty())
    }

    @Test
    fun authSessionPersistsAndSwitchingAccountsClearsLocalCalendarData() {
        val firstSession = AuthStore.Session("api-user-1", "First User", "first@example.com", "token-one")
        val first = AuthStore.saveSessionForTests(context, firstSession)
        assertTrue(first is AuthStore.AuthResult.Success)
        AppStore.addNote(context, 2026, 6, 28, "First user note")

        val secondSession = AuthStore.Session("api-user-2", "Second User", "second@example.com", "token-two")
        val second = AuthStore.saveSessionForTests(context, secondSession)
        assertTrue(second is AuthStore.AuthResult.Success)

        assertNotEquals(firstSession.userId, secondSession.userId)
        assertEquals(secondSession.email, AuthStore.currentSession(context)?.email)
        assertTrue(AppStore.getNotes(context, 2026, 6, 28).isEmpty())
    }

    @Test
    fun legacyLocalOnlySessionIsNotAcceptedForCalendarApiAuth() {
        val legacy = JSONObject()
            .put("user_id", "legacy-user")
            .put("display_name", "Legacy User")
            .put("email", "legacy@example.com")
            .put("access_token", "local-only-token")
        context.getSharedPreferences("khmer_calendar_auth", Context.MODE_PRIVATE)
            .edit()
            .putString("current_session", legacy.toString())
            .apply()

        assertNull(AuthStore.currentSession(context))
        assertTrue(AuthStore.authHeaders().isEmpty())
    }

    @Test
    fun calendarApiCallsRequireAuthenticatedSession() = runTest {
        CalendarApiRepository.setAuthSession(null)

        val result = CalendarApiRepository.convertDate(2026, 7, 1)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("authentication", ignoreCase = true) == true)
    }

    @Test
    fun remoteOverlaysMaterializeLocallyAndDeduplicateByRemoteId() {
        val date = LocalDate.of(2026, 6, 28)
        val overlays = CalendarApiMonthOverlays(
            year = 2026,
            month = 6,
            notes = listOf(CalendarApiNote("note-1", date, "Remote note")),
            events = listOf(
                CalendarApiEvent(
                    id = "event-1",
                    title = "Remote reminder",
                    description = "Remote details",
                    startsAt = "2026-06-28T08:30:00+07:00",
                    endsAt = null,
                    allDay = false,
                    location = null,
                    color = null,
                    reminderMinutesBefore = 0
                )
            ),
            holidayEvents = listOf(
                CalendarApiHolidayEvent(
                    id = "holiday-1",
                    nameKm = "Holiday KM",
                    nameEn = "Holiday EN",
                    date = date,
                    occurrenceDate = null,
                    type = "custom",
                    description = null,
                    notes = null
                )
            ),
            workShifts = emptyList()
        )

        SyncRepository.materializeMonthOverlays(context, overlays)
        SyncRepository.materializeMonthOverlays(
            context,
            overlays.copy(notes = listOf(CalendarApiNote("note-1", date, "Remote note updated")))
        )

        val notes = AppStore.getNotes(context, 2026, 6, 28)
        assertEquals(1, notes.size)
        assertEquals("note-1", notes.single().remoteId)
        assertEquals("Remote note updated", notes.single().text)
        assertEquals("event-1", AppStore.getReminders(context).single().remoteEventId)
        assertEquals("holiday-1", AppStore.getCustomHolidays(context).single().remoteHolidayEventId)
    }

    @Test
    fun pendingDeletePreventsRemoteMaterializationFromRecreatingLocalRecord() {
        val date = LocalDate.of(2026, 6, 28)

        SyncRepository.enqueueNoteDelete(context, "remote-note-note-2", "note-2", date)
        SyncRepository.materializeMonthOverlays(
            context,
            CalendarApiMonthOverlays(
                year = 2026,
                month = 6,
                notes = listOf(CalendarApiNote("note-2", date, "Should stay deleted locally")),
                events = emptyList(),
                holidayEvents = emptyList(),
                workShifts = emptyList()
            )
        )

        assertTrue(AppStore.getNotes(context, 2026, 6, 28).isEmpty())
        assertEquals(1, SyncRepository.pendingCount(context))
    }

    @Test
    fun clearLocalUserDataClearsPendingSyncQueue() {
        SyncRepository.enqueueNoteUpsert(
            context,
            localId = "local-note",
            date = LocalDate.of(2026, 6, 28),
            text = "Pending note",
            remoteId = null
        )
        assertEquals(1, SyncRepository.pendingCount(context))

        AppStore.clearLocalUserData(context)

        assertEquals(0, SyncRepository.pendingCount(context))
    }
}
