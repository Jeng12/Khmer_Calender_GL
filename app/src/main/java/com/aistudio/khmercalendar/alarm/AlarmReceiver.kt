package com.aistudio.khmercalendar.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.widget.TimerWidgetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    companion object {
        /** Reminders of this kind are the user's calendar events. */
        private const val KIND_EVENT = "reminder"

        /**
         * A channel's sound is immutable once created, so each distinct ringtone
         * gets its own channel id derived from the picked Uri. See [pruneRingtoneChannel]
         * for why the previous channel must be deleted whenever this changes.
         */
        fun channelIdFor(ringtoneUriStr: String?): String =
            "khmer_calendar_reminders_" + (ringtoneUriStr?.hashCode() ?: 0)

        /**
         * Delete the notification channel for the previously selected ringtone.
         * Without this, every ringtone change permanently orphans a channel —
         * they never get reused or cleaned up, so Settings > App > Notifications
         * accumulates a growing list of stale "Khmer Calendar Reminders" entries.
         */
        fun pruneRingtoneChannel(context: Context, oldRingtoneUri: String?, newRingtoneUri: String?) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val oldChannelId = channelIdFor(oldRingtoneUri)
            if (oldChannelId == channelIdFor(newRingtoneUri)) return
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .deleteNotificationChannel(oldChannelId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val title   = intent.getStringExtra("title")   ?: "ការរំលឹកប្រតិទិនខ្មែរ"
        val message = intent.getStringExtra("message") ?: ""
        val ringtoneUri = intent.getStringExtra("ringtoneUri")
        val insistent = intent.getBooleanExtra("insistent", false)
        val kind = intent.getStringExtra("kind") ?: "reminder"
        val requestCode = intent.getIntExtra("requestCode", 0)

        // A widget-timer alarm can fire early/stale (e.g. an inexact alarm
        // left over from a replaced timer). If the running timer's real end is
        // still ahead, don't finish it — re-arm for the actual end and bail.
        if (kind == "timer") {
            val endMs = TimerWidgetState.endMs(context)
            if (endMs > System.currentTimeMillis() + 5_000L) {
                armAlarm(context, requestCode, endMs, title, message, ringtoneUri, insistent, kind)
                return
            }
        }

        showNotification(context, requestCode, title, message, ringtoneUri, insistent, kind)

        // A calendar event stays in the calendar after its reminder rings: only its
        // alarm is done (BootReceiver re-arms future reminders only). Deleting it
        // here made events vanish from the calendar and the widgets, and for
        // signed-in users come back on the next sync without a reminder. Shift
        // reminders and the countdown timer are alarms and nothing else, so
        // those are dropped once they have fired.
        if (kind != KIND_EVENT && requestCode != 0) {
            runCatching { AppStore.removeReminder(context, requestCode) }
        }

        // Widget timer finished — flip the widget back to its picker face.
        if (kind == "timer") {
            TimerWidgetState.clearRunning(context)
            val pending = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                runCatching { TimerWidgetState.refreshWidgets(context) }
                pending.finish()
            }
        }
    }

    private fun showNotification(
        context: Context,
        requestCode: Int,
        title: String,
        message: String,
        ringtoneUriStr: String?,
        insistent: Boolean,
        kind: String
    ) {
        // Work-shift reminders get the calendar icon; others an alarm-clock icon.
        // Both are single-color vectors, as Android requires for status-bar icons.
        val smallIcon = if (kind == "shift")
            com.aistudio.khmercalendar.R.drawable.ic_stat_calendar
        else
            com.aistudio.khmercalendar.R.drawable.ic_stat_alarm
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alarmSound: Uri = ringtoneUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val vibPattern = longArrayOf(0, 600, 200, 600, 200, 600)

        val channelId = channelIdFor(ringtoneUriStr)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttrs = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()
            val ch = NotificationChannel(
                channelId,
                "Khmer Calendar Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders set from the Khmer Calendar app"
                setSound(alarmSound, audioAttrs)
                enableVibration(true)
                setVibrationPattern(vibPattern)
                enableLights(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch)
        }

        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        val pi = PendingIntent.getActivity(
            context, 0, launchIntent ?: Intent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .setSound(alarmSound)
            .setVibrate(vibPattern)

        val notification = builder.build()
        // "Ring until dismissed" — keep alerting until the user clears it.
        if (insistent) {
            notification.flags = notification.flags or android.app.Notification.FLAG_INSISTENT
        }

        // Use the alarm's unique requestCode as the notification id so two reminders
        // firing in the same millisecond don't replace each other in the shade.
        val notifId = if (requestCode != 0) requestCode and 0x7FFFFFFF
                      else System.currentTimeMillis().toInt() and 0x7FFFFFFF
        nm.notify(notifId, notification)
    }
}
