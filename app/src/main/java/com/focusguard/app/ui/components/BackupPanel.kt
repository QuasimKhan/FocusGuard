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


import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.text.DateFormat
import java.util.Date

@Composable
fun BackupPanel(state: FocusState, welcome: Boolean = false, restored: () -> Unit = {}) {
    val repo = LocalContext.current.repo
    val backup = repo.backup
    val status by backup.status.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<Uri?>(null) }
    var reading by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Snapshot?>(null) }
    var reviewed by remember { mutableStateOf<SettingsData?>(null) }
    var review by remember { mutableStateOf<ManagementReview?>(null) }
    var busy by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun choose(uri: Uri?, restore: Boolean) {
        review?.cancel()
        review = null
        selected = uri
        reading = restore
        preview = null
        issue = ""
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(state.accessVersion) {
        onPauseOrDispose { if (review != null) choose(null,false) }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { choose(it,false) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { choose(it,true) }
    fun runBackup(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        issue = ""
        scope.launch {
            try { action() }
            catch (e: Exception) {
                if (e is CancellationException) throw e
                issue = if (reading && selected != null) "Unable to restore. Check the passphrase, file and active locks."
                    else "Couldn’t save. Check the folder and free space."
            } finally { busy = false }
        }
    }
    Heading("Backup & restore","Android may restore your profile, rules and history from system backup. For offline recovery choose a folder in Documents. Encrypted files remain visible after uninstall. Keep the passphrase separately. Lost passphrases cannot be recovered. Delete copies in Files.")
    if (!welcome) {
        if (status.saved > 0) Note("Last verified · " + DateFormat.getDateTimeInstance().format(Date(status.saved)))
        if (status.message.isNotEmpty()) Note(status.message)
        Choices {
            OutlinedButton({ folder.launch(null) },enabled = !busy) {
                Text(if (status.enabled) "Change folder" else "Set up local backup")
            }
            if (status.enabled) {
                OutlinedButton({ runBackup { backup.export() } },enabled = !busy) { Text("Save now") }
                var confirmStop by rememberSaveable { mutableStateOf(false) }
                TextButton({ confirmStop = true },enabled = !busy) { Text("Stop automatic saves") }
                if (confirmStop) ConfirmAction("Stop automatic saves?","Existing backup files will remain in your folder.",
                    "Stop saving",{ confirmStop = false },true) { runBackup { backup.disable() } }
            }
        }
    }
    OutlinedButton({ file.launch(arrayOf("*/*")) },Modifier.fillMaxWidth(),
        enabled = !busy && !state.locked(repo.now()) && state.runtime.session == null) { Text("Restore from Local Backup") }
    if (selected == null && issue.isNotEmpty()) Note(issue)
    selected?.let { uri ->
        Sheet(if (reading) "Restore backup" else "Protect your backup",{ if (!busy) choose(null,false) }) {
            val snapshot = preview
            if (snapshot != null) {
                Note(DateFormat.getDateTimeInstance().format(Date(snapshot.savedAt)))
                fun amount(n: Int, label: String) = "$n $label" + if (n == 1) "" else "s"
                Text(listOf(amount(snapshot.settings.modes.size,"app rule"),
                    amount(snapshot.settings.windows.size,"schedule"),amount(snapshot.days.size,"day")).joinToString(" · "))
                Text("Replace your current profile, rules, planner and history with this copy? Permissions stay on this device.")
                Button({ runBackup {
                    repo.restore(snapshot,requireNotNull(reviewed),review)
                    choose(null,false)
                    restored()
                } },enabled = !busy) { Text("Replace and restore") }
            } else {
                var pass by remember { mutableStateOf("") }
                var repeat by remember { mutableStateOf("") }
                if (!reading) Note("Keep at least 12 characters somewhere safe. Files survive uninstall. Without your passphrase, they can’t be restored.")
                @Composable fun password(label: String, value: String, edit: (String) -> Unit) {
                    OutlinedTextField(value,edit,Modifier.fillMaxWidth(),label = { Text(label) },singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                }
                password("Recovery passphrase",pass) { pass = it }
                if (!reading) password("Repeat passphrase",repeat) { repeat = it }
                Button({ runBackup {
                    val chars = pass.toCharArray()
                    pass = ""
                    repeat = ""
                    try {
                        if (reading) {
                            reviewed = state.settings
                            val ticket = repo.review(state)
                            review = ticket
                            val loaded = backup.read(uri,chars)
                            if (ticket === review) preview = loaded
                        } else {
                            backup.enable(uri,chars)
                            choose(null,false)
                        }
                    } finally { chars.fill(0.toChar()) }
                } },enabled = !busy && if (reading) pass.isNotEmpty() else pass.length >= 12 && pass == repeat) {
                    Text(if (reading) "Preview" else "Enable automatic backup")
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (issue.isNotEmpty()) Note(issue)
            TextButton({ choose(null,false) },enabled = !busy) { Text("Cancel") }
        }
    }
}
