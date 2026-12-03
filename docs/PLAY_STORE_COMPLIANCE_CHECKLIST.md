# Google Play compliance checklist

Checked on 2 December 2026 for version 1.0.0 (`versionCode 1`).

This replaces the June 2026 audit, which described an older build (app ID
`com.aistudio.khmercalendar.fksajr`, AI features, sign-in required before use). None of
that applies to this version. The release steps are in [RELEASE.md](RELEASE.md) and the
Play Console answers in [play-store/README.md](../play-store/README.md).

## App facts

| | |
| --- | --- |
| App ID | `com.jeng12.khmercalendar` |
| SDK levels | `minSdk 24`, `targetSdk 36` |
| Account | Optional. The app opens straight into the calendar. Without an account it sends nothing to the developer's server, and holidays come from data built into the app. |
| Server | `https://api-calender-sigma.vercel.app/api/v1` (HTTPS, bearer tokens), used only when the user signs in. With sync on, it stores the user's notes, reminders, custom holidays and work schedules. |
| First sign-in | A dialog explains what sync uploads and lets the user keep it on or turn it off. Nothing is uploaded before the user answers. |
| Third-party SDKs that send data | Google ML Kit text recognition (bundled model, runs on the phone) sends diagnostics to Google when a roster photo is scanned. No ads, analytics, crash-reporting or Firebase SDKs. |
| Backup | Local data (SharedPreferences and the profile photo) is excluded from Android backup and device transfer. |

### Permissions in the release manifest

| Permission | Why |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Sign-in and sync |
| `POST_NOTIFICATIONS` | Reminders, shift reminders and Sila day notices. Asked for when the user turns one of them on. |
| `USE_EXACT_ALARM` | Reminders ring at the exact time the user sets (calendar app use case) |
| `SCHEDULE_EXACT_ALARM` (Android 12 only, `maxSdkVersion 32`) | The same on Android 12, which has no `USE_EXACT_ALARM` |
| `RECEIVE_BOOT_COMPLETED` | Sets the reminders again after the phone restarts |
| `VIBRATE` | Reminder alarms |
| `WAKE_LOCK`, `FOREGROUND_SERVICE` | Added by AndroidX WorkManager (used by the widgets). The app starts no foreground service and declares no foreground-service type, so Play's foreground-service form does not apply. |

Not requested: location, contacts, camera, microphone, storage, photos and videos (roster
photos come from Android's photo picker), phone, SMS, `AD_ID`, `QUERY_ALL_PACKAGES`.

## Policy checklist

| Policy area | Status | Notes |
| --- | --- | --- |
| Target API level | Pass | `targetSdk 36`. Play raises the required level every year by 31 August, so check the [target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878) before each update. |
| Privacy policy | Ready | Online at https://jeng12.github.io/Khmer_Calender_GL/privacy-policy.html (Khmer and English, from `docs/privacy-policy.html`). Linked in the app under Profile → Privacy policy; add the URL in Play Console. |
| Data safety form | Answers prepared | [play-store/README.md](../play-store/README.md#data-safety-form). Account data is declared as optional, and ML Kit diagnostics are declared because Play counts data sent by SDKs. |
| Account deletion | Done | Profile → Delete account calls the server's `DELETE /auth/me` (live since 3 December 2026), and the [web page](delete-account.html) covers people who no longer have the app. See [SERVER_ACCOUNT_DELETION.md](SERVER_ACCOUNT_DELETION.md). |
| User data in transit | Pass | HTTPS only; the app does not allow cleartext traffic. |
| User data on the server | To do: merge [api-calender#8](https://github.com/Sophanit-Keo/api-calender/pull/8) | Until it is merged, any signed-in account can list every account's name and email through the web dashboard's team endpoints. The app itself only reads the signed-in person's own data. |
| Notifications | Pass | Asked for in context, not at first launch. |
| Exact alarms | Declare in Play Console | Choose the calendar use case. If Play does not accept it, see [below](#if-play-does-not-accept-use_exact_alarm). |
| Foreground services | Not applicable | No foreground-service types declared. |
| Photo and video permissions | Not applicable | Photo picker only. |
| Ads | Not applicable | No ads. Answer "No" in App content. |
| Families / target audience | Declare 13 and over | A general calendar, not made for children. Do not select ages under 13. |
| Impersonation and government apps | Pass | Not an official app. The listing and the website say it is independent and not affiliated with the Royal Government of Cambodia; nothing says "official". |
| Store listing metadata | Pass | No rankings, prices, "best" or "free" claims, and no keyword lists. Title is 28 characters. Screenshots show real screens. |
| Content rating | Answers prepared | Utility; every question "No". |
| App access for reviewers | Owner action | Create a test account in the app and put it in Play Console (App content → App access). |
| Malware, device and network abuse | Pass | No dynamic code loading, no hidden downloads, no background network use beyond the user's own sync. |
| App signing | Pass | Upload key from environment variables, Play App Signing. `bundleRelease` stops if the upload key is missing, so a debug-signed bundle cannot be built by mistake. |
| Testing requirement | Owner action | A personal developer account created after November 2023 needs a closed test with at least 12 testers for 14 days before production. |

## If Play does not accept `USE_EXACT_ALARM`

`USE_EXACT_ALARM` is meant for alarm-clock and calendar apps whose core feature is an
alarm or event notification. Khmer Calendar's reminders fit the calendar use case, but if
the review disagrees:

1. In `app/src/main/AndroidManifest.xml`, remove `USE_EXACT_ALARM` and the
   `maxSdkVersion` from `SCHEDULE_EXACT_ALARM`.
2. Reminders keep working: when exact alarms are not allowed, `alarm/Alarm.kt` already
   uses a 5-minute window instead (`canScheduleExactAlarms()` → `setWindow`).
3. Optionally, add a Profile button that opens
   `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` so users can allow exact alarms.

## Before each release

Run the checks in [RELEASE.md § 7](RELEASE.md#7-test-before-each-release), and update the
privacy policy and the Data safety form if the app starts collecting anything new (a new
SDK, a new kind of synced data, analytics or ads).
