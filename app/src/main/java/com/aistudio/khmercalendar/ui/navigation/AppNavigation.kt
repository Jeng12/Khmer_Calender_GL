package com.aistudio.khmercalendar.ui.navigation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.lifecycleScope
import com.aistudio.khmercalendar.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.aistudio.khmercalendar.calendar.*
import com.aistudio.khmercalendar.core.*
import com.aistudio.khmercalendar.alarm.*
import com.aistudio.khmercalendar.data.*
import com.aistudio.khmercalendar.ui.theme.*
import com.aistudio.khmercalendar.ui.components.*
import com.aistudio.khmercalendar.ui.navigation.*
import com.aistudio.khmercalendar.ui.auth.*
import com.aistudio.khmercalendar.ui.tabs.*

enum class AppScreen {
    SPLASH, LOGIN, REGISTER, FORGOT, MAIN_APP
}

enum class AppTab {
    HOME, CALENDAR, HOLIDAYS, SALARY, SCHEDULE, PROFILE
}

@Composable
fun KhmerCalendarApp() {
    var screenState by rememberSaveable { mutableStateOf(AppScreen.SPLASH) }
    var currentTab by rememberSaveable { mutableStateOf(AppTab.CALENDAR) }
    var showCloudSyncDisclosure by rememberSaveable { mutableStateOf(false) }
    var authInProgress by remember { mutableStateOf(false) }

    // App-wide language, persisted across launches. Defaults to Khmer.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val langPrefs = remember { context.getSharedPreferences("khmer_calendar_prefs", android.content.Context.MODE_PRIVATE) }
    var authSession by remember { mutableStateOf(AuthStore.currentSession(context)) }
    var appLanguage by rememberSaveable {
        mutableStateOf(
            if (langPrefs.getString("app_lang", "km") == "en") AppLanguage.EN else AppLanguage.KM
        )
    }
    var isDarkMode by rememberSaveable { mutableStateOf(langPrefs.getBoolean("dark_mode", true)) }

    // Today's real Gregorian date, used to open the calendar focused on the current day
    val today = remember { java.util.Calendar.getInstance() }

    // State for interactive dates — initialised to the current day
    var calendarYear by rememberSaveable { mutableIntStateOf(today.get(java.util.Calendar.YEAR)) }
    var calendarMonth by rememberSaveable { mutableIntStateOf(today.get(java.util.Calendar.MONTH) + 1) }
    var selectedDayIndex by rememberSaveable { mutableIntStateOf(today.get(java.util.Calendar.DAY_OF_MONTH)) }

    // Holiday filter state
    var selectedHolidayFilter by remember { mutableStateOf("ទាំងអស់") }

    LaunchedEffect(authSession) {
        AuthStore.setInMemorySession(authSession)
        CalendarApiRepository.setAuthSession(authSession)
    }

    fun enterMainApp(session: AuthStore.Session) {
        authSession = session
        val memberSince = session.createdAt?.take(4)?.toIntOrNull() ?: java.time.LocalDate.now().year
        langPrefs.edit()
            .putString("user_name", session.displayName)
            .putInt("member_since", memberSince)
            .putBoolean("logged_out", false)
            .apply()
        // Back to where sign-in was opened from (Profile), now showing the account.
        screenState = AppScreen.MAIN_APP
    }

    fun authErrorText(error: AuthStore.AuthResult.Error): String =
        if (appLanguage == AppLanguage.EN) error.message else error.messageKm

    // An account is optional: the splash always opens the calendar. Sign-in is
    // offered from Profile for people who want to sync between devices.
    LaunchedEffect(screenState) {
        if (screenState == AppScreen.SPLASH) {
            delay(1000)
            screenState = AppScreen.MAIN_APP
        }
    }

    // The login screens are reached from Profile, so Back returns there.
    BackHandler(enabled = screenState == AppScreen.LOGIN && !authInProgress) {
        screenState = AppScreen.MAIN_APP
    }
    BackHandler(enabled = (screenState == AppScreen.REGISTER || screenState == AppScreen.FORGOT) && !authInProgress) {
        screenState = AppScreen.LOGIN
    }

    // Explain what sync uploads the first time someone signs in.
    LaunchedEffect(screenState, authSession) {
        if (screenState == AppScreen.MAIN_APP &&
            authSession != null &&
            !langPrefs.getBoolean("cloud_sync_disclosure_seen", false)
        ) {
            showCloudSyncDisclosure = true
        }
    }

    // Refresh home-screen widgets every time the app starts, so notes/events stay current.
    LaunchedEffect(Unit) {
        com.aistudio.khmercalendar.widget.WidgetPrefs.refresh(context)
    }

    // One-time migration of the old single repeating template into per-month
    // schedules, then keep the work-schedule reminder window topped up.
    LaunchedEffect(Unit) {
        com.aistudio.khmercalendar.data.AppStore.migrateLegacyTemplate(context)
        com.aistudio.khmercalendar.alarm.WorkScheduleScheduler.sync(context)
        com.aistudio.khmercalendar.alarm.SilaNotifier.sync(context)
        // Re-arm reminders still to come: a force-stop cancels every alarm, and
        // events synced before this version were saved without one.
        withContext(Dispatchers.Default) { com.aistudio.khmercalendar.alarm.rearmReminders(context) }
    }

    LaunchedEffect(screenState, authSession) {
        if (screenState == AppScreen.MAIN_APP &&
            authSession != null &&
            langPrefs.getBoolean("cloud_sync_disclosure_seen", false)
        ) {
            // Push any local-only changes first, then pull the full work schedule
            // from the DB so the ScheduleTab always shows up-to-date data.
            SyncRepository.syncPending(context)
            SyncRepository.pullWorkScheduleFromRemote(context)
            // Shifts pulled from the account must reach the widgets too.
            com.aistudio.khmercalendar.widget.WidgetPrefs.refresh(context)
        }
    }

    // Outer edge-to-edge container
    MyApplicationTheme(darkTheme = isDarkMode) {
        CompositionLocalProvider(
            LocalAppLanguage provides appLanguage,
            LocalAppColors provides if (isDarkMode) DarkAppColors else LightAppColors
        ) {
            val C = LocalAppColors.current
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = C.bg
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Crossfade(
                        targetState = screenState,
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                        label = "ScreenTransition"
                    ) { currentScreen ->
                when (currentScreen) {
                    AppScreen.SPLASH -> SplashScreenContent()
                    AppScreen.LOGIN -> LoginScreenContent(
                        onBack = { screenState = AppScreen.MAIN_APP },
                        onSignUp = { screenState = AppScreen.REGISTER },
                        onForgot = { screenState = AppScreen.FORGOT },
                        isSubmitting = authInProgress,
                        onSubmit = { email, password ->
                            if (!authInProgress) {
                                authInProgress = true
                                scope.launch {
                                    when (val result = AuthStore.signIn(context, email, password)) {
                                        is AuthStore.AuthResult.Success -> enterMainApp(result.session)
                                        is AuthStore.AuthResult.Error -> Toast.makeText(context, authErrorText(result), Toast.LENGTH_LONG).show()
                                    }
                                    authInProgress = false
                                }
                            }
                        }
                    )
                    AppScreen.REGISTER -> RegisterScreenContent(
                        onBack = { screenState = AppScreen.LOGIN },
                        isSubmitting = authInProgress,
                        onOpenPrivacyPolicy = { context.openUrl(AppLinks.PRIVACY_POLICY_URL) },
                        onSubmit = { firstName, lastName, email, password ->
                            if (!authInProgress) {
                                authInProgress = true
                                scope.launch {
                                    when (val result = AuthStore.register(context, firstName, lastName, email, password)) {
                                        is AuthStore.AuthResult.Success -> enterMainApp(result.session)
                                        is AuthStore.AuthResult.Error -> Toast.makeText(context, authErrorText(result), Toast.LENGTH_LONG).show()
                                    }
                                    authInProgress = false
                                }
                            }
                        }
                    )
                    AppScreen.FORGOT -> ForgotScreenContent(
                        onBack = { screenState = AppScreen.LOGIN },
                        onEmailSupport = {
                            val opened = context.composeSupportEmail(
                                subject = "Password reset request - Khmer Calendar",
                                body = "Please help me reset the password for my Khmer Calendar account.\n\n" +
                                    "(Send this from the email address you registered with.)"
                            )
                            if (!opened) {
                                Toast.makeText(context, AppLinks.SUPPORT_EMAIL, Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                    AppScreen.MAIN_APP -> MainAppLayout(
                        currentTab = currentTab,
                        onTabChange = { currentTab = it },
                        calendarYear = calendarYear,
                        calendarMonth = calendarMonth,
                        selectedDayIndex = selectedDayIndex,
                        onCalendarMonthChange = { year, month ->
                            calendarYear = year
                            calendarMonth = month
                            selectedDayIndex = 1 // reset to 1st of month
                        },
                        onDaySelect = { selectedDayIndex = it },
                        onGoToToday = {
                            val cal = java.util.Calendar.getInstance()
                            calendarYear = cal.get(java.util.Calendar.YEAR)
                            calendarMonth = cal.get(java.util.Calendar.MONTH) + 1
                            selectedDayIndex = cal.get(java.util.Calendar.DAY_OF_MONTH)
                        },
                        selectedHolidayFilter = selectedHolidayFilter,
                        onHolidayFilterChange = { selectedHolidayFilter = it },
                        session = authSession,
                        onSignIn = { screenState = AppScreen.LOGIN },
                        onLogOut = {
                            // Signing out keeps the app and this phone's data; only sync stops.
                            AuthStore.signOut(context)
                            authSession = null
                            CalendarApiRepository.setAuthSession(null)
                            Toast.makeText(
                                context,
                                tr(appLanguage, "បានចាកចេញពីគណនី", "Signed out"),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onAccountDeleted = {
                            authSession = null
                            CalendarApiRepository.setAuthSession(null)
                        },
                        isDarkMode = isDarkMode,
                        onDarkModeToggle = { enabled ->
                            isDarkMode = enabled
                            langPrefs.edit().putBoolean("dark_mode", enabled).apply()
                            // Widgets set to follow the app's theme switch with it.
                            scope.launch { com.aistudio.khmercalendar.widget.WidgetPrefs.refresh(context) }
                        },
                        appLanguage = appLanguage,
                        onLanguageChange = { lang ->
                            appLanguage = lang
                            langPrefs.edit()
                                .putString("app_lang", if (lang == AppLanguage.EN) "en" else "km")
                                .apply()
                            // Widgets set to follow the app's language switch with it.
                            scope.launch { com.aistudio.khmercalendar.widget.WidgetPrefs.refresh(context) }
                        }
                    )
                }
            }
            if (showCloudSyncDisclosure) {
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text(tr(appLanguage, "ធ្វើសមកាលកម្មទិន្នន័យ", "Cloud sync"), color = C.text) },
                    text = {
                        Text(
                            tr(
                                appLanguage,
                                "ពេលបើកសមកាលកម្ម កំណត់ត្រា ការរំលឹក កាលវិភាគការងារ និងថ្ងៃឈប់សម្រាកផ្ទាល់ខ្លួនរបស់អ្នក នឹងត្រូវរក្សាទុកក្នុងម៉ាស៊ីនមេរបស់យើង (api-calender-sigma.vercel.app) ដើម្បីអោយអ្នកប្រើវាលើឧបករណ៍ផ្សេងទៀតបាន។ អ្នកអាចបិទវាឥឡូវនេះ ឬពេលក្រោយក្នុងផ្ទាំងប្រវត្តិរូប។",
                                "With sync on, your notes, reminders, work schedules and custom holidays are stored on our server (api-calender-sigma.vercel.app) so you can use them on your other devices. You can turn sync off now or later in Profile."
                            ),
                            color = C.subText,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                AppStore.setCloudSyncEnabled(context, true)
                                langPrefs.edit().putBoolean("cloud_sync_disclosure_seen", true).apply()
                                showCloudSyncDisclosure = false
                                scope.launch { SyncRepository.syncPending(context) }
                            }
                        ) {
                            Text(tr(appLanguage, "បើកសមកាលកម្ម", "Keep sync on"), color = TraditionalGold, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                AppStore.setCloudSyncEnabled(context, false)
                                langPrefs.edit().putBoolean("cloud_sync_disclosure_seen", true).apply()
                                showCloudSyncDisclosure = false
                            }
                        ) {
                            Text(tr(appLanguage, "បិទ", "Turn off"), color = C.subText)
                        }
                    },
                    containerColor = C.surface,
                    shape = RoundedCornerShape(16.dp)
                )
            }
        }
    }
    }
    }
}


/* ─────────────────────────────────────────────────────────────
   MAIN APPLICATION CONTAINER & NAVIGATION
───────────────────────────────────────────────────────────── */

@Composable
fun MainAppLayout(
    currentTab: AppTab,
    onTabChange: (AppTab) -> Unit,
    calendarYear: Int,
    calendarMonth: Int,
    selectedDayIndex: Int,
    onCalendarMonthChange: (Int, Int) -> Unit,
    onDaySelect: (Int) -> Unit,
    onGoToToday: () -> Unit = {},
    selectedHolidayFilter: String,
    onHolidayFilterChange: (String) -> Unit,
    onLogOut: () -> Unit,
    isDarkMode: Boolean = true,
    onDarkModeToggle: (Boolean) -> Unit = {},
    appLanguage: AppLanguage = AppLanguage.KM,
    onLanguageChange: (AppLanguage) -> Unit = {},
    session: AuthStore.Session? = null,
    onSignIn: () -> Unit = {},
    onAccountDeleted: () -> Unit = {}
) {
    val C = LocalAppColors.current
    Scaffold(
        bottomBar = {
            CustomBottomBar(currentTab = currentTab, onTabSelect = onTabChange)
        },
        containerColor = C.bg
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Crossfade(
                targetState = currentTab,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                label = "TabTransition"
            ) { tab ->
                when (tab) {
                    AppTab.HOME -> HomeTabContent(onTabSelect = onTabChange)
                    AppTab.CALENDAR -> CalendarTabContent(
                        year = calendarYear,
                        month = calendarMonth,
                        selectedDay = selectedDayIndex,
                        onMonthChange = onCalendarMonthChange,
                        onDayChange = onDaySelect,
                        onGoToToday = onGoToToday
                    )
                    AppTab.HOLIDAYS -> HolidaysTabContent(
                        displayedYear = calendarYear,
                        selectedFilter = selectedHolidayFilter,
                        onFilterChange = onHolidayFilterChange
                    )
                    AppTab.SALARY -> SalaryCalculatorTabContent()
                    AppTab.SCHEDULE -> ScheduleTabContent()
                    AppTab.PROFILE -> ProfileSettingsContent(
                        onLogOut = onLogOut,
                        isDarkMode = isDarkMode,
                        onDarkModeToggle = onDarkModeToggle,
                        appLanguage = appLanguage,
                        onLanguageChange = onLanguageChange,
                        onOpenSchedule = { onTabChange(AppTab.SCHEDULE) },
                        session = session,
                        onSignIn = onSignIn,
                        onAccountDeleted = onAccountDeleted
                    )
                }
            }
        }
    }
}
