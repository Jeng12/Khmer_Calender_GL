package com.aistudio.khmercalendar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.aistudio.khmercalendar.R
import com.aistudio.khmercalendar.calendar.KhmerCalendarHelper
import com.aistudio.khmercalendar.calendar.KhmerDate
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.data.HolidayRepository
import com.aistudio.khmercalendar.data.WorkCycleEngine
import com.aistudio.khmercalendar.core.AppLanguage
import com.aistudio.khmercalendar.core.gregMonth
import com.aistudio.khmercalendar.core.holidayName
import com.aistudio.khmercalendar.core.lunarDayLabel
import com.aistudio.khmercalendar.core.lunarMonth
import com.aistudio.khmercalendar.core.num
import com.aistudio.khmercalendar.core.numStr
import com.aistudio.khmercalendar.core.weekdayLabels
import com.aistudio.khmercalendar.core.zodiac
import java.util.Calendar

// Shared glass palette + WidgetStyle live in WidgetTheme.kt (accent colours, cp(), …).

// Responsive breakpoints — one widget, five layouts. Glance picks the largest
// size that fits the slot the user dropped/resized the widget into, and the
// layout must fit inside that size's minimum: anything that does not is cut off.
private val SIZE_MINI = DpSize(170.dp, 110.dp)        // 2×1  (short & wide)
private val SIZE_SQUARE = DpSize(170.dp, 170.dp)      // 2×2  (square)
private val SIZE_MEDIUM = DpSize(300.dp, 120.dp)      // 4×2  (wide & short)
private val SIZE_LARGE = DpSize(300.dp, 320.dp)       // 4×4  (month grid)
private val SIZE_LARGE_LIST = DpSize(300.dp, 440.dp)  // 4×5+ (month grid + agenda)

/** How many upcoming notes/events the widget lists. */
private const val MAX_AGENDA_LINES = 20

/** A holiday this month: an official one or the user's own. */
private data class UpHoliday(val day: Int, val month: Int, val nameKm: String, val nameEn: String)

private fun holidayLabel(lang: AppLanguage, h: UpHoliday): String =
    if (lang == AppLanguage.EN) h.nameEn.ifBlank { holidayName(lang, h.nameKm) }
    else h.nameKm.ifBlank { h.nameEn }

/** A worked shift for the widget's work-schedule section (raw, language-neutral). */
private data class WorkShift(
    val day: Int,
    val month: Int,
    val name: String,
    val startHour: Int,
    val startMin: Int,
    val endHour: Int,
    val endMin: Int,
    val overnight: Boolean,
    val blocked: Boolean
)

/** All data the widget renders, computed off the main thread. */
private data class WidgetData(
    val today: KhmerDate,
    val year: Int,
    val month: Int,           // 1-based
    val daysInMonth: Int,
    val firstDow: Int,        // 0 = Sunday
    val monthDays: List<KhmerDate>,
    val currentWeek: List<Int?>,
    val upcoming: List<UpHoliday>,
    /** Days of this month that are holidays (official or the user's own). */
    val holidayDays: Set<Int>,
    val notes: List<AgendaItem>,
    val events: List<AgendaItem>,
    val todayShift: WorkShift?,
    val upcomingShifts: List<WorkShift>
) {
    val hasAgenda: Boolean
        get() = todayShift != null || upcomingShifts.isNotEmpty() || upcoming.isNotEmpty() ||
            notes.isNotEmpty() || events.isNotEmpty()
}

/** Everything a layout needs: the data plus the resolved language and theme. */
private data class WidgetUi(
    val data: WidgetData,
    val lang: AppLanguage,
    val style: WidgetStyle
)

// ── Localized label helpers ────────────────────────────────────────────────
private fun dowText(lang: AppLanguage, d: KhmerDate) =
    if (lang == AppLanguage.EN) d.dayOfWeekEn else "ថ្ងៃ ${d.dayOfWeek}"

