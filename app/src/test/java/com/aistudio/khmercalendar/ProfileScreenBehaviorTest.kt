package com.aistudio.khmercalendar

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.aistudio.khmercalendar.data.AppStore
import com.aistudio.khmercalendar.data.AuthStore
import com.aistudio.khmercalendar.ui.tabs.ProfileSettingsContent
import com.aistudio.khmercalendar.ui.theme.MyApplicationTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileScreenBehaviorTest {

    @get:Rule val composeTestRule = createComposeRule()

    private lateinit var context: Context

    // createdAt is set so the screen does not fetch the profile from the network.
    private val session = AuthStore.Session(
        userId = "42",
        displayName = "Dara",
        email = "dara@example.com",
        accessToken = "token",
        createdAt = "2025-03-01T00:00:00Z"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AuthStore.clearForTests(context)
        AppStore.clearLocalUserData(context)
    }

    @After
    fun tearDown() {
        AuthStore.clearForTests(context)
        AppStore.clearLocalUserData(context)
    }

    @Test
    fun guestIsOfferedSignInAndHasNoAccountActions() {
        var signInCount = 0
        composeTestRule.setContent {
            MyApplicationTheme {
                ProfileSettingsContent(onLogOut = {}, onSignIn = { signInCount++ })
            }
        }

        composeTestRule.onAllNodesWithTag("profile_sign_out").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("profile_delete_account").assertCountEquals(0)
        composeTestRule.onNodeWithTag("profile_sign_in").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { assertEquals(1, signInCount) }
    }

    @Test
    fun signOutAsksForConfirmation() {
        var signOutCount = 0
        composeTestRule.setContent {
            MyApplicationTheme {
                ProfileSettingsContent(onLogOut = { signOutCount++ }, session = session)
            }
        }

        composeTestRule.onNodeWithTag("profile_account_email").fetchSemanticsNode()
        composeTestRule.onAllNodesWithTag("profile_sign_in").assertCountEquals(0)
        composeTestRule.onNodeWithTag("profile_sign_out").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(0, signOutCount) }

        composeTestRule.onNodeWithTag("confirm_sign_out").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(1, signOutCount) }
    }

    @Test
    fun deleteAccountAsksForConfirmationFirst() {
        var deletedCount = 0
        composeTestRule.setContent {
            MyApplicationTheme {
                ProfileSettingsContent(onLogOut = {}, session = session, onAccountDeleted = { deletedCount++ })
            }
        }

        composeTestRule.onAllNodesWithTag("confirm_delete_account").assertCountEquals(0)
        composeTestRule.onNodeWithTag("profile_delete_account").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("confirm_delete_account").fetchSemanticsNode()
        composeTestRule.runOnIdle { assertEquals(0, deletedCount) }
    }
}
