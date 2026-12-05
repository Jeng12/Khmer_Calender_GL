# Server: account deletion endpoint

Google Play requires that people who create an account in the app can delete it.
The app's **Profile → Delete account** button calls:

```
DELETE https://api-calender-sigma.vercel.app/api/v1/auth/me
Authorization: Bearer <the user's token>
Accept: application/json
```

**Status (checked 3 December 2026): live.** The route was added to the server in
[Sophanit-Keo/api-calender#7](https://github.com/Sophanit-Keo/api-calender/pull/7). Production
now answers `401` to a request without a token, where it used to answer `405`.

## What it deletes

In one transaction, the server deletes:

- the user row (name, email, password hash) and every API token,
- the user's notes, calendar events, holiday events, work-schedule settings, cycles, days
  and shift templates, and the schedule entries the user created.

Schedule entries that someone else assigned to the user stay, without an assignee. Other
people's roster days that used one of the user's shift templates stay, without the shift. The
server answers `204 No Content`. The server README's "Delete Account" section has the details.

| Answer | What the app does |
| --- | --- |
| 2xx | Signs out, erases the data on the phone, shows "Your account was deleted". |
| 401, 403, 404, 405, 5xx | Offers to send the deletion request by email. |
| No connection | Shows "Cannot reach the server" and keeps the account. |

People who no longer have the app use the [deletion page](delete-account.html), which asks
them to email the request. Delete those accounts by hand within 30 days, as the page promises.

## Check it

```bash
# 1. Sign in and copy the token from the JSON answer (data.token).
curl -s -X POST https://api-calender-sigma.vercel.app/api/v1/auth/login \
  -H "Accept: application/json" -H "Content-Type: application/json" \
  -d '{"email":"test@example.com","password":"..."}'

# 2. Delete the account: expect 204.
curl -s -o /dev/null -w "%{http_code}\n" -X DELETE \
  https://api-calender-sigma.vercel.app/api/v1/auth/me \
  -H "Accept: application/json" -H "Authorization: Bearer <token>"

# 3. The token no longer works: expect 401.
curl -s -o /dev/null -w "%{http_code}\n" \
  https://api-calender-sigma.vercel.app/api/v1/auth/me \
  -H "Accept: application/json" -H "Authorization: Bearer <token>"
```

Use a test account: step 2 really deletes it.

## Also keep the API reachable from the app

The app talks to the API with plain HTTPS requests and cannot pass a browser check. If
Vercel's **Attack Challenge Mode** or a firewall rule that challenges bots is switched on
for this project, every app request gets a `403` challenge and the app shows
"The server is busy" for sign-in, sync and deletion. Keep `/api/*` free of challenges
(Vercel dashboard → project → Firewall).