private fun lunarDayText(lang: AppLanguage, d: KhmerDate) =
    if (lang == AppLanguage.EN) lunarDayLabel(lang, d) else "ថ្ងៃ ${d.lunarDayName}"

/** "11 Waning · Kakdek" / "១១ រោច ខែកត្តិក" — the lunar date in one line. */
private fun lunarDateText(lang: AppLanguage, d: KhmerDate) =
    if (lang == AppLanguage.EN) "${lunarDayLabel(lang, d)} · ${lunarMonth(lang, d.lunarMonthName)}"
    else "${d.lunarDayName} ខែ${d.lunarMonthName}"

private fun upcomingHeader(lang: AppLanguage) =
    if (lang == AppLanguage.EN) "Upcoming holidays" else "ថ្ងៃបុណ្យខាងមុខ"

private fun noUpcomingText(lang: AppLanguage) =
    if (lang == AppLanguage.EN) "Nothing coming up" else "គ្មានអ្វីខាងមុខ"

private fun noteHeader(lang: AppLanguage) =
    if (lang == AppLanguage.EN) "Notes" else "កំណត់ត្រា"

private fun eventHeader(lang: AppLanguage) =
    if (lang == AppLanguage.EN) "Events" else "ព្រឹត្តិការណ៍"

/** Month name for the widget's one-line entries: "Dec" in English (Khmer names are short). */
private fun shortMonth(lang: AppLanguage, month: Int): String =
    gregMonth(lang, month - 1).let { if (lang == AppLanguage.EN) it.take(3) else it }

/** \"5 Jun · text\" for a note, \"5 Jun 09:00 · title\" for an event. */
private fun agendaLineLabel(lang: AppLanguage, item: AgendaItem): String = buildString {
    append("${num(lang, item.day)} ${shortMonth(lang, item.month)}")
    if (item.isEvent && item.hour >= 0) append(" ${numStr(lang, "%02d:%02d".format(item.hour, item.minute))}")
    append(" · ${item.text}")
}

private fun workHeader(lang: AppLanguage) =
    if (lang == AppLanguage.EN) "Work shifts" else "វេនការងារ"

private fun shiftTimeStr(lang: AppLanguage, s: WorkShift): String =
    numStr(lang, "%02d:%02d → %02d:%02d".format(s.startHour, s.startMin, s.endHour, s.endMin))

/** \"Day · 07:30 → 19:30\" for today's shift (⛔ prefix when it is a no-rest day). */
private fun workTodayLabel(lang: AppLanguage, s: WorkShift): String =
    (if (s.blocked) "⛔ " else "") + "${s.name} · ${shiftTimeStr(lang, s)}"

/** \"5 Jun · Day\" for an upcoming shift. */
private fun workUpcomingLabel(lang: AppLanguage, s: WorkShift): String =
    (if (s.blocked) "⛔ " else "") + "${num(lang, s.day)} ${shortMonth(lang, s.month)} · ${s.name}"

/** Single workplace icon used for every work shift across the widget + app. */
private const val WORK_ICON = "🏭"

/**
 * Glassmorphism home-screen widget for the Khmer calendar. Resizable across five
 * sizes; renders today's Khmer lunar date, moon phase, zodiac, holidays and (at
 * larger sizes) a week strip and full month grid. Language and light/dark theme
 * follow the user's choices in [WidgetPrefs]. All data comes from
 * [KhmerCalendarHelper] — fully offline. Tapping opens the app.
 */
class KhmerCalendarWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(SIZE_MINI, SIZE_SQUARE, SIZE_MEDIUM, SIZE_LARGE, SIZE_LARGE_LIST)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Calendar math + SharedPreferences I/O run off the main thread, and are
        // reloaded on every WidgetPrefs.refresh(): data read only once, here,
        // would stay stale while Glance keeps the session open.
        val data = RefreshingData.start(context, id) { loadUi(context) }
        provideContent {
            val ui = data.current()
            GlassRoot(LocalContext.current, ui.style.bgRes) {
                when (LocalSize.current) {
                    SIZE_LARGE_LIST -> LargeLayout(ui, withAgenda = true)
                    SIZE_LARGE -> LargeLayout(ui, withAgenda = false)
                    SIZE_MEDIUM -> MediumLayout(ui)
                    SIZE_SQUARE -> SquareLayout(ui)
                    else -> MiniLayout(ui)
                }
            }
        }
    }

    private fun loadUi(context: Context) = WidgetUi(
        data = buildData(context),
        lang = WidgetPrefs.resolveLang(context),
        style = styleFor(context)
    )

    // ── Data assembly ──────────────────────────────────────────────────────
    private fun buildData(context: Context): WidgetData {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val today = KhmerCalendarHelper.getKhmerDate(y, m, d)
        val monthDays = KhmerCalendarHelper.getGregorianMonthDays(y, m)
        val daysInMonth = monthDays.size
        val firstDow = ((KhmerCalendarHelper.getSerialDay(y, m, 1) + 2) % 7 + 7) % 7

        // Current Sun..Sat week, blanks for days outside this month.
        val todayDow = ((KhmerCalendarHelper.getSerialDay(y, m, d) + 2) % 7 + 7) % 7
        val weekStart = d - todayDow
        val currentWeek = (0 until 7).map { i ->
            val day = weekStart + i
            if (day in 1..daysInMonth) day else null
        }

        // Notes and events from today on (also next month's, near the month end).
        val agenda = AgendaRepository.load(context).take(MAX_AGENDA_LINES)

        // This month's holidays: the same list the app shows (last fetched from
        // the calendar API, else the built-in one) plus the user's own. The
        // widget used to read only the built-in list, so it missed holidays the
        // app showed (e.g. 29 December).
        val monthHolidays = buildList {
            HolidayRepository.storedHolidays(context, y)
                .filter { it.date.monthValue == m }
                .forEach { add(UpHoliday(it.date.dayOfMonth, m, it.nameKh, it.nameEn)) }
            AppStore.customHolidaysForMonth(context, m)
                .filter { it.day in 1..daysInMonth }
                .forEach { add(UpHoliday(it.day, m, it.nameKm, it.nameEn)) }
        }.distinctBy { "${it.day}|${it.nameKm}|${it.nameEn}" }.sortedBy { it.day }
        val holidays = monthHolidays.filter { it.day >= d }

        // Work schedule — today's shift plus the next few upcoming shifts, limited
        // to the current cycle (never projected into a future 26th→25th cycle).
        var todayShift: WorkShift? = null
        val upcomingShifts = ArrayList<WorkShift>()
        val cycleCfg = AppStore.getShiftCycle(context)
        if (cycleCfg != null && cycleCfg.isConfigured) {
            // Each month has its own schedule; resolve per date over the horizon.
            val schedules = AppStore.getCycleSnapshots(context)
            val cycleFor: (Int, Int, Int) -> AppStore.ShiftCycle = { yy, mm, dd ->
                AppStore.cycleForDate(cycleCfg, schedules, yy, mm, dd)
            }
            val ctxStart = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -2) }
            val horizonEnd = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 7) }
            val days = WorkCycleEngine.buildWorkDays(cycleFor, ctxStart, horizonEnd)
            val todayInt = y * 10000 + m * 100 + d
            days.lastOrNull { it.year == y && it.month == m && it.day == d }?.let { wd ->
                todayShift = WorkShift(
                    d, m, wd.shift.name, wd.shift.startHour, wd.shift.startMin,
                    wd.shift.endHour, wd.shift.endMin, wd.shift.isOvernight, wd.blocked
                )
            }
            days.forEach { wd ->
                val wdInt = wd.year * 10000 + wd.month * 100 + wd.day
                if (wdInt <= todayInt) return@forEach
                if (upcomingShifts.size < 3) upcomingShifts += WorkShift(
                    wd.day, wd.month, wd.shift.name, wd.shift.startHour, wd.shift.startMin,
                    wd.shift.endHour, wd.shift.endMin, wd.shift.isOvernight, wd.blocked
                )
            }
        }

        return WidgetData(
            today = today,
            year = y,
            month = m,
            daysInMonth = daysInMonth,
            firstDow = firstDow,
            monthDays = monthDays,
            currentWeek = currentWeek,
            upcoming = holidays,
            holidayDays = monthHolidays.mapTo(HashSet()) { it.day },
            notes = agenda.filter { !it.isEvent },
            events = agenda.filter { it.isEvent },
            todayShift = todayShift,
            upcomingShifts = upcomingShifts
        )
    }
}

