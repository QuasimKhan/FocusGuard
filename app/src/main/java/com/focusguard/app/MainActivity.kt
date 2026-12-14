package com.focusguard.app

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    private var permissionAuditState = mutableStateOf(
        PermissionAudit(
            accessibilityEnabledInSystem = false,
            accessibilityServiceConnected = false,
            batteryUnrestricted = false,
            deviceAdminActive = false,
            notificationsGranted = false,
            exactAlarmsGranted = false,
            oemAutoStartSupported = false,
            oemAutoStartAcknowledged = false,
            vpnPrepared = false
        )
    )
    private var onboardingCompletedState = mutableStateOf(false)
    private var welcomeDismissedState = mutableStateOf(false)
    private var bankingPauseActiveState = mutableStateOf(false)
    private var requestedTabState = mutableStateOf(0)
    private var lastBlockedPkgState = mutableStateOf<String?>(null)
    private var frictionPkgState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        FocusNotifier.initializeChannels(this)
        ScheduleCoordinator.scheduleDailyDigest(this)
        refreshPermissionAndOnboardingState()

        setContent {
            FocusGuardTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val audit by permissionAuditState
                    val onboardingDone by onboardingCompletedState
                    val welcomeDismissed by welcomeDismissedState
                    val bankingPauseActive by bankingPauseActiveState

                    when (OnboardingGate.resolveStage(onboardingDone, welcomeDismissed, audit, bankingPauseActive)) {
                        OnboardingStage.WELCOME -> {
                            WelcomeLaunchScreen(
                                onContinueToSetup = {
                                    welcomeDismissedState.value = true
                                }
                            )
                        }

                        OnboardingStage.PERMISSION_SETUP -> {
                            PermissionSetupScreen(
                                audit = audit,
                                isRecoveryMode = false,
                                onRefreshAudit = { refreshPermissionAndOnboardingState() },
                                onSetupComplete = {
                                    FocusPrefs.setOnboardingCompleted(this@MainActivity, true)
                                    onboardingCompletedState.value = true
                                    refreshPermissionAndOnboardingState()
                                }
                            )
                        }

                        OnboardingStage.RECOVERY -> {
                            PermissionSetupScreen(
                                audit = audit,
                                isRecoveryMode = true,
                                onRefreshAudit = { refreshPermissionAndOnboardingState() },
                                onSetupComplete = {
                                    refreshPermissionAndOnboardingState()
                                }
                            )
                        }

                        OnboardingStage.DASHBOARD -> {
                            FocusDashboard(
                                audit = audit,
                                initialTab = requestedTabState.value,
                                blockedBannerPkg = lastBlockedPkgState.value,
                                frictionPkg = frictionPkgState.value,
                                onDismissBanner = { lastBlockedPkgState.value = null },
                                onDismissFriction = { frictionPkgState.value = null },
                                onEnableUnrestrictedBattery = {
                                    SystemGuardIntents.openUnrestrictedBatterySettings(this@MainActivity)
                                },
                                onEnableAutoStart = {
                                    FocusPrefs.setAutoStartAcknowledged(this@MainActivity, true)
                                    refreshPermissionAndOnboardingState()
                                    SystemGuardIntents.openAutoStartSettings(this@MainActivity)
                                },
                                onRequestRecovery = {
                                    refreshPermissionAndOnboardingState()
                                },
                                onRefreshAudit = {
                                    refreshPermissionAndOnboardingState()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionAndOnboardingState()
        if (VpnStartupPolicy.shouldStart(
                masterActive = FocusPrefs.isMasterActive(this),
                vpnConfigured = FocusPrefs.isVpnEnabled(this),
                authorizationGranted = runCatching { VpnService.prepare(this) == null }.getOrDefault(false)
            ) &&
            !DnsVpnService.isTunnelActive
        ) {
            runCatching {
                startForegroundService(Intent(this, DnsVpnService::class.java))
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val blocked = intent.getStringExtra("blocked_pkg")
        val friction = intent.getStringExtra("friction_pkg")
        val openTab = intent.getIntExtra(FocusNotifier.EXTRA_OPEN_TAB, -1)
        if (blocked != null) lastBlockedPkgState.value = blocked
        if (friction != null) frictionPkgState.value = friction
        if (openTab in 0..4) requestedTabState.value = openTab
    }

    private fun refreshPermissionAndOnboardingState() {
        val audit = PermissionAudit.inspect(this)
        permissionAuditState.value = audit
        bankingPauseActiveState.value = FocusPrefs.isBankingPauseActive(this)
        HybridGuardService.syncWithState(this)

        var completed = FocusPrefs.isOnboardingCompleted(this)
        if (!completed && audit.allMandatoryGranted) {
            FocusPrefs.setOnboardingCompleted(this, true)
            completed = true
        }
        onboardingCompletedState.value = completed
    }
}
