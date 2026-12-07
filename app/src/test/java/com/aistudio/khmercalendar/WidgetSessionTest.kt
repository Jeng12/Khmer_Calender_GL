package com.aistudio.khmercalendar

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.aistudio.khmercalendar.alarm.scheduleReminder
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.data.LocalData
import com.aistudio.khmercalendar.widget.KhmerAgendaWidgetReceiver
import com.aistudio.khmercalendar.widget.KhmerCalendarWidgetReceiver
import com.aistudio.khmercalendar.widget.KhmerTimerWidgetReceiver
import com.aistudio.khmercalendar.widget.WidgetPrefs
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBroadcastPendingResult
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.time.Duration
import java.time.LocalDate

/**
 * Goes the whole way a phone does to draw a home-screen widget: the system
 * sends the widget's receiver an update broadcast, Glance hands the drawing to
 * WorkManager, and the session that starts draws the widget. Until that first
 * drawing arrives the launcher shows Glance's loading spinner.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetSessionTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val manager get() = AppWidgetManager.getInstance(context)

    @Before
    fun setUp() {
        LocalData.eraseAll(context)
        context.getSharedPreferences("khmer_calendar_prefs", Context.MODE_PRIVATE).edit()
            .putString("app_lang", "en").commit()
        // On a phone androidx.startup starts WorkManager with the app. Its test
        // version runs Glance's widget sessions as soon as they are queued.
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    /** What the calendar widget has to show: events, notes and a work schedule. */
    private fun seedRealData() {
        val today = LocalDate.now()
        AppStore.addNote(context, today.year, today.monthValue, today.dayOfMonth, "Buy rice")
        scheduleReminder(context, 100_001, System.currentTimeMillis() + 3_600_000L, "Dentist", "")
        // A roster: day and night shifts with days off, as imported from a photo.
        val pattern = List(AppStore.CYCLE_SLOTS) { i ->
            when (i % 4) { 0, 1 -> "day"; 2 -> "night"; else -> null }
        }
        AppStore.saveShiftCycle(
            context,
            AppStore.ShiftCycle(2, AppStore.presetShifts(2), pattern, remind = true, reminderMinutesBefore = 30)
        )
        AppStore.saveMonthlySchedules(
            context,
            mapOf(AppStore.cycleKey(today.year, today.monthValue, today.dayOfMonth) to pattern)
        )
    }

    /** Puts a widget on the home screen, as the launcher does. */
    private fun place(
        receiver: Class<out BroadcastReceiver>,
        widgetId: Int,
        phoneLetsTheAppAnswer: Boolean = true
    ) {
        val info = AppWidgetProviderInfo().apply {
            provider = ComponentName(context, receiver)
            initialLayout = androidx.glance.appwidget.R.layout.glance_default_loading_layout
        }
        shadowOf(manager).addBoundWidget(widgetId, info)
        if (phoneLetsTheAppAnswer) deliverUpdate(receiver, widgetId)
    }

    /**
     * The system's update broadcast, delivered to [receiver] alone as on a phone.
     * (Robolectric's sendBroadcast hands an explicit broadcast to every receiver
     * of its action, so each widget's receiver would draw the others too.)
     */
    private fun deliverUpdate(receiver: Class<out BroadcastReceiver>, widgetId: Int) {
        val instance = receiver.getDeclaredConstructor().newInstance()
        val pending = ReflectionHelpers.callStaticMethod<BroadcastReceiver.PendingResult>(
            ShadowBroadcastPendingResult::class.java, "create",
            ClassParameter.from(Int::class.javaPrimitiveType, 0),
            ClassParameter.from(String::class.java, null),
            ClassParameter.from(Bundle::class.java, null),
            ClassParameter.from(Boolean::class.javaPrimitiveType, false)
        )
        ReflectionHelpers.callInstanceMethod<Any>(
            instance, "setPendingResult",
            ClassParameter.from(BroadcastReceiver.PendingResult::class.java, pending)
        )
        instance.onReceive(
            context,
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .setComponent(ComponentName(context, receiver))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(widgetId))
        )
    }

    /** Every text the widget shows; empty while it has not been drawn. */
    private fun shown(widgetId: Int): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View?) {
            when (v) {
                is TextView -> out += v.text.toString()
                is AdapterView<*> -> v.adapter?.let { a -> for (i in 0 until a.count) walk(a.getView(i, null, v)) }
                is ViewGroup -> for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        walk(shadowOf(manager).getViewFor(widgetId))
        return out
    }

    /** Lets the app run until every widget in [ids] has been drawn, or 30 s pass. */
    private fun awaitDrawn(vararg ids: Int): Map<Int, List<String>> {
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline) {
            // Robolectric's clock only moves when told to: let Glance's frame clock tick.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            val drawn = ids.associateWith { shown(it) }
            if (drawn.values.all { it.isNotEmpty() }) return drawn
            Thread.sleep(20)
        }
        return ids.associateWith { shown(it) }
    }

    // Each test uses its own widget ids: Glance keeps sessions and widget state in
    // process-wide objects that outlive a Robolectric test.

    @Test
    fun everyWidget_isDrawn_withItsOwnContent_afterTheLauncherAddsIt() {
        seedRealData()

        place(KhmerCalendarWidgetReceiver::class.java, 41)
        place(KhmerAgendaWidgetReceiver::class.java, 42)
        place(KhmerTimerWidgetReceiver::class.java, 43)

        val drawn = awaitDrawn(41, 42, 43)
        assertTrue("calendar widget not drawn", drawn.getValue(41).isNotEmpty())
        assertTrue("agenda widget not drawn", drawn.getValue(42).isNotEmpty())
        assertTrue("timer widget not drawn", drawn.getValue(43).isNotEmpty())
        // Each shows its own widget, not one of the others.
        val calendar = drawn.getValue(41)
        val agenda = drawn.getValue(42)
        val timer = drawn.getValue(43)
        assertTrue(calendar.toString(), calendar.any { "Waning" in it || "Waxing" in it })
        assertTrue(agenda.toString(), "Notes & Events" in agenda && "Dentist" in agenda)
        assertTrue(timer.toString(), "▶" in timer)
        assertTrue(calendar.toString(), "▶" !in calendar && "Notes & Events" !in calendar)
        assertTrue(timer.toString(), timer.none { "Waning" in it || "Waxing" in it || "Notes & Events" in it })
    }

    @Test
    fun openingTheApp_drawsAWidgetWhoseFirstUpdateThePhoneBlocked() {
        // A timer widget that drew normally, so Glance has its own list of widgets...
        place(KhmerTimerWidgetReceiver::class.java, 53)
        awaitDrawn(53)
        // ...and a calendar widget whose update broadcast never reached the app
        // (phones that keep apps from starting in the background do this), so
        // it shows the loading spinner and is not on Glance's list.
        place(KhmerCalendarWidgetReceiver::class.java, 51, phoneLetsTheAppAnswer = false)
        assertEquals(emptyList<String>(), shown(51))

        // What the app does when it is opened.
        runBlocking { withTimeout(30_000) { WidgetPrefs.refresh(context) } }

        assertTrue("calendar widget still on its spinner", awaitDrawn(51, 53).getValue(51).isNotEmpty())
    }
}