// ── Mini 2×1 ───────────────────────────────────────────────────────────────
@androidx.compose.runtime.Composable
private fun MiniLayout(ui: WidgetUi) {
    val t = ui.data.today
    val lang = ui.lang
    val s = ui.style
    // Must also fit the smallest size launchers may shrink it to (140×90 dp):
    // three stacked lines did not, and cut off the month.
    Row(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(dowText(lang, t), style = TextStyle(color = cp(s.accent), fontSize = 12.sp), maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    num(lang, t.day),
                    style = TextStyle(color = cp(s.text), fontSize = 30.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(5.dp))
                Column {
                    Text(gregMonth(lang, t.month - 1), style = TextStyle(color = cp(s.sub), fontSize = 11.sp), maxLines = 1)
                    Text(num(lang, t.year), style = TextStyle(color = cp(s.dim), fontSize = 10.sp), maxLines = 1)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.moonEmoji, style = TextStyle(fontSize = 26.sp))
            Text(lunarDayText(lang, t), style = TextStyle(color = cp(s.accent), fontSize = 10.sp), maxLines = 1)
            if (t.day in ui.data.holidayDays) {
                Spacer(GlanceModifier.height(2.dp))
                Box(GlanceModifier.size(5.dp).background(ImageProvider(R.drawable.widget_holiday_dot))) {}
            }
        }
    }
}

