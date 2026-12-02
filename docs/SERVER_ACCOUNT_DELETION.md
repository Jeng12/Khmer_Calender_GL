# Server: account deletion endpoint

Google Play requires that people who create an account in the app can delete it.
The app's **Profile → Delete account** button calls:

```
DELETE https://api-calender-sigma.vercel.app/api/v1/auth/me
Authorization: Bearer <the user's token>
Accept: application/json
```

**Status (checked 2 December 2026): the route does not exist yet.** The server answers
`405 The DELETE method is not supported for route v1/auth/me. Supported methods: GET, HEAD.`
Until it is added, the app falls back to an email request: it opens the user's email
app with a prefilled message to sophanitkeo1803@gmail.com, and you delete the account
by hand within 30 days (the promise made on the [deletion page](delete-account.html)).

## What the endpoint must do

1. Authenticate the user from the bearer token (the same guard as `GET /auth/me`).
2. Delete, in one transaction:
   - the user row (name, email, password hash),
   - everything the user owns: notes, calendar events/reminders, holiday events,
     work shifts and work-schedule settings, and any other per-user rows,
   - all of the user's API tokens.
3. Answer `204 No Content` (or `200` with a JSON body). Any 2xx means "deleted" to the app.

| Answer | What the app does |
| --- | --- |
| 2xx | Signs out, erases the data on the phone, shows "Your account was deleted". |
| 401, 403, 404, 405, 5xx | Offers to send the deletion request by email. |
| No connection | Shows "Cannot reach the server" and keeps the account. |

## Laravel example

The API is Laravel with token auth (Sanctum), so this goes next to the existing
`GET v1/auth/me` route, inside the same `auth:sanctum` group:

```php
// routes/api.php
Route::delete('auth/me', [AccountController::class, 'destroy']);
```

```php
// app/Http/Controllers/AccountController.php
namespace App\Http\Controllers;

use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

class AccountController extends Controller
{
    public function destroy(Request $request)
    {
        $user = $request->user();

        DB::transaction(function () use ($user) {
            // Delete every table that stores this user's data.
            // Rename these to your models / relations.
            $user->notes()->delete();
            $user->events()->delete();
            $user->holidayEvents()->delete();
            $user->workShifts()->delete();
            $user->workScheduleSettings()->delete();

            $user->tokens()->delete(); // revoke every Sanctum token
            $user->delete();
        });

        return response()->noContent(); // 204
    }
}
```

If your foreign keys use `->cascadeOnDelete()`, deleting the user removes the related rows
by itself and the per-table lines can go.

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
