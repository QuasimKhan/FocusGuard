@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.*
import kotlinx.coroutines.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter


import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

@Composable
fun WebTab(state: FocusState, audit: PermissionAudit) {
    val context = LocalContext.current
    val repo = context.repo
    val config = state.settings
    val locked = state.locked(repo.now())
    val authorize = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        VpnConsentGate.onAuthorizationResult(it.resultCode,Activity.RESULT_OK) { repo.settings { s -> s.copy(web = true) } ; GuardRuntime.refresh(context) }
    }
    fun connect() {
        runCatching {
            val consent = VpnService.prepare(context)
            if (consent != null) authorize.launch(consent)
            else { repo.settings { it.copy(web = true) }; GuardRuntime.refresh(context) }
        }.onFailure { repo.error.value = "Open VPN settings to check access." }
    }
    Panel("DNS shield","Filters adult sites and your domains using a local VPN. DNS queries may use Cloudflare or Quad9. Another VPN, encrypted DNS or a hidden browser address may prevent filtering. Visible addresses are checked in supported browsers, including private tabs.") {
        Toggle("Filter adult sites",config.web,!locked || !config.web) { enabled ->
            if (enabled) connect() else repo.settings { it.copy(web = false) }
        }
        Note(when {
            !config.master -> "Protection paused"
            audit.tunnel -> "✓ DNS shield active"
            audit.loading -> "Starting shield"
            config.web && !audit.vpn -> "VPN access needed"
            config.web -> "Shield stopped"
            else -> "Shield off"
        })
        if (config.web && !audit.tunnel && !audit.loading && config.master)
            OutlinedButton({ connect() }) { Text("Reconnect") }
    }
    Spacer(Modifier.height(Space.gap))
    Panel("Custom domains","Add a host such as example.org or *.example.org. With the shield off, only visible addresses in supported browsers can be checked through Accessibility.") {
        var entry by rememberSaveable { mutableStateOf("") }
        Field("Domain",entry,253) { entry = it }
        val domain = DomainBlocklist.normalize(entry)
        val valid = DomainBlocklist.validRule(domain)
        if (entry.isNotBlank() && !valid) Note("Enter a valid domain.")
        Button({ repo.settings { it.copy(domains = it.domains + domain) }; entry = "" },
            enabled = valid && domain !in config.domains) { Text("Add domain") }
        config.domains.sorted().forEach { name ->
            key(name) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name,Modifier.weight(1f))
                    TextButton({ repo.settings { it.copy(domains = it.domains - name) } },enabled = !locked) { Text("Remove") }
                }
            }
        }
    }
}