// ── Square 2×2 ───────────────────────────────────────────────────────────────
@androidx.compose.runtime.Composable
private fun SquareLayout(ui: WidgetUi) {
    val t = ui.data.today
    val lang = ui.lang
    val s = ui.style
    Column(modifier = GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(dowText(lang, t), style = TextStyle(color = cp(s.accent), fontSize = 12.sp),
                maxLines = 1, modifier = GlanceModifier.defaultWeight())
            Text(t.moonEmoji, style = TextStyle(fontSize = 22.sp))
        }
        Spacer(GlanceModifier.defaultWeight())
        Column(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                num(lang, t.day),
                style = TextStyle(color = cp(s.text), fontSize = 44.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Text(gregMonth(lang, t.month - 1), style = TextStyle(color = cp(s.sub), fontSize = 13.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.defaultWeight())
        // The lunar date is what this widget is for: it must never be pushed out.
        Text(
            lunarDateText(lang, t),
            style = TextStyle(color = cp(s.accent), fontSize = 11.sp),
            maxLines = 1,
            modifier = GlanceModifier.fillMaxWidth()
        )
    }
}

// ── Medium 4×2 ───────────────────────────────────────────────────────────────
@androidx.compose.runtime.Composable
private fun MediumLayout(ui: WidgetUi) {
    val t = ui.data.today
    val lang = ui.lang
    val s = ui.style
    Row(modifier = GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
        // Left: date block, sized to fit the 4×2 height (it used to overflow and
        // cut off the month and the lunar date).
        Column(modifier = GlanceModifier.width(118.dp).fillMaxHeight()) {
            Text(dowText(lang, t), style = TextStyle(color = cp(s.accent), fontSize = 12.sp), maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    num(lang, t.day),
                    style = TextStyle(color = cp(s.text), fontSize = 34.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(6.dp))
                Column {
                    Text(gregMonth(lang, t.month - 1), style = TextStyle(color = cp(s.sub), fontSize = 12.sp), maxLines = 1)
                    Text(t.moonEmoji, style = TextStyle(fontSize = 14.sp))
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            Text(lunarDateText(lang, t), style = TextStyle(color = cp(s.accent), fontSize = 11.sp), maxLines = 2)
        }

        Spacer(GlanceModifier.width(10.dp))
        Spacer(GlanceModifier.width(1.dp).fillMaxHeight().background(cp(s.hairline)))
        Spacer(GlanceModifier.width(10.dp))

        // Right: this week, then what is coming up
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            WeekStrip(ui)
            Spacer(GlanceModifier.height(4.dp))
            GlassDivider(s.hairline)
            Spacer(GlanceModifier.height(3.dp))
            AgendaList(ui, GlanceModifier.fillMaxWidth().defaultWeight())
        }
    }
}

/**
 * What is coming up — today's and the next shifts, events, notes and this
 * month's remaining holidays — skipping empty sections, so the few lines a
 * widget has are not spent on "nothing here" placeholders.
 */
@androidx.compose.runtime.Composable
private fun AgendaList(ui: WidgetUi, modifier: GlanceModifier) {
    val lang = ui.lang
    val s = ui.style
    val d = ui.data
    if (!d.hasAgenda) {
        Text(noUpcomingText(lang), style = TextStyle(color = cp(s.dim), fontSize = 11.sp), maxLines = 1)
        return
    }
    LazyColumn(modifier = modifier) {
        if (d.todayShift != null || d.upcomingShifts.isNotEmpty()) {
            item { SectionHeader(workHeader(lang), s) }
            d.todayShift?.let { ts -> item { IconLine(WORK_ICON, workTodayLabel(lang, ts), s) } }
            items(d.upcomingShifts) { ws -> IconLine(WORK_ICON, workUpcomingLabel(lang, ws), s) }
        }
        if (d.events.isNotEmpty()) {
            item { SectionHeader(eventHeader(lang), s) }
            items(d.events) { e -> IconLine("⏰", agendaLineLabel(lang, e), s) }
        }
        if (d.notes.isNotEmpty()) {
            item { SectionHeader(noteHeader(lang), s) }
            items(d.notes) { n -> IconLine("📝", agendaLineLabel(lang, n), s) }
        }
        if (d.upcoming.isNotEmpty()) {
            item { SectionHeader(upcomingHeader(lang), s) }
            items(d.upcoming) { h ->
                IconLine("⛱️", "${num(lang, h.day)} ${shortMonth(lang, h.month)} · ${holidayLabel(lang, h)}", s)
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun SectionHeader(text: String, s: WidgetStyle) {
    Text(
        text,
        style = TextStyle(color = cp(s.accent), fontSize = 11.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
        modifier = GlanceModifier.fillMaxWidth().padding(top = 3.dp)
            .clickable(openAppAction(LocalContext.current))
    )
}

/** A compact one-line entry with a leading category icon (Holiday / Note / Event). */
@androidx.compose.runtime.Composable
private fun IconLine(icon: String, label: String, s: WidgetStyle) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier.fillMaxWidth().padding(top = 1.dp)
            .clickable(openAppAction(LocalContext.current))
    ) {
        Text(icon, style = TextStyle(fontSize = 10.sp))
        Spacer(GlanceModifier.width(4.dp))
        Text(label, style = TextStyle(color = cp(s.sub), fontSize = 11.sp), maxLines = 1)
    }
}

@androidx.compose.runtime.Composable
private fun WeekStrip(ui: WidgetUi) {
    val s = ui.style
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            weekdayLabels(ui.lang).forEach { h ->
                Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                    Text(h, style = TextStyle(color = cp(s.dim), fontSize = 10.sp), maxLines = 1)
                }
            }
        }
        Spacer(GlanceModifier.height(2.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            ui.data.currentWeek.forEach { day ->
                Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                    val isToday = day != null && day == ui.data.today.day
                    if (isToday) {
                        Box(
                            modifier = GlanceModifier.size(20.dp).background(ImageProvider(R.drawable.widget_today_circle)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(num(ui.lang, day), style = TextStyle(color = cp(DARK), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                        }
                    } else {
                        Text(
                            day?.let { num(ui.lang, it) } ?: "",
                            style = TextStyle(color = cp(s.sub), fontSize = 11.sp)
                        )
                    }
                }
            }
        }
    }
}

// ── Large 4×4 ───────────────────────────────────────────────────────────────
@androidx.compose.runtime.Composable
private fun LargeLayout(ui: WidgetUi, withAgenda: Boolean) {
    val t = ui.data.today
    val lang = ui.lang
    val s = ui.style
    Column(modifier = GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
        // Header
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    "${gregMonth(lang, ui.data.month - 1)} ${num(lang, ui.data.year)}",
                    style = TextStyle(color = cp(s.text), fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    "${lunarDateText(lang, t)} · ${zodiac(lang, t.zodiac)}",
                    style = TextStyle(color = cp(s.accent), fontSize = 11.sp),
                    maxLines = 1
                )
            }
            Text(t.moonEmoji, style = TextStyle(fontSize = 24.sp))
        }
        Spacer(GlanceModifier.height(6.dp))

        // Weekday headers
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            weekdayLabels(lang).forEachIndexed { i, h ->
                Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                    val color = when (i) {
                        0 -> s.sunday
                        6 -> s.saturday
                        else -> s.dim
                    }
                    Text(h, style = TextStyle(color = cp(color), fontSize = 11.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                }
            }
        }
        Spacer(GlanceModifier.height(2.dp))
        GlassDivider(s.hairline)

        // Calendar grid — takes every bit of height the list does not, so each
        // day keeps room for its lunar day under the date.
        Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            val cells = buildList {
                repeat(ui.data.firstDow) { add(null) }
                for (day in 1..ui.data.daysInMonth) add(day)
                while (size % 7 != 0) add(null)
            }
            cells.chunked(7).forEach { week ->
                Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    week.forEachIndexed { col, day ->
                        GridCell(ui, day, col)
                    }
                }
            }
        }

        // Only the tallest size has room for the agenda under the full month.
        if (withAgenda) {
            Spacer(GlanceModifier.height(4.dp))
            GlassDivider(s.hairline)
            Spacer(GlanceModifier.height(2.dp))
            Box(modifier = GlanceModifier.fillMaxWidth().height(96.dp)) {
                AgendaList(ui, GlanceModifier.fillMaxSize())
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun androidx.glance.layout.RowScope.GridCell(ui: WidgetUi, day: Int?, col: Int) {
    val s = ui.style
    if (day == null) {
        Box(modifier = GlanceModifier.defaultWeight()) {}
        return
    }
    val kd = ui.data.monthDays.getOrNull(day - 1)
    val isToday = day == ui.data.today.day
    val dayColor = when {
        isToday -> s.accent
        day in ui.data.holidayDays -> s.sunday
        col == 0 -> s.sunday
        col == 6 -> s.saturday
        else -> s.text
    }
    var cellMod = GlanceModifier.defaultWeight().fillMaxHeight().padding(1.dp)
    if (isToday) cellMod = cellMod.background(ImageProvider(R.drawable.widget_today_bg))

    Box(modifier = cellMod, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                num(ui.lang, day),
                style = TextStyle(
                    color = cp(dayColor),
                    fontSize = 13.sp,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                ),
                maxLines = 1
            )
            if (kd != null) {
                // Lunar day; the 1st, 8th and 15th (moon days) in gold. Holidays
                // show as a red date rather than a dot, which cost a third line.
                val lunarHighlight = kd.lunarDayVal == 1 || kd.lunarDayVal == 15 || kd.lunarDayVal == 8
                Text(
                    num(ui.lang, kd.lunarDayVal),
                    style = TextStyle(color = cp(if (lunarHighlight) s.accent else s.dim), fontSize = 9.sp),
                    maxLines = 1
                )
            }
        }
    }
}

/** Manifest-registered receiver that hosts [KhmerCalendarWidget]. */
class KhmerCalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KhmerCalendarWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetDayChange.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetDayChange.schedule(context)
    }
}
