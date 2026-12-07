package com.aistudio.khmercalendar.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.GlanceId
import androidx.glance.currentState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.aistudio.khmercalendar.core.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Shared settings for the home-screen widget, persisted in the same
 * SharedPreferences file the rest of the app uses ("khmer_calendar_prefs").
 *
 * Both the Profile settings UI and the widget's `provideGlance` read through
 * here so they agree on a single source of truth. The "follow" values defer to
 * the app-wide language/theme the user already picked.
 */
object WidgetPrefs {
    private const val FILE = "khmer_calendar_prefs"

    const val KEY_LANG = "widget_lang"    // "follow" | "km" | "en"
    const val KEY_THEME = "widget_theme"  // "follow" | "dark" | "light"

    const val FOLLOW = "follow"

    /**
     * Bumped in each widget's Glance state by [refresh]. Glance keeps a widget's
     * session alive for about 45 seconds and an update() during that time only
     * recomposes it — provideGlance does not run again — so the widgets read
     * this value to know they must reload their data (see [RefreshingData]).
     */
    val REFRESH_KEY = longPreferencesKey("widget_refresh_nonce")

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun langSetting(ctx: Context): String = prefs(ctx).getString(KEY_LANG, FOLLOW) ?: FOLLOW
    fun themeSetting(ctx: Context): String = prefs(ctx).getString(KEY_THEME, FOLLOW) ?: FOLLOW

    fun setLang(ctx: Context, value: String) {
        prefs(ctx).edit().putString(KEY_LANG, value).apply()
    }

    fun setTheme(ctx: Context, value: String) {
        prefs(ctx).edit().putString(KEY_THEME, value).apply()
    }

    /** Effective widget language, resolving "follow" against the app language. */
    fun resolveLang(ctx: Context): AppLanguage {
        val p = prefs(ctx)
        return when (p.getString(KEY_LANG, FOLLOW)) {
            "en" -> AppLanguage.EN
            "km" -> AppLanguage.KM
            else -> if (p.getString("app_lang", "km") == "en") AppLanguage.EN else AppLanguage.KM
        }
    }

    /** Effective widget theme (dark = true), resolving "follow" against dark mode. */
    fun resolveDark(ctx: Context): Boolean {
        val p = prefs(ctx)
        return when (p.getString(KEY_THEME, FOLLOW)) {
            "dark" -> true
            "light" -> false
            else -> p.getBoolean("dark_mode", true)
        }
    }

    /** Re-render every placed instance of all widgets (e.g. after a setting/data change). */
    suspend fun refresh(ctx: Context) {
        refreshWidget(ctx, KhmerCalendarWidget(), KhmerCalendarWidgetReceiver::class.java)
        refreshWidget(ctx, KhmerAgendaWidget(), KhmerAgendaWidgetReceiver::class.java)
        refreshWidget(ctx, KhmerTimerWidget(), KhmerTimerWidgetReceiver::class.java)
        WidgetDayChange.schedule(ctx)
    }

    /**
     * Re-render every placed instance of one widget with fresh data. Writing a
     * new [REFRESH_KEY] first is what makes a widget whose session is still
     * running reload; a plain update() would re-send the content it already had.
     *
     * The widgets are looked up in Android's own list, by [receiver]. Glance's
     * list (GlanceAppWidgetManager.getGlanceIds) only has widgets whose receiver
     * has run, filed under the widget class names of the build that ran it. A
     * widget whose first update the phone never let the app answer, or one
     * filed by the previous version of the app, was missing from it, so opening
     * the app left that widget on its loading spinner.
     */
    internal suspend fun refreshWidget(
        ctx: Context,
        widget: GlanceAppWidget,
        receiver: Class<out GlanceAppWidgetReceiver>
    ) {
        val placed = try {
            AppWidgetManager.getInstance(ctx)?.getAppWidgetIds(ComponentName(ctx, receiver))
        } catch (_: RuntimeException) {
            null
        } ?: return
        val glanceIds = GlanceAppWidgetManager(ctx)
        placed.forEach { appWidgetId ->
            try {
                val id = glanceIds.getGlanceIdBy(appWidgetId)
                updateAppWidgetState(ctx, id) { it[REFRESH_KEY] = System.nanoTime() }
                widget.update(ctx, id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // One widget failing to refresh must not stop the others.
            }
        }
    }
}

/**
 * A widget's data for one Glance session, reloaded whenever [WidgetPrefs.refresh]
 * runs. Glance draws a widget once per size (five times for the calendar
 * widget), so the reload is shared: one load per refresh, not one per size.
 */
internal class RefreshingData<T> @VisibleForTesting internal constructor(
    initial: T,
    private var loadedFor: Long?,
    private val load: () -> T
) {
    private val state = mutableStateOf(initial)
    private val mutex = Mutex()

    @VisibleForTesting
    internal val value: T get() = state.value

    @Composable
    fun current(): T {
        val nonce = currentState<Preferences>()[WidgetPrefs.REFRESH_KEY]
        LaunchedEffect(nonce) { reloadFor(nonce) }
        return state.value
    }

    @VisibleForTesting
    internal suspend fun reloadFor(nonce: Long?) = mutex.withLock {
        if (nonce == loadedFor) return@withLock
        // If loading fails, keep showing what the widget had rather than an error.
        runCatching { withContext(Dispatchers.Default) { load() } }
            .onSuccess { state.value = it; loadedFor = nonce }
    }

    companion object {
        /** Loads the data for a widget session that is starting. */
        suspend fun <T> start(context: Context, id: GlanceId, load: () -> T): RefreshingData<T> {
            // Read the refresh marker before loading: a refresh that lands while
            // this load runs then carries a newer marker and loads again.
            val nonce = try {
                getAppWidgetState(context, PreferencesGlanceStateDefinition, id)[WidgetPrefs.REFRESH_KEY]
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val initial = withContext(Dispatchers.Default) { load() }
            return RefreshingData(initial, nonce, load)
        }
    }
}

/**
 * Refreshes the calendar and agenda widgets just after midnight, so they move
 * to the new day straight away instead of at their next periodic update (up to
 * 30 minutes later for the calendar, 6 hours for the agenda). The alarm does
 * not wake the phone: if it is asleep at midnight, the refresh happens as soon
 * as it wakes.
 */
object WidgetDayChange {
    private const val REQUEST_CODE = 910_100
    private const val WINDOW_MS = 10 * 60_000L

    fun schedule(ctx: Context) {
        val alarms = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = PendingIntent.getBroadcast(
            ctx, REQUEST_CODE, Intent(ctx, WidgetDayChangeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (!hasDatedWidgets(ctx)) {
            alarms.cancel(intent)
            return
        }
        val nextMidnight = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 30); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        runCatching { alarms.setWindow(AlarmManager.RTC, nextMidnight, WINDOW_MS, intent) }
    }

    private fun hasDatedWidgets(ctx: Context): Boolean {
        val manager = AppWidgetManager.getInstance(ctx) ?: return false
        return listOf(KhmerCalendarWidgetReceiver::class.java, KhmerAgendaWidgetReceiver::class.java)
            .any { manager.getAppWidgetIds(ComponentName(ctx, it)).isNotEmpty() }
    }
}

/** Receives [WidgetDayChange]'s midnight alarm; refreshing also arms the next one. */
class WidgetDayChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetPrefs.refresh(context.applicationContext)
            } catch (_: Throwable) {
                WidgetDayChange.schedule(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
