package com.aistudio.khmercalendar.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.aistudio.khmercalendar.R
import com.aistudio.khmercalendar.calendar.KhmerCalendarHelper
import com.aistudio.khmercalendar.core.AppLanguage
import com.aistudio.khmercalendar.core.lunarDayLabel
import com.aistudio.khmercalendar.core.lunarMonth
import com.aistudio.khmercalendar.core.tr
import com.aistudio.khmercalendar.data.AppStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Morning notification on Buddhist precept days (ថ្ងៃសីល): ៨ and ១៥ កើត, ៨ រោច
 * and the last waning day of each lunar month.
 *
 * Only the next Sila day is armed. When it fires, [SilaReceiver] shows the
 * notification and arms the one after; the app start and [BootReceiver] re-arm
 * it too, so the chain survives reboots. The alarm is inexact on purpose: a
 * morning notice does not need the exact-alarm permission.
 */
object SilaNotifier {
    const val PREF_KEY = "sila_notify"
    const val CHANNEL_ID = "sila_days"
    private const val REQUEST_CODE = 1
    private const val NOTIFICATION_TAG = "sila"
    private const val NOTIFICATION_ID = 1

    /** Local time of day the notification is shown. */
    val NOTIFY_TIME: LocalTime = LocalTime.of(6, 0)

    private fun settings(c: Context) =
        c.getSharedPreferences(AppStore.SETTINGS_FILE, Context.MODE_PRIVATE)

    fun isEnabled(c: Context): Boolean = settings(c).getBoolean(PREF_KEY, false)

    fun setEnabled(c: Context, enabled: Boolean) {
        settings(c).edit().putBoolean(PREF_KEY, enabled).apply()
        sync(c)
    }

    /** Arm the alarm for the next Sila day, or cancel it when the feature is off. */
    fun sync(c: Context, now: LocalDateTime = LocalDateTime.now()) {
        val next = if (isEnabled(c)) nextTrigger(now) else null
        if (next == null) {
            cancelAll(c)
            return
        }
        val triggerMs = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val alarmManager = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pendingIntent(c))
        }
    }

    fun cancelAll(c: Context) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pendingIntent(c))
    }

    /**
     * The next notification time strictly after [now]: [NOTIFY_TIME] on the
     * next Sila day. Null once the calendar tables run out.
     */
    fun nextTrigger(now: LocalDateTime): LocalDateTime? {
        var date = now.toLocalDate()
        if (!now.toLocalTime().isBefore(NOTIFY_TIME)) date = date.plusDays(1)
        // Sila days are never more than 8 days apart.
        repeat(16) {
            if (date.year !in KhmerCalendarHelper.SUPPORTED_YEARS) return null
            if (isSilaDay(date)) return date.atTime(NOTIFY_TIME)
            date = date.plusDays(1)
        }
        return null
    }

    fun isSilaDay(date: LocalDate): Boolean =
        date.year in KhmerCalendarHelper.SUPPORTED_YEARS &&
            KhmerCalendarHelper.getKhmerDate(date.year, date.monthValue, date.dayOfMonth).isSilaDay

    internal fun showNotification(c: Context, date: LocalDate) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val lang = if (settings(c).getString("app_lang", "km") == "en") AppLanguage.EN else AppLanguage.KM
        val kd = KhmerCalendarHelper.getKhmerDate(date.year, date.monthValue, date.dayOfMonth)
        ensureChannel(c, lang)

        val title = "${kd.moonEmoji} " + tr(lang, "ថ្ងៃនេះជាថ្ងៃសីល", "Today is a Sila day")
        val text = tr(
            lang,
            "ថ្ងៃ${kd.dayOfWeek} ${lunarDayLabel(lang, kd)} ខែ${lunarMonth(lang, kd.lunarMonthName)} · ថ្ងៃរក្សាសីល",
            "${kd.dayOfWeekEn}, ${lunarDayLabel(lang, kd)} of ${lunarMonth(lang, kd.lunarMonthName)} · Buddhist precept day"
        )
        val launch = c.packageManager.getLaunchIntentForPackage(c.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentIntent = PendingIntent.getActivity(
            c, REQUEST_CODE, launch ?: Intent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(c, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_calendar)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(c).notify(NOTIFICATION_TAG, NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked between the check and the post.
        }
    }

    private fun ensureChannel(c: Context, lang: AppLanguage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            tr(lang, "ថ្ងៃសីល", "Sila days"),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = tr(
                lang,
                "ការជូនដំណឹងពេលព្រឹកនៅថ្ងៃសីល",
                "Morning notice on Buddhist precept days"
            )
        }
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)
    }

    private fun pendingIntent(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, REQUEST_CODE, Intent(c, SilaReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** Fires on the morning of a Sila day: show the notice, then arm the next one. */
class SilaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val today = LocalDate.now()
        // A late delivery (phone off at 6:00) still shows today's notice; one that
        // slipped past midnight is skipped rather than announcing the wrong day.
        if (SilaNotifier.isEnabled(context) && SilaNotifier.isSilaDay(today)) {
            SilaNotifier.showNotification(context, today)
        }
        SilaNotifier.sync(context)
    }
}
