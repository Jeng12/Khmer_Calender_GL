# Play Console kit

Everything to paste or upload in Play Console. The order of steps is in
[docs/RELEASE.md](../docs/RELEASE.md).

## Files

| File | Where it goes | Spec |
| --- | --- | --- |
| `listing-km.txt`, `listing-en.txt` | Main store listing (Khmer and English) | title ≤ 30, short ≤ 80, full ≤ 4000 characters (checked) |
| `icon-512.png` | App icon | 512 × 512 PNG |
| `feature-graphic.png` | Feature graphic | 1024 × 500, no transparency |
| `screenshots/km-*.jpg` | Phone screenshots, Khmer listing | 1080 × 1920 JPEG, 6 images |
| `screenshots/en-*.jpg` | Phone screenshots, English listing | 1080 × 1920 JPEG, 6 images |

Upload the screenshots in their number order (1 home, 2 calendar, 3 holidays, 4 schedule,
5 light theme, 6 profile). They show the app's real screens, rendered from the test suite
with sample notes and a sample work schedule.

### Updating the graphics after the app changes

```bash
# In the repository root: record the raw screens (1080 × 1920)
./gradlew recordRoborazziDebug --tests "*PlayStoreScreenshotTest"

# Add the captions and frames, and redraw the feature graphic (needs Node.js)
cd play-store/tools
npm install
npx playwright install chromium
node store-art.js
```

The captions are in `tools/store-art.js`. The raw screens in `app/src/test/screenshots/store_*.png`
are also valid Play screenshots if you prefer them without captions.

## App content answers

### Privacy policy
`https://jeng12.github.io/Khmer_Calender_GL/privacy-policy.html`

### App access
Choose **All or some functionality is restricted**, and add these instructions:

> The app works without signing in: every calendar feature is available to everyone.
> Signing in (Profile tab → "Sign in or create account") only adds sync between phones.
> You can create a new account in the app, or use this test account:
> email: `<test account email>` password: `<password>`.
> Account deletion: Profile tab → "Delete account" (please try it with a new account, not this
> test account).

Create the test account in the app first and do not delete it: reviewers sign in with it
at every review.

### Ads
**No**, the app does not contain ads.

### Content rating
Category: **Utility, Productivity, Communication, or Other**. Answer **No** to every question
(no violence, sexual content, bad language, drugs, gambling, no user-to-user interaction or
content sharing, no location sharing, no digital purchases, no web browsing).
Expected rating: Everyone / PEGI 3.

### Target audience and content
Age groups: **13–15, 16–17, 18 and over** (do not select ages under 13; the app is not made
for children, and choosing them would bring in the Families policy).
"Could your store listing unintentionally appeal to children?" **No**.

### News app
**No**.

### Government apps
**No**: the app is not developed by or for a government. The listing says it is not
affiliated with the Royal Government of Cambodia.

### Financial features
**My app doesn't provide any financial features** (the salary calculator only does
arithmetic on numbers the user types).

### Health apps
**No** health features.

### Exact alarm permission (`USE_EXACT_ALARM`)
If Play Console asks, choose the **calendar** use case: the app shows notifications for
the reminders and events the user creates, at the exact time the user sets, plus work-shift
reminders and a countdown timer. On Android 12 the app uses `SCHEDULE_EXACT_ALARM` instead.

### Foreground service, advertising ID, photo and video permissions
Not used. The app has no `AD_ID` permission, and roster photos are picked with Android's
photo picker, which needs no permission.

### Account deletion
- Delete account URL: `https://jeng12.github.io/Khmer_Calender_GL/delete-account.html`
- In the app: Profile → Delete account.

## Data safety form

**Overview**
- Does your app collect or share any of the required user data types? **Yes**
- Is all of the user data collected by your app encrypted in transit? **Yes**
- Account creation methods: **Username and password**
- Delete account URL: `https://jeng12.github.io/Khmer_Calender_GL/delete-account.html`
- Can users request deletion of some or all of their data without deleting their account? **Yes**

**Data types** — for every row: Collected **yes**, Shared **no**,
Processed ephemerally **no**, Required or optional: **Optional**.

| Category → data type | Why it is collected | Purposes to tick |
| --- | --- | --- |
| Personal info → Name | Account (only if the user signs in) | App functionality, Account management |
| Personal info → Email address | Account sign-in | App functionality, Account management |
| Personal info → User IDs | Account ID sent with sync requests | App functionality, Account management |
| App activity → Other user-generated content | Synced notes, custom holidays and work schedules | App functionality |
| Calendar → Calendar events | Synced reminders and events | App functionality |
| App info and performance → Diagnostics | Google ML Kit, when a roster photo is scanned | Analytics |
| Device or other IDs → Device or other IDs | ML Kit's per-installation ID, when a roster photo is scanned | Analytics |

Not collected: location, contacts, photos (the roster photo is read on the phone and not
uploaded), files, messages, financial info, health, audio, web history, installed apps.

Why these answers:
- Without an account the app sends nothing to the developer's server, but Play asks about
  everything the app *can* collect, so the account and sync data are declared as optional.
- Google ML Kit (on-device text recognition) sends Google device model, Android and app
  version, performance metrics and a per-installation ID
  ([ML Kit data disclosure](https://developers.google.com/ml-kit/android-data-disclosure)).
  Play counts data that SDKs send as collected by the app, so it is declared.
- Data sent to the hosting provider (Vercel), which processes it for us, is not "sharing".
