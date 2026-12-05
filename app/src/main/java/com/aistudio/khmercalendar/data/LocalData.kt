package com.aistudio.khmercalendar.data

import android.content.Context
import com.aistudio.khmercalendar.alarm.cancelReminder
import java.io.File

/** Everything the app keeps about the user on this phone. */
object LocalData {
    const val PROFILE_PICTURE_FILE = "profile_picture.jpg"

    /**
     * Erase the user's data from this phone: notes, reminders (and their
     * scheduled alarms), custom holidays, work schedules, the sync queue and the
     * profile picture. App settings such as language, theme and Sila-day
     * notices are kept.
     */
    fun eraseAll(c: Context) {
        // Cancel alarms before forgetting them, or they would still fire later.
        AppStore.getReminders(c).forEach { cancelReminder(c, it.requestCode) }
        runCatching { File(c.filesDir, PROFILE_PICTURE_FILE).delete() }
        AppStore.clearLocalUserData(c)
    }
}
