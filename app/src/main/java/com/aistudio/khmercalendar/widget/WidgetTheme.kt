package com.aistudio.khmercalendar.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.unit.ColorProvider
import com.aistudio.khmercalendar.MainActivity
import com.aistudio.khmercalendar.R

// ── Shared glassmorphism palette + theming for all home-screen widgets ──────
internal val GOLD = Color(0xFFC8973A)
internal val GOLD_LIGHT = Color(0xFFE8B84B)
internal val RED = Color(0xFFE53935)
internal val SAT_BLUE = Color(0xFF5599FF)
internal val DARK = Color(0xFF0D0820)

internal fun cp(c: Color) = ColorProvider(c)

/** Theme-dependent surface + text colors (chosen from the widget theme setting). */
internal data class WidgetStyle(
    val bgRes: Int,
    val text: Color,
    val sub: Color,
    val dim: Color,
    val hairline: Color,
    /** Gold for text: plain [GOLD] is too faint to read on the light background. */
    val accent: Color,
    val sunday: Color,
    val saturday: Color,
    /** Timer play button: translucent on dark; on light the translucent white disappears. */
    val playBgRes: Int,
    val onPlay: Color,
    val timerDotRes: Int
)

internal val DARK_STYLE = WidgetStyle(
    bgRes = R.drawable.widget_glass_bg,
    text = Color(0xFFF5F0E8),
    sub = Color(0x8CF5F0E8),   // ~55% cream
    dim = Color(0x47F5F0E8),   // ~28% cream
    hairline = Color(0x14FFFFFF),
    accent = GOLD,
    sunday = RED,
    saturday = SAT_BLUE,
    playBgRes = R.drawable.widget_timer_button_bg,
    onPlay = Color.White,
    timerDotRes = R.drawable.widget_timer_dot
)

internal val LIGHT_STYLE = WidgetStyle(
    bgRes = R.drawable.widget_glass_bg_light,
    text = Color(0xFF2C1F0E),
    sub = Color(0xCC6B5436),
    dim = Color(0x996B5436),
    hairline = Color(0x1A000000),
    accent = Color(0xFF7A4F09),   // the app's own light-theme gold text colour
    sunday = Color(0xFFC62828),
    saturday = Color(0xFF1565C0),
    playBgRes = R.drawable.widget_timer_play_bg,
    onPlay = Color(0xFF1A1108),
    timerDotRes = R.drawable.widget_timer_dot_light
)

/** Resolve the active style from the user's widget theme preference. */
internal fun styleFor(context: Context): WidgetStyle =
    if (WidgetPrefs.resolveDark(context)) DARK_STYLE else LIGHT_STYLE

/**
 * Opens the app. Rows inside a widget's scrolling list need it on themselves:
 * the list takes the touch, so the card's own click never sees it.
 *
 * Glance gives every widget intent a unique URI, so it never matches the
 * launcher's intent. Without these flags, a tap while the app was already
 * open in the background started a second copy of it on top of the first
 * (splash screen again, and Back led to the old copy).
 */
internal fun openAppAction(context: Context): Action =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    )

/** Glass card container with a gold top shimmer; tapping opens the app. */
@Composable
internal fun GlassRoot(context: Context, bgRes: Int, content: @Composable () -> Unit) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(bgRes))
            .clickable(openAppAction(context))
    ) {
        Spacer(GlanceModifier.fillMaxWidth().height(2.dp).background(ImageProvider(R.drawable.widget_shimmer)))
        content()
    }
}

@Composable
internal fun GlassDivider(color: Color) {
    Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(cp(color)))
}
