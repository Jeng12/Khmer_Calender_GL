package com.aistudio.khmercalendar.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Public web pages and the support address the app links to.
 *
 * The pages are served by GitHub Pages from this repository's `docs/` folder
 * (Settings → Pages → Deploy from branch `main`, folder `/docs`). The same
 * privacy-policy and account-deletion URLs must be entered in Play Console.
 */
object AppLinks {
    const val SUPPORT_EMAIL = "sophanitkeo1803@gmail.com"
    const val WEBSITE_URL = "https://jeng12.github.io/Khmer_Calender_GL/"
    const val PRIVACY_POLICY_URL = WEBSITE_URL + "privacy-policy.html"
    const val DELETE_ACCOUNT_URL = WEBSITE_URL + "delete-account.html"
}

/** Open [url] in the user's browser. Returns false when no app can open it. */
fun Context.openUrl(url: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
}

/**
 * Open the user's email app with a pre-filled message to [AppLinks.SUPPORT_EMAIL].
 * Nothing is sent until the user presses send. Returns false when no email app
 * is installed, so the caller can show the address instead.
 */
fun Context.composeSupportEmail(subject: String, body: String): Boolean {
    val uri = Uri.parse(
        "mailto:${AppLinks.SUPPORT_EMAIL}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
    )
    val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(AppLinks.SUPPORT_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
