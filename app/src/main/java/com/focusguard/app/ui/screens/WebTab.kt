package com.focusguard.app

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
fun ConnectFilters(state: FocusState) {
    val context = LocalContext.current
    when {
        !state.settings.master -> Note("Turn on protection in Settings.")
        state.runtime.banking != null -> Note("Paused for banking and travel")
        else -> OutlinedButton({
            if (!SystemGuardIntents.openAccessibilitySettings(context))
                context.repo.error.value = "Open Accessibility in Android Settings."
        }) { Text("Connect Accessibility") }
    }
}

@Composable
fun WebTab(state: FocusState, audit: PermissionAudit) {
    val context = LocalContext.current
    val repo = context.repo
    val config = state.settings
    val locked = state.protectingAccess(liveNow())
    var pending by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf("") }
    var awaitingConsent by rememberSaveable { mutableStateOf(false) }
    fun enableShield() {
        if (config.web) GuardRuntime.refresh(context)
        else repo.settings { it.copy(web = true) }
    }
    val authorize = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (awaitingConsent && config.master)
            VpnConsentGate.onAuthorizationResult(it.resultCode,Activity.RESULT_OK,::enableShield)
        awaitingConsent = false
    }
    fun connect() {
        runCatching {
            val consent = VpnService.prepare(context)
            if (consent == null) enableShield()
            else {
                awaitingConsent = true
                authorize.launch(consent)
            }
        }.onFailure {
            awaitingConsent = false
            repo.error.value = "Open VPN settings to check access."
        }
    }
    Panel("Browser protection","Accessibility checks the visible address in supported browsers, including private tabs when the address is available. It cannot check a hidden address. Your custom rules work independently of the adult list.") {
        Toggle("Block adult sites",config.browserAdult,!locked || !config.browserAdult) { on ->
            if (on) repo.settings { it.copy(browserAdult = true) } else pending = "browser"
        }
        when {
            !config.inspectBrowsers -> Note("Add a domain or turn on the adult list.")
            !config.master || !audit.connected || state.runtime.banking != null -> ConnectFilters(state)
            config.browserAdult && !audit.listReady -> {
                StatusLabel("Waiting for the website list",false)
                TextButton({ GuardRuntime.refresh(context) }) { Text("Retry") }
            }
            else -> StatusLabel(if (config.browserAdult) "Adult list and custom rules · no VPN needed"
                else "Custom rules only · no VPN needed",true)
        }
        if (locked) Note("Finish active locks to weaken a rule.")
    }
    Spacer(Modifier.height(Space.gap))
    Panel("DNS shield","An optional local VPN checks DNS requests against the adult list and custom domains. Allowed lookups can go to Cloudflare, your network or Quad9. Only one VPN can run at a time. Encrypted DNS may bypass this check.") {
        Toggle("Filter adult sites with VPN",config.web,!awaitingConsent && config.master && (!locked || !config.web)) { enabled ->
            pending = if (enabled) "start" else "stop"
        }
        StatusLabel(when {
            !config.master -> "Protection paused"
            !config.web && (audit.loading || audit.tunnel) -> "Disconnecting…"
            !config.web -> "VPN off"
            audit.tunnel -> "VPN connected"
            audit.loading -> "Connecting…"
            !audit.vpn -> "VPN permission needed"
            else -> "VPN disconnected"
        },config.master && config.web && audit.tunnel)
        if (config.web && !audit.tunnel && !audit.loading && config.master)
            OutlinedButton({ connect() },enabled = !awaitingConsent) { Text("Reconnect VPN") }
    }
    Spacer(Modifier.height(Space.gap))
    Panel("Custom domains","Add example.org to include its subdomains, or use a pattern like *.example.org. Custom rules work in supported browsers with Accessibility and through the optional DNS shield.") {
        var entry by rememberSaveable { mutableStateOf("") }
        Field("Domain",entry,253) { entry = it }
        val domain = remember(entry) { DomainBlocklist.normalize(entry) }
        val valid = DomainBlocklist.validRule(domain)
        when {
            entry.isNotBlank() && !valid -> Note("Enter a valid domain.")
            domain in config.domains -> Note("Already in your list")
        }
        Button({ repo.settings { it.copy(domains = it.domains + domain) }; entry = "" },
            enabled = valid && domain !in config.domains) { Text("Add domain") }
        remember(config.domains) { config.domains.sorted() }.forEach { name ->
            key(name) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name,Modifier.weight(1f))
                    TextButton({ removing = name },enabled = !locked) { Text("Remove") }
                }
            }
        }
    }
    val dismiss: () -> Unit = { pending = "" }
    when (pending) {
        "start" -> ConfirmAction("Connect DNS shield?","This replaces any active VPN. Allowed domain lookups may go to Cloudflare, your network or Quad9.",
            "Continue",dismiss,confirm = ::connect)
        "stop" -> ConfirmAction("Disconnect VPN?","DNS filtering will stop. Browser protection keeps its own settings.",
            "Disconnect",dismiss) { repo.settings { it.copy(web = false) } }
        "browser" -> ConfirmAction("Turn off the browser list?","Custom domains and DNS shield settings stay unchanged.",
            "Turn off",dismiss) { repo.settings { it.copy(browserAdult = false) } }
    }
    val name = removing
    if (name.isNotEmpty()) ConfirmAction("Remove domain?","Remove $name from your custom rules?","Remove",
        { removing = "" },true) { repo.settings { it.copy(domains = it.domains - name) } }
}
