package com.focusguard.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class FocusGuardDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        compose.waitUntil(15000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(text: String) {
        waitFor(text)
        compose.onAllNodesWithText(text).onFirst().performScrollTo().performClick()
    }

    @Test fun setupAndDestinations() {
        compose.waitUntil(20000) { compose.activity.repo.state.value != null }
        if (compose.activity.repo.state.value?.runtime?.ready == false) {
            waitFor("Get started")
            compose.onNodeWithText("Restore from Local Backup").assertExists()
            tap("Get started")
            waitFor("Your name")
            compose.onNodeWithText("Your name").performTextReplacement("Ada")
            compose.activityRule.scenario.recreate()
            waitFor("Ada")
            tap("Continue")
            waitFor("Usage Access")
            compose.onNodeWithText("Battery").assertExists()
            compose.onNodeWithText("Device admin").assertExists()
            tap("Open dashboard")
        }
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Insights").fetchSemanticsNodes().isNotEmpty() }
        listOf("Block" to "Short videos","Study Mode" to "Focus timer","Insights" to "Today","Settings" to "System health").forEach { (tab,label) ->
            compose.onNodeWithContentDescription(tab).performClick()
            waitFor(label)
            if (tab == "Settings") {
                compose.waitForIdle()
                compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Developed by Quasim"))
                compose.onNodeWithText("Developed by Quasim").assertIsDisplayed()
            }
            compose.onNodeWithContentDescription(tab).assertIsSelected()
        }
        compose.onNodeWithContentDescription("Focus").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Daily focus").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Focus").assertIsSelected()
        if (!UninstallProtection.active(compose.activity) && compose.activity.repo.state.value?.runtime?.session == null) {
            compose.waitForIdle()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Focus for 25 min"))
            tap("Focus for 25 min")
            waitFor("Enable uninstall protection")
            tap("Cancel")
            compose.waitForIdle()
            check(compose.activity.repo.state.value?.runtime?.session == null)
        }
    }
}
