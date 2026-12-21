package com.focusguard.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class StorageAccess(val canErase: Boolean = false) {
    LOADING, PROTECTED, ADMIN, AVAILABLE(true), UNREADABLE, UNKNOWN
}

internal fun storageAccess(state: FocusState?, now: Now, admin: Boolean?): StorageAccess = when {
    state?.protectingAccess(now) == true -> StorageAccess.PROTECTED
    state == null -> StorageAccess.UNREADABLE
    admin == null || state.eligibility.uncertain -> StorageAccess.UNKNOWN
    admin -> StorageAccess.ADMIN
    else -> StorageAccess.AVAILABLE
}

/** Android's Manage space entry point. The system remains in charge of the actual reset. */
class ManageStorageActivity : ComponentActivity() {
    private var admin by mutableStateOf<Boolean?>(null)
    private var pending: ManagementReview? = null
    override fun onPause() {
        pending?.cancel()
        super.onPause()
    }

    private var checking by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var failed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                checking = true
                repo.initialize().join()
                repo.refreshEligibility()
                while (isActive) {
                    admin = withContext(Dispatchers.IO) { UninstallProtection.status(applicationContext) }
                    checking = false
                    delay(1500)
                }
            }
        }
        setContent {
            FocusGuardTheme {
                val state by repo.state.collectAsStateWithLifecycle()
                val now = liveNow(state?.runtime?.let {
                    it.session != null || it.unlocking != null || it.recovering != null
                } == true)
                val access = if (checking) StorageAccess.LOADING else storageAccess(state,now,admin)
                Surface(Modifier.fillMaxSize(),color = colors.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment = Alignment.TopCenter) {
                        StoragePanel(access,state,now,busy,failed,
                            openSettings = {
                                startActivity(Route.HEALTH.intent(this@ManageStorageActivity))
                                finish()
                            },
                            retry = { recreate() },
                            review = { repo.review(state) },
                            erase = { requestErase(access,it) },
                            close = { finish() })
                    }
                }
            }
        }
    }

    private fun requestErase(reviewed: StorageAccess, review: ManagementReview) {
        if (busy || !reviewed.canErase) return
        pending = review
        busy = true
        failed = false
        lifecycleScope.launch {
            val accepted = runCatching {
                repo.refreshEligibility()
                repo.clearStorageAfterConfirmation(reviewed,review)
            }.getOrDefault(false)
            if (accepted) finish() else failed = true
            pending = null
            busy = false
        }
    }
}

@Composable
private fun StoragePanel(
    access: StorageAccess, state: FocusState?, now: Now, busy: Boolean, failed: Boolean,
    openSettings: () -> Unit, retry: () -> Unit, review: () -> ManagementReview?,
    erase: (ManagementReview) -> Unit, close: () -> Unit
) {
    var confirm by remember(access,state?.accessVersion) { mutableStateOf<ManagementReview?>(null) }
    LifecycleResumeEffect(access,state?.accessVersion) {
        onPauseOrDispose { confirm?.cancel(); confirm = null }
    }
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(Space.edge),verticalArrangement = stack) {
        if (access != StorageAccess.PROTECTED) BrandMark(52.dp)
        Text("FocusGuard storage",style = type.headlineLarge)
        Panel {
            when (access) {
                StorageAccess.LOADING -> Note("Checking saved data and device admin…")
                StorageAccess.UNKNOWN -> {
                    Heading("Couldn’t verify device admin or installed apps")
                    Note("Your data stays on this device. Retry the check before clearing it.")
                    TextButton(retry) { Text("Retry") }
                }
                StorageAccess.PROTECTED -> {
                    state?.let { RecoveryActions(it,now) }
                    Text("Clear app data is unavailable here until all active locks end.")
                    Note("Unlock and recovery run independently. Missing permissions never prevent either request.")
                }
                StorageAccess.ADMIN -> {
                    Heading("Device admin is active")
                    Note("To erase data, first deactivate device admin under Uninstall protection in FocusGuard Settings.")
                }
                StorageAccess.AVAILABLE -> {
                    Heading("App data")
                    Note("This includes your profile, app rules, study schedules and focus history. Save a backup first if you want to keep them.")
                }
                StorageAccess.UNREADABLE -> {
                    Heading("Couldn’t read saved data")
                    Note("Your original files are intact. Retry without deleting anything.")
                    TextButton(retry) { Text("Retry") }
                }
            }
            if (access.canErase) {
                OutlinedButton({ confirm = review() },Modifier.fillMaxWidth(),enabled = !busy) {
                    Text("Clear app data",color = colors.error)
                }
                if (failed) Note("Android didn’t accept the reset. Review active locks and device admin, then try again.")
            }
        }
        Button(openSettings,Modifier.fillMaxWidth(),enabled = !busy) { Text("Open FocusGuard") }
        TextButton(close,Modifier.fillMaxWidth()) { Text("Close") }
    }
    confirm?.let { ticket -> ConfirmAction("Erase all app data?",
        "This resets FocusGuard and deletes its private data. Exported backup files stay in your chosen folder. You’ll need to set up access again.",
        "Erase data",{ confirm = null },destructive = true) {
            confirm = null
            erase(ticket)
        }
    }
}
