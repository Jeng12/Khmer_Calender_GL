package com.aistudio.khmercalendar.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.aistudio.khmercalendar.core.AppLanguage
import com.aistudio.khmercalendar.core.gregMonth
import com.aistudio.khmercalendar.core.num
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.core.numStr
import java.util.Calendar

/** A note or reminder, ready to render. [hour] = -1 for notes (no time). */
internal data class AgendaItem(
    val sortKey: Long,
    val isEvent: Boolean,
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val text: String
)

/** Reads the user's notes + reminders from SharedPreferences into agenda items. */
internal object AgendaRepository {

    private const val MAX_ITEMS = 50

    /** Every note + event, parsed from prefs (no date filtering). */
    private fun loadAll(context: Context): List<AgendaItem> {
        val items = ArrayList<AgendaItem>()
        // The same event can be stored twice (a local reminder plus its synced
        // copy, or a duplicate created on the server). Show each one once.
        val seenEvents = HashSet<String>()

        // Events: the user's own reminders only. Work-shift reminders have their
        // own "Work shifts" section, and the countdown timer's alarm is stored
        // as a reminder too but is not an event.
        runCatching {
            AppStore.getReminders(context)
                .filter { it.kind == "reminder" }
                .forEach { r ->
                    val text = r.title.ifBlank { r.message }
                    val remoteId = r.remoteEventId?.trim().orEmpty()
                    if (remoteId.isNotEmpty() && !seenEvents.add("id:$remoteId")) return@forEach
                    if (!seenEvents.add("${r.triggerMs / 60_000L}|${text.trim()}")) return@forEach
                    val c = Calendar.getInstance().apply { timeInMillis = r.triggerMs }
                    items += AgendaItem(
                        sortKey = r.triggerMs,
                        isEvent = true,
                        year = c.get(Calendar.YEAR),
                        month = c.get(Calendar.MONTH) + 1,
                        day = c.get(Calendar.DAY_OF_MONTH),
                        hour = c.get(Calendar.HOUR_OF_DAY),
                        minute = c.get(Calendar.MINUTE),
                        text = text
                    )
                }
        }

        // Notes: one line per note (a day with three notes used to show as one
        // entry, cut off after the first note).
        runCatching {
            val seenNotes = HashSet<String>()
            AppStore.getAllNotes(context).forEach { dated ->
                val text = dated.note.text.trim()
                if (text.isEmpty()) return@forEach
                if (!seenNotes.add("${dated.year}-${dated.month}-${dated.day}|$text")) return@forEach
                val dayStart = Calendar.getInstance().apply {
                    clear()
                    set(dated.year, dated.month - 1, dated.day, 0, 0, 0)
                }.timeInMillis
                items += AgendaItem(dayStart, false, dated.year, dated.month, dated.day, -1, -1, text)
            }
        }
        return items
    }

    /** Upcoming items (today onward) — used by the agenda and calendar widgets. */
    fun load(context: Context): List<AgendaItem> {
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return loadAll(context).filter { it.sortKey >= todayStart }.sortedBy { it.sortKey }.take(MAX_ITEMS)
    }
}

/**
 * A dedicated home-screen widget that lists the user's upcoming notes and
 * reminders as a scrollable agenda. Companion to [KhmerCalendarWidget]; shares
 * the same glass styling, language and theme settings ([WidgetPrefs]).
 */
class KhmerAgendaWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Reloaded on every WidgetPrefs.refresh(): reading the items only once,
        // here, left new notes and events off the widget while Glance kept the
        // session open.
        val data = RefreshingData.start(context, id) { load(context) }
        provideContent {
            val (items, lang, style) = data.current()
            GlassRoot(LocalContext.current, style.bgRes) {
                AgendaBody(items, lang, style)
            }
        }
    }

    private fun load(context: Context) = Triple(
        AgendaRepository.load(context),
        WidgetPrefs.resolveLang(context),
        styleFor(context)
    )
}

@Composable
private fun AgendaBody(items: List<AgendaItem>, lang: AppLanguage, style: WidgetStyle) {
    Column(modifier = GlanceModifier.fillMaxSize().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Text("📅", style = TextStyle(fontSize = 15.sp))
            Spacer(GlanceModifier.width(6.dp))
            Text(
                if (lang == AppLanguage.EN) "Notes & Events" else "កំណត់ត្រា និងព្រឹត្តិការណ៍",
                style = TextStyle(color = cp(style.accent), fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        GlassDivider(style.hairline)
        Spacer(GlanceModifier.height(6.dp))

        if (items.isEmpty()) {
            Text(
                if (lang == AppLanguage.EN) "No upcoming notes or events" else "គ្មានកំណត់ត្រា ឬព្រឹត្តិការណ៍ខាងមុខ",
                style = TextStyle(color = cp(style.dim), fontSize = 11.sp)
            )
        } else {
            LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
                items(items) { item -> AgendaRow(item, lang, style) }
            }
        }
    }
}

@Composable
private fun AgendaRow(item: AgendaItem, lang: AppLanguage, style: WidgetStyle) {
    val dateLabel = buildString {
        append("${num(lang, item.day)} ${gregMonth(lang, item.month - 1)}")
        if (item.isEvent && item.hour >= 0) {
            append(" · ")
            append(numStr(lang, "%02d:%02d".format(item.hour, item.minute)))
        }
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 5.dp)
            .clickable(openAppAction(LocalContext.current)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (item.isEvent) "⏰" else "📝", style = TextStyle(fontSize = 14.sp))
        Spacer(GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                item.text.ifBlank { if (lang == AppLanguage.EN) "(untitled)" else "(គ្មានចំណងជើង)" },
                style = TextStyle(color = cp(style.text), fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 2
            )
            Text(dateLabel, style = TextStyle(color = cp(if (item.isEvent) style.accent else style.sub), fontSize = 9.sp), maxLines = 1)
        }
    }
}

/** Manifest-registered receiver that hosts [KhmerAgendaWidget]. */
class KhmerAgendaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KhmerAgendaWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetDayChange.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetDayChange.schedule(context)
    }
}
