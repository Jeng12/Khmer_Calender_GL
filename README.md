# ប្រតិទិនខ្មែរ — Khmer Calendar

A Khmer lunar calendar for Android, in Khmer and English. It works without an account and
keeps your data on your phone; an optional account syncs it between phones.

Getting it onto Google Play: **[docs/RELEASE.md](docs/RELEASE.md)**.

---

## Features

- **Today**: the Khmer lunar date (waxing or waning day, lunar month), moon phase,
  Buddhist Era (ព.ស.), animal year and the next holidays.
- **Monthly calendar**: lunar days, holidays, notes, reminders and work shifts on one grid.
- **Holidays**: Cambodian public holidays and Buddhist holy days, plus your own.
- **Sila day notices (ថ្ងៃសីល)**: a 6:00 AM notification on the 8th and 15th waxing days,
  the 8th waning day and the last day of each lunar month.
- **Notes and reminders**, with your own alarm sound.
- **Work-shift schedule**: two- or three-shift rotas, shift reminders, and roster import
  from a photo (text recognition runs on the phone).
- **Salary and overtime calculator.**
- **Home-screen widgets**: today's date, agenda and a countdown timer.
- **Khmer or English, light or dark theme.**
- **Optional account**: sign in from Profile to sync notes, reminders, custom holidays and
  work schedules. Signing out keeps the data on the phone; Profile → Delete account removes
  the account.

The lunar calendar is computed from astronomical new moons for the years 1900–2200 (see
[docs/khmer_calendar_algorithm_documentation.md](docs/khmer_calendar_algorithm_documentation.md)).

---

## Build and run

Requirements: a current Android Studio (the project uses Android Gradle Plugin 9.2 and
Kotlin 2.2), JDK 17 or newer (CI uses 21), and a phone or emulator with Android 7.0
(API 24) or newer.

```bash
git clone https://github.com/Jeng12/Khmer_Calender_GL.git
cd Khmer_Calender_GL
./gradlew installDebug
```

Or open the folder in Android Studio and press **Run**. No API keys are needed. Debug
builds are signed with the shared debug key in `debug.keystore.base64`, which the build
decodes by itself.

Release builds for Google Play need your upload key: see
[docs/RELEASE.md § 4](docs/RELEASE.md#4-build-the-signed-bundle-aab). Without it,
`./gradlew bundleRelease` stops with "No upload key".

---

## Tests

```bash
./gradlew testDebugUnitTest      # unit, behaviour and screenshot tests on the JVM (Robolectric)
./gradlew recordRoborazziDebug   # re-record the screenshots in app/src/test/screenshots
./gradlew connectedAndroidTest   # instrumented tests, needs a phone or emulator
```

GitHub Actions runs the unit tests and builds a debug APK for pushes to `main` and for pull
requests (`.github/workflows/build.yml`). The **Release bundle for Google Play** workflow builds the
signed `.aab` (`.github/workflows/release.yml`).

---

## Project layout

```
app/src/main/java/com/aistudio/khmercalendar/
├── MainActivity.kt
├── calendar/     Khmer lunar calendar engine (KhmerCalendarHelper)
├── core/         language helpers, app links
├── data/         local storage (AppStore), account (AuthStore), API and sync
├── alarm/        reminders, shift reminders, Sila day notices, boot handling
├── widget/       Glance home-screen widgets
└── ui/           Compose screens: auth, navigation, tabs, theme, components
app/src/test/     Robolectric and Roborazzi tests
docs/             website for GitHub Pages (privacy policy, account deletion) and guides
play-store/       Play Console texts, graphics and form answers
```

The Kotlin package is still `com.aistudio.khmercalendar`; the app ID on Google Play is
`com.sophanit.khmercalender` (set in `app/build.gradle.kts`).

---

## Publishing

| | |
| --- | --- |
| Step-by-step release guide | [docs/RELEASE.md](docs/RELEASE.md) |
| Store texts, graphics, Data safety and App content answers | [play-store/](play-store/README.md) |
| Policy checklist | [docs/PLAY_STORE_COMPLIANCE_CHECKLIST.md](docs/PLAY_STORE_COMPLIANCE_CHECKLIST.md) |
| Server account deletion (live) and how to check it | [docs/SERVER_ACCOUNT_DELETION.md](docs/SERVER_ACCOUNT_DELETION.md) |
| Website, privacy policy, delete-account page | `docs/`, served by GitHub Pages at https://jeng12.github.io/Khmer_Calender_GL/ |

---

## Server

Sign-in and sync use the Calendar API at `https://api-calender-sigma.vercel.app/api/v1`.
The app makes no requests to it until someone signs in.

---

## License

This project is for educational and personal use. See `LICENSE` for details if present,
otherwise all rights reserved by the author.
