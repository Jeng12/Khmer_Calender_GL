# Publishing Khmer Calendar on Google Play

Step by step, from this repository to the Play Store. Things you only do once are marked **(once)**.

| | |
| --- | --- |
| Play app ID | `com.sophanit.khmercalender` (permanent: it can never change after the first upload) |
| Version | `versionCode 3`, `versionName 1.0.2` in `app/build.gradle.kts` |
| Privacy policy | https://jeng12.github.io/Khmer_Calender_GL/privacy-policy.html |
| Account deletion | https://jeng12.github.io/Khmer_Calender_GL/delete-account.html |
| Support email | sophanitkeo1803@gmail.com |
| Store texts, graphics, form answers | [`play-store/`](../play-store/README.md) |

## 1. Get the web pages online (once)

Play checks that the privacy-policy and account-deletion links work.

**Done (3 December 2026):** all three pages below load. The steps stay here in case Pages is
ever switched off.

1. Merge this branch into `main`.
2. On GitHub: **Settings → Pages → Build and deployment → Source: Deploy from a branch →
   Branch: `main`, folder `/docs` → Save**.
3. After a minute, open the three pages and check that they load:
   - https://jeng12.github.io/Khmer_Calender_GL/
   - https://jeng12.github.io/Khmer_Calender_GL/privacy-policy.html
   - https://jeng12.github.io/Khmer_Calender_GL/delete-account.html

The pages name the developer as "an independent developer (GitHub: Jeng12)". If you publish
under another developer name in Play Console, change that line in `docs/privacy-policy.html`
and `docs/delete-account.html` to match.

## 2. Server (once)

- The delete-account route is live: [SERVER_ACCOUNT_DELETION.md](SERVER_ACCOUNT_DELETION.md).
  Requests that people email from the deletion page still need deleting by hand within 30 days.
- The admin limit is live ([Sophanit-Keo/api-calender#8](https://github.com/Sophanit-Keo/api-calender/pull/8)):
  only dashboard admins can see the team roster and schedule board. To make someone else an
  admin, run `php artisan user:admin <their email>` against the production database, or in
  the SQL console: `UPDATE users SET is_admin = 1 WHERE email = '<their email>';`
- Keep the API free of Vercel browser challenges (Attack Challenge Mode / bot rules),
  or sign-in and sync stop working in the app.

## 3. Create the upload key (once, keep it forever)

Play signs the app for users with its own key (Play App Signing). You sign each upload with
your **upload key**. Create it on your computer (Java's `keytool` comes with Android Studio):

```bash
keytool -genkeypair -v -keystore my-upload-key.jks -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
```

- Choose a strong password and save the file and password in a password manager and a backup.
- Never commit it: `*.jks` is git-ignored.
- If it is ever lost or leaked, the upload key can be reset in Play Console
  (Setup → App signing → Request upload key reset).

## 4. Build the signed bundle (`.aab`)

### Option A: GitHub Actions (no Android Studio needed)

1. **(once)** Turn the keystore into text:
   - macOS/Linux: `base64 -i my-upload-key.jks | tr -d '\n' > upload-key-base64.txt`
   - Windows PowerShell:
     `[Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks")) | Out-File upload-key-base64.txt -NoNewline`
2. **(once)** GitHub → **Settings → Secrets and variables → Actions → New repository secret**:
   - `UPLOAD_KEYSTORE_BASE64`: the contents of `upload-key-base64.txt` (then delete that file)
   - `STORE_PASSWORD`: the keystore password
   - `KEY_PASSWORD`: the key password (the same one, unless you chose a different one)
   - `KEY_ALIAS`: only if you did not use `upload`
3. **Actions → "Release bundle for Google Play" → Run workflow** (or push a tag such as `v1.0.0`).
4. When it finishes, download the artifact **khmer-calendar-release-aab**. It holds
   `app-release.aab` (upload this) and `mapping.txt` (already inside the bundle; keep it as a backup).

### Option B: on your computer

Put `my-upload-key.jks` in the project folder, then:

```bash
export STORE_PASSWORD='...' KEY_PASSWORD='...'
./gradlew bundleRelease
```

The bundle is `app/build/outputs/bundle/release/app-release.aab`. Without the key and
passwords the build stops with "No upload key", so a debug-signed bundle never reaches Play.

Either way, the build also checks that the code shrinker (R8, which only the Play build goes
through) kept what the app's libraries create by name. If it stops with "R8 removed the
no-argument constructor of these classes", the message names them and says what to change.

## 5. Play Console

1. **(once)** Create a developer account at https://play.google.com/console (one-time fee,
   identity verification). A **personal** account created after November 2023 must run a
   **closed test with at least 12 testers for 14 days in a row** before it can publish to
   production. Ask friends, family or colleagues early (they need Android phones and
   Google accounts).
2. **Create app**: name `Khmer Calendar ប្រតិទិនខ្មែរ`, default language Khmer (km-KH) or
   English (en-US), App, Free. Accept the declarations.
3. **Store listing** (Grow → Store presence → Main store listing): texts from
   `play-store/listing-km.txt` and `play-store/listing-en.txt` (add the second language under
   "Manage translations"), app icon `play-store/icon-512.png`, feature graphic
   `play-store/feature-graphic.png`, phone screenshots from `play-store/screenshots/`.
   Category: **Productivity**. Contact email: sophanitkeo1803@gmail.com. Website: the Pages URL.
4. **App content** (Policy and programs → App content): every answer is in
   [`play-store/README.md`](../play-store/README.md) — privacy policy, app access, ads,
   content rating, target audience, data safety, government apps, financial features,
   health, and the exact-alarm permission.
5. **Testing → Closed testing**: create a track, add your testers' emails, upload
   `app-release.aab`, write release notes ("First release"), roll out. Accept Play App Signing
   when asked. Send the testers the opt-in link.
6. After 14 days with 12 or more testers: **Dashboard → Apply for production**, answer the
   questions about your test, then create a production release with the same bundle
   (or a newer one).

## 6. Every update

1. In `app/build.gradle.kts` increase `versionCode` by 1 (2, 3, …) and set a new
   `versionName` (for example `1.0.1`). Play refuses a bundle whose versionCode it has seen.
2. Build the bundle (step 4) and upload it to a testing track, then promote it to production.

## 7. Test before each release

Install the build from the testing track on a real phone, then check. Test that build, not
the APK from "Build and test": only the Play build is shrunk, so a problem can show up in it
alone (in 1.0.1 the widgets stayed on a spinning circle, while the APK's widgets worked).

- [ ] The app opens straight into the calendar without signing in.
- [ ] Add a note and a reminder two minutes ahead: the reminder rings.
- [ ] Profile → turn on Sila day notifications: Android asks for notification permission.
- [ ] Add each home-screen widget: within a few seconds each shows its calendar, events or
      timer, not a spinning circle. The timer's buttons start and stop it.
- [ ] Schedule → 📷 Import schedule from a picture → pick a photo of a roster: its shifts
      are read.
- [ ] Profile → Sign in or create account → create an account; the note appears after sync.
- [ ] Sign out: the note stays on the phone.
- [ ] Sign in again → Delete account → confirm (or the email fallback opens).
- [ ] Switch language and dark/light mode.
