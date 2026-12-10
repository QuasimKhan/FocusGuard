package com.focusguard.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WebsitesAndDnsTab(
    vpnActive: Boolean,
    vpnTunnelRunning: Boolean,
    masterActive: Boolean,
    isLocked: Boolean,
    staticDomainCount: Int,
    onToggleVpn: (Boolean) -> Unit,
    onShowHelp: (AssistantTopic) -> Unit
) {
    val context = LocalContext.current
    var domainInput by remember { mutableStateOf("") }
    var customDomains by remember {
        mutableStateOf(FocusPrefs.getCustomBlockedDomains(context).sorted())
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SectionPanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(
                        text = "Website & Adult Blocker",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = TextPrimary
                    )
                    Text(
                        text = "$staticDomainCount adult sites blocked + smart mirror guard",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                AssistantTipButton(
                    contentDesc = "Help with Website Blocker",
                    onClick = { onShowHelp(AssistantTopic.WEB_BLOCKER) }
                )
                Spacer(modifier = Modifier.width(4.dp))
                Switch(
                    checked = vpnActive,
                    enabled = !isLocked || !vpnActive,
                    onCheckedChange = onToggleVpn
                )
            }
            if (vpnActive && !vpnTunnelRunning) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (masterActive) {
                                "Website filter is configured but not running. Tap Restart to resume."
                            } else {
                                "Website filter is paused with the main protection switch. Your setting is saved."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (masterActive) {
                            TextButton(onClick = { onToggleVpn(true) }) {
                                Text("Restart")
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { SystemGuardIntents.openVpnSettings(context) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Open Phone VPN Settings", fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackDomainEntry = maxWidth < 390.dp || LocalDensity.current.fontScale > 1.25f
            val addDomain = {
                FocusPrefs.addBlockedDomain(context, domainInput)
                customDomains = FocusPrefs.getCustomBlockedDomains(context).sorted()
                domainInput = ""
            }
            if (stackDomainEntry) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = domainInput,
                        onValueChange = { domainInput = it },
                        label = { Text("Block website or *keyword*") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = addDomain,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Block Website") }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = domainInput,
                        onValueChange = { domainInput = it },
                        label = { Text("Block website or *keyword*") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = addDomain,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 52.dp)
                    ) { Text("Block") }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (customDomains.isEmpty()) {
                item(key = "empty-domains") {
                    Text(
                        text = "No custom websites added yet. Examples: youtube.com or *shorts*",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(customDomains, key = { it }) { domain ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            domain,
                            fontSize = 14.sp,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isLocked) {
                            TextButton(
                                onClick = {
                                    FocusPrefs.removeBlockedDomain(context, domain)
                                    customDomains = FocusPrefs.getCustomBlockedDomains(context).sorted()
                                }
                            ) { Text("Remove", fontSize = 12.sp) }
                        } else {
                            Text("Locked", fontSize = 11.sp, color = TextMuted)
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = HairlineBorder)
                }
            }
        }
    }
}
