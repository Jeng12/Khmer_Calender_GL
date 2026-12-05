package com.aistudio.khmercalendar

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.aistudio.khmercalendar.core.AppLanguage
import com.aistudio.khmercalendar.core.LocalAppLanguage
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.data.AuthStore
import com.aistudio.khmercalendar.ui.navigation.AppTab
import com.aistudio.khmercalendar.ui.navigation.MainAppLayout
import com.aistudio.khmercalendar.ui.theme.DarkAppColors
import com.aistudio.khmercalendar.ui.theme.LightAppColors
import com.aistudio.khmercalendar.ui.theme.LocalAppColors
import com.aistudio.khmercalendar.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Phone screenshots for the Play Store listing: 1080 × 1920 (9:16), with sample
 * notes and a work schedule. Regenerate with
 * `./gradlew recordRoborazziDebug --tests "*PlayStoreScreenshotTest"`;
 * the images land in app/src/test/screenshots/store_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-normal-long-notround-any-xxhdpi-keyshidden-nonav", sdk = [36])
class PlayStoreScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context get() = ApplicationProvider.getApplicationContext()

  @Before
  fun seedSampleData() {
    AuthStore.clearForTests(context)
    AppStore.clearLocalUserData(context)
    AppStore.addNote(context, 2026, 5, 15, "Family dinner · ញ៉ាំអាហារជុំគ្រួសារ")
    AppStore.addNote(context, 2026, 5, 20, "Pay electricity bill · បង់ថ្លៃភ្លើង")
    AppStore.addCustomHoliday(context, 5, 22, "ខួបកំណើតម្តាយ", "Mum's birthday")

    // Two-shift rota: day, day, night, night, off, off.
    val pattern = List(AppStore.CYCLE_SLOTS) { i ->
      when (i % 6) {
        0, 1 -> "day"
        2, 3 -> "night"
        else -> null
      }
    }
    AppStore.saveShiftCycle(
      context,
      AppStore.ShiftCycle(
        systemType = 2,
        shifts = AppStore.presetShifts(2),
        dayAssignments = pattern,
        remind = true,
        reminderMinutesBefore = 30
      )
    )
    val today = LocalDate.now()
    AppStore.saveMonthlySchedules(
      context,
      mapOf(AppStore.cycleKey(today.year, today.monthValue, today.dayOfMonth) to pattern)
    )
  }

  @After
  fun clear() {
    AppStore.clearLocalUserData(context)
    AppStore.clearShiftCycle(context)
  }

  private fun capture(tab: AppTab, language: AppLanguage, dark: Boolean, name: String) {
    composeTestRule.setContent {
      MyApplicationTheme(darkTheme = dark) {
        CompositionLocalProvider(
          LocalAppLanguage provides language,
          LocalAppColors provides if (dark) DarkAppColors else LightAppColors
        ) {
          MainAppLayout(
            currentTab = tab,
            onTabChange = {},
            calendarYear = 2026,
            calendarMonth = 5,
            selectedDayIndex = 15,
            onCalendarMonthChange = { _, _ -> },
            onDaySelect = {},
            selectedHolidayFilter = "ទាំងអស់",
            onHolidayFilterChange = {},
            onLogOut = {},
            isDarkMode = dark,
            appLanguage = language
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/store_$name.png")
  }

  @Test fun home_km() = capture(AppTab.HOME, AppLanguage.KM, dark = true, name = "km_1_home")
  @Test fun calendar_km() = capture(AppTab.CALENDAR, AppLanguage.KM, dark = true, name = "km_2_calendar")
  @Test fun holidays_km() = capture(AppTab.HOLIDAYS, AppLanguage.KM, dark = true, name = "km_3_holidays")
  @Test fun schedule_km() = capture(AppTab.SCHEDULE, AppLanguage.KM, dark = true, name = "km_4_schedule")
  @Test fun calendar_light_km() = capture(AppTab.CALENDAR, AppLanguage.KM, dark = false, name = "km_5_calendar_light")
  @Test fun profile_km() = capture(AppTab.PROFILE, AppLanguage.KM, dark = true, name = "km_6_profile")

  @Test fun home_en() = capture(AppTab.HOME, AppLanguage.EN, dark = true, name = "en_1_home")
  @Test fun calendar_en() = capture(AppTab.CALENDAR, AppLanguage.EN, dark = true, name = "en_2_calendar")
  @Test fun holidays_en() = capture(AppTab.HOLIDAYS, AppLanguage.EN, dark = true, name = "en_3_holidays")
  @Test fun schedule_en() = capture(AppTab.SCHEDULE, AppLanguage.EN, dark = true, name = "en_4_schedule")
  @Test fun calendar_light_en() = capture(AppTab.CALENDAR, AppLanguage.EN, dark = false, name = "en_5_calendar_light")
  @Test fun profile_en() = capture(AppTab.PROFILE, AppLanguage.EN, dark = true, name = "en_6_profile")
}
