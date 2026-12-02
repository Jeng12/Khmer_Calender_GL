package com.aistudio.khmercalendar

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.aistudio.khmercalendar.data.AuthStore
import com.aistudio.khmercalendar.ui.auth.ForgotScreenContent
import com.aistudio.khmercalendar.ui.auth.LoginScreenContent
import com.aistudio.khmercalendar.ui.auth.RegisterScreenContent
import com.aistudio.khmercalendar.ui.auth.SplashScreenContent
import com.aistudio.khmercalendar.ui.navigation.AppTab
import com.aistudio.khmercalendar.ui.navigation.MainAppLayout
import com.aistudio.khmercalendar.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun test_splash_screen() {
    composeTestRule.setContent {
      MyApplicationTheme {
        SplashScreenContent()
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/splash_screen.png")
  }

  @Test
  fun test_login_screen() {
    composeTestRule.setContent {
      MyApplicationTheme {
        LoginScreenContent(onBack = {}, onSignUp = {}, onForgot = {})
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/login_screen.png")
  }

  @Test
  fun test_register_screen() {
    composeTestRule.setContent {
      MyApplicationTheme {
        RegisterScreenContent(onBack = {})
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/register_screen.png")
  }

  @Test
  fun test_forgot_screen() {
    composeTestRule.setContent {
      MyApplicationTheme {
        ForgotScreenContent(onBack = {}, onEmailSupport = {})
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/forgot_screen.png")
  }

  @Test
  fun test_main_app_layout_home() {
    composeTestRule.setContent {
      MyApplicationTheme {
        MainAppLayout(
          currentTab = AppTab.HOME,
          onTabChange = {},
          calendarYear = 2026,
          calendarMonth = 5,
          selectedDayIndex = 15,
          onCalendarMonthChange = { _, _ -> },
          onDaySelect = {},
          selectedHolidayFilter = "ទាំងអស់",
          onHolidayFilterChange = {},
          onLogOut = {}
        )
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/main_home.png")
  }

  @Test
  fun test_main_app_layout_calendar() {
    composeTestRule.setContent {
      MyApplicationTheme {
        MainAppLayout(
          currentTab = AppTab.CALENDAR,
          onTabChange = {},
          calendarYear = 2026,
          calendarMonth = 5,
          selectedDayIndex = 15,
          onCalendarMonthChange = { _, _ -> },
          onDaySelect = {},
          selectedHolidayFilter = "ទាំងអស់",
          onHolidayFilterChange = {},
          onLogOut = {}
        )
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/main_calendar.png")
  }

  @Test
  fun test_main_app_layout_holidays() {
    composeTestRule.setContent {
      MyApplicationTheme {
        MainAppLayout(
          currentTab = AppTab.HOLIDAYS,
          onTabChange = {},
          calendarYear = 2026,
          calendarMonth = 5,
          selectedDayIndex = 15,
          onCalendarMonthChange = { _, _ -> },
          onDaySelect = {},
          selectedHolidayFilter = "ទាំងអស់",
          onHolidayFilterChange = {},
          onLogOut = {}
        )
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/main_holidays.png")
  }

  @Test
  fun test_main_app_layout_salary() {
    composeTestRule.setContent {
      MyApplicationTheme {
        MainAppLayout(
          currentTab = AppTab.SALARY,
          onTabChange = {},
          calendarYear = 2026,
          calendarMonth = 5,
          selectedDayIndex = 15,
          onCalendarMonthChange = { _, _ -> },
          onDaySelect = {},
          selectedHolidayFilter = "ទាំងអស់",
          onHolidayFilterChange = {},
          onLogOut = {}
        )
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/main_salary.png")
  }

  @Test
  fun test_main_app_layout_profile() {
    composeTestRule.setContent {
      MyApplicationTheme {
        MainAppLayout(
          currentTab = AppTab.PROFILE,
          onTabChange = {},
          calendarYear = 2026,
          calendarMonth = 5,
          selectedDayIndex = 15,
          onCalendarMonthChange = { _, _ -> },
          onDaySelect = {},
          selectedHolidayFilter = "ទាំងអស់",
          onHolidayFilterChange = {},
          onLogOut = {}
        )
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/main_profile.png")
  }

  @Test
  fun test_main_app_layout_profile_signed_in() {
    composeTestRule.setContent {
      MyApplicationTheme {
        MainAppLayout(
          currentTab = AppTab.PROFILE,
          onTabChange = {},
          calendarYear = 2026,
          calendarMonth = 5,
          selectedDayIndex = 15,
          onCalendarMonthChange = { _, _ -> },
          onDaySelect = {},
          selectedHolidayFilter = "ទាំងអស់",
          onHolidayFilterChange = {},
          onLogOut = {},
          session = AuthStore.Session(
            userId = "42",
            displayName = "Dara",
            email = "dara@example.com",
            accessToken = "token",
            createdAt = "2025-03-01T00:00:00Z"
          )
        )
      }
    }
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/main_profile_signed_in.png")
  }
}
