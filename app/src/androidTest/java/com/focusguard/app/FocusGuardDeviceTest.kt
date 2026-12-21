package com.focusguard.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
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
            if (!PermissionAudit.read(compose.activity).appAccess) {
                compose.onNodeWithText("Open dashboard").assertIsNotEnabled()
                return
            }
            tap("Open dashboard")
        }
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Insights").fetchSemanticsNodes().isNotEmpty() }
        check(LaunchableAppInventory.cachedApps() == null) { "The Focus screen loaded installed app labels." }
        listOf("Block" to "Short videos","Study Mode" to "Focus timer","Insights" to "Today","Settings" to "System health").forEach { (tab,label) ->
            compose.onNodeWithContentDescription(tab).performClick()
            waitFor(label)
            if (tab == "Block") {
                compose.waitUntil(15000) { LaunchableAppInventory.cachedApps() != null }
                tap("Web")
                waitFor("Browser protection")
                compose.onNodeWithText("Block adult sites").assertExists()
                compose.onNodeWithText("Filter adult sites with VPN").assertExists()
                tap("Apps")
            }
            if (tab == "Insights") {
                compose.waitForIdle()
                compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("App activity"))
                tap("Attempts")
                compose.onNodeWithText("Attempts").assertIsSelected()
            }
            if (tab == "Settings") {
                compose.waitForIdle()
                compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Review access"))
                tap("Review access")
                waitFor("Usage Access")
                androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                    .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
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
            waitFor("Enable device admin")
            compose.onNodeWithText("Start 25 min session").assertIsNotEnabled()
            tap("Cancel")
            compose.waitForIdle()
            check(compose.activity.repo.state.value?.runtime?.session == null)
        }
    }
    private fun fixture(ready: Boolean, locked: Boolean, exercise: (FocusRepository) -> Unit) {
        compose.waitUntil(20000) { compose.activity.repo.state.value != null }
        val repo = compose.activity.repo
        val before = requireNotNull(repo.state.value)
        try {
            runBlocking {
                repo.transact { state,now ->
                    state.copy(settings = SettingsData(cooldown=5,lockWork=locked),
                        runtime = RuntimeData(ready=ready,strict=true)).start(now,"Read")
                }
            }
            exercise(repo)
        } finally {
            runBlocking { repo.transact { _,_ -> before } }
        }
    }

    @Test fun legacySetupCanRecoverAndCancelWithoutGrants() = fixture(false,false) { repo ->
        compose.activityRule.scenario.recreate()
        tap("Request unlock · 5 min")
        compose.waitUntil(10000) { repo.state.value?.runtime?.unlockId != null }
        val id = repo.state.value!!.runtime.unlockId
        tap("End session")
        tap("Cancel")
        check(repo.state.value!!.runtime.session != null)
        tap("End session")
        tap("End focus")
        compose.waitUntil(10000) { repo.state.value?.runtime?.session == null }
        check(id == repo.state.value!!.runtime.unlockId)
        check(!repo.state.value!!.runtime.ready)
        waitFor("Get started")
    }

    @Test fun activeLockViewSurvivesRecreationAndShowsRelease() = fixture(true,true) { repo ->
        compose.waitUntil(15000) { compose.onAllNodesWithContentDescription("Settings").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("System health")
        val action = if (UninstallProtection.active(compose.activity)) "View active locks" else "Device admin is off · review locks"
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(action))
        tap(action)
        waitFor("View focus timer")
        compose.onNodeWithText("End session").assertDoesNotExist()
        compose.onNodeWithText("Deactivate device admin").assertDoesNotExist()
        compose.activityRule.scenario.recreate()
        tap("Request unlock · 5 min")
        compose.waitUntil(10000) { repo.state.value?.runtime?.unlockId != null }
        runBlocking { repo.transact { state,time ->
            state.reconcile(time.copy(elapsed=time.elapsed+26*60000,wall=time.wall+26*60000))
        } }
        compose.waitUntil(10000) { compose.onAllNodesWithText("View focus timer").fetchSemanticsNodes().isEmpty() }
        tap("Close")
        waitFor("System health")
        check(repo.state.value!!.days.values.sumOf { it.sessions } >= 1)
    }
}

/** Independent of onboarding and its grants. No test ever confirms an actual data reset. */
class StorageDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ManageStorageActivity>()

    private fun waitFor(text: String) {
        compose.waitUntil(20000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun tap(text: String) {
        waitFor(text)
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    @Test fun resetConsentExpiresOnRecreationBackgroundAndNewRestriction() {
        val repo = compose.activity.repo
        tap("Clear app data")
        waitFor("Erase data")
        tap("Cancel")
        compose.onNodeWithText("Erase data").assertDoesNotExist()
        tap("Clear app data")
        waitFor("Erase data")
        compose.activityRule.scenario.recreate()
        waitFor("Clear app data")
        compose.onNodeWithText("Erase data").assertDoesNotExist()
        tap("Clear app data")
        waitFor("Erase data")
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        waitFor("Clear app data")
        compose.onNodeWithText("Erase data").assertDoesNotExist()
        val before = requireNotNull(repo.state.value)
        try {
            tap("Clear app data")
            waitFor("Erase data")
            runBlocking { repo.transact { s,_ -> s.copy(runtime=s.runtime.copy(strict=true)) } }
            waitFor("FocusGuard controls locked")
            compose.onNodeWithText("Erase data").assertDoesNotExist()
            compose.onNodeWithText("Clear app data").assertDoesNotExist()
        } finally {
            runBlocking { repo.transact { _,_ -> before } }
        }
        waitFor("Clear app data")
        compose.onNodeWithText("Erase data").assertDoesNotExist()
    }
}
