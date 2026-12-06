package com.aistudio.khmercalendar

import android.content.Context
import android.appwidget.AppWidgetHostView
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import com.aistudio.khmercalendar.alarm.scheduleReminder
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.data.LocalData
import com.aistudio.khmercalendar.widget.KhmerAgendaWidget
import com.aistudio.khmercalendar.widget.KhmerCalendarWidget
import com.aistudio.khmercalendar.widget.KhmerTimerWidget
import com.aistudio.khmercalendar.widget.TimerWidgetState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

/**
 * Renders each home-screen widget the way a launcher would — Glance composes
 * the RemoteViews, which are then inflated into a real view — so the layouts
 * can be looked at for every size the widget supports.
 */
@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class WidgetScreenshotTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun seedData() {
        LocalData.eraseAll(context)
        context.getSharedPreferences("khmer_calendar_prefs", Context.MODE_PRIVATE).edit()
            .putString("app_lang", "en").putBoolean("dark_mode", true).commit()
        val today = Calendar.getInstance()
        val y = today.get(Calendar.YEAR)
        val m = today.get(Calendar.MONTH) + 1
        val d = today.get(Calendar.DAY_OF_MONTH)
        // Two notes on the same day, and one on another day.
        AppStore.addNote(context, y, m, d, "Buy rice")
        AppStore.addNote(context, y, m, d, "Call mum")
        AppStore.addNote(context, y, m, (d % 28) + 1, "Pay electricity bill")
        val inTwoHours = System.currentTimeMillis() + 2 * 3_600_000L
        scheduleReminder(context, 100_001, inTwoHours, "Dentist", "")
        // An official holiday as last fetched from the calendar API (not in the
        // built-in list), and one of the user's own, both later this month.
        val lastDay = today.getActualMaximum(Calendar.DAY_OF_MONTH)
        val official = java.time.LocalDate.of(y, m, lastDay - 1)
        AppStore.saveCachedHolidays(
            context, y,
            """[{"nameKh":"ទិវាសន្តិភាព","nameEn":"Peace Day","date":"$official","type":"public_national","isFixed":true}]"""
        )
        AppStore.addCustomHoliday(context, m, lastDay, "ខួបកំណើត", "Birthday")
    }

    /** Every text shown by the widget, read from the inflated views. */
    private fun texts(widget: GlanceAppWidget, size: DpSize): List<String> {
        val remoteViews = runBlocking { withTimeout(60_000) { widget.compose(context, size = size) } }
        val root = remoteViews.apply(context, AppWidgetHostView(context))
        val w = android.view.View.MeasureSpec.makeMeasureSpec(900, android.view.View.MeasureSpec.EXACTLY)
        val h = android.view.View.MeasureSpec.makeMeasureSpec(1300, android.view.View.MeasureSpec.EXACTLY)
        root.measure(w, h); root.layout(0, 0, 900, 1300)
        val out = ArrayList<String>()
        fun walk(v: android.view.View) {
            if (v is android.widget.TextView) out += v.text.toString()
            if (v is android.widget.AdapterView<*>) {
                // A scrolling list only creates its visible rows; read them all.
                val adapter = v.adapter ?: return
                for (i in 0 until adapter.count) walk(adapter.getView(i, null, v))
                return
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    @Test
    fun calendarWidget_listsTheAppsHolidays_officialAndOwn() {
        val shown = texts(KhmerCalendarWidget(), DpSize(300.dp, 440.dp))
        org.junit.Assert.assertTrue(shown.toString(), shown.any { it.contains("Peace Day") })
        org.junit.Assert.assertTrue(shown.toString(), shown.any { it.contains("Birthday") })
    }

    private fun render(widget: GlanceAppWidget, size: DpSize, name: String) {
        val remoteViews: RemoteViews = runBlocking {
            withTimeout(60_000) { widget.compose(context, size = size) }
        }
        composeTestRule.setContent {
            Box(Modifier.background(Color(0xFF41607A)).padding(16.dp)) {
                AndroidView(
                    // Lists in RemoteViews are only filled in inside an AppWidgetHostView.
                    factory = { ctx -> remoteViews.apply(ctx, AppWidgetHostView(ctx)) },
                    modifier = Modifier.size(size.width, size.height)
                )
            }
        }
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/widget_$name.png")
    }

    private fun useKhmer() {
        context.getSharedPreferences("khmer_calendar_prefs", Context.MODE_PRIVATE).edit()
            .putString("app_lang", "km").commit()
    }

    @Test fun calendar_large_list() = render(KhmerCalendarWidget(), DpSize(300.dp, 440.dp), "calendar_large_list")
    @Test fun calendar_large() = render(KhmerCalendarWidget(), DpSize(300.dp, 320.dp), "calendar_large")
    @Test fun calendar_medium() = render(KhmerCalendarWidget(), DpSize(300.dp, 120.dp), "calendar_medium")
    @Test fun calendar_square() = render(KhmerCalendarWidget(), DpSize(170.dp, 170.dp), "calendar_square")
    @Test fun calendar_mini() = render(KhmerCalendarWidget(), DpSize(170.dp, 110.dp), "calendar_mini")
    @Test fun agenda() = render(KhmerAgendaWidget(), DpSize(300.dp, 200.dp), "agenda")
    @Test fun timer_idle() = render(KhmerTimerWidget(), DpSize(170.dp, 170.dp), "timer_idle")

    @Test fun calendar_large_km() { useKhmer(); render(KhmerCalendarWidget(), DpSize(300.dp, 320.dp), "calendar_large_km") }
    @Test fun calendar_medium_km() { useKhmer(); render(KhmerCalendarWidget(), DpSize(300.dp, 120.dp), "calendar_medium_km") }
    @Test fun calendar_square_km() { useKhmer(); render(KhmerCalendarWidget(), DpSize(170.dp, 170.dp), "calendar_square_km") }
    @Test fun calendar_mini_km() { useKhmer(); render(KhmerCalendarWidget(), DpSize(170.dp, 110.dp), "calendar_mini_km") }

    private fun useLight() {
        context.getSharedPreferences("khmer_calendar_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("dark_mode", false).commit()
    }

    // The smallest sizes the widget info XML lets a launcher resize each widget to.
    @Test fun calendar_min() = render(KhmerCalendarWidget(), DpSize(140.dp, 90.dp), "calendar_min")
    @Test fun calendar_min_km() { useKhmer(); render(KhmerCalendarWidget(), DpSize(140.dp, 90.dp), "calendar_min_km") }
    @Test fun agenda_min() = render(KhmerAgendaWidget(), DpSize(140.dp, 90.dp), "agenda_min")
    @Test fun timer_min() = render(KhmerTimerWidget(), DpSize(110.dp, 110.dp), "timer_min")

    @Test fun calendar_square_light() { useLight(); render(KhmerCalendarWidget(), DpSize(170.dp, 170.dp), "calendar_square_light") }
    @Test fun calendar_large_light() { useLight(); render(KhmerCalendarWidget(), DpSize(300.dp, 440.dp), "calendar_large_light") }
    @Test fun agenda_light() { useLight(); render(KhmerAgendaWidget(), DpSize(300.dp, 200.dp), "agenda_light") }
    @Test fun timer_idle_light() { useLight(); render(KhmerTimerWidget(), DpSize(170.dp, 170.dp), "timer_idle_light") }

    @Test
    fun timer_running() {
        TimerWidgetState.setSelectedMinutes(context, 5)
        val end = System.currentTimeMillis() + 5 * 60_000L
        TimerWidgetState.setEndMs(context, end)
        // What the widget's play button saves: the countdown alarm is stored as a reminder.
        scheduleReminder(context, TimerWidgetState.TIMER_REQUEST_CODE, end, "Timer finished!", "", kind = "timer")
        render(KhmerTimerWidget(), DpSize(170.dp, 170.dp), "timer_running")
    }

    @Test
    fun agenda_while_timer_runs() {
        val end = System.currentTimeMillis() + 5 * 60_000L
        TimerWidgetState.setEndMs(context, end)
        scheduleReminder(context, TimerWidgetState.TIMER_REQUEST_CODE, end, "Timer finished!", "", kind = "timer")
        render(KhmerAgendaWidget(), DpSize(300.dp, 200.dp), "agenda_timer_running")
    }
}
