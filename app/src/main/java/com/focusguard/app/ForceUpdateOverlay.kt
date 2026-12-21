package com.focusguard.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import java.io.File

private sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val downloadId: Long, val progress: Float?) : UpdateDownloadState
    data class ReadyToInstall(val file: File) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

/**
 * Top-level, non-dismissible full-screen gate shown whenever a newer non-draft, non-prerelease
 * GitHub release APK has been detected. Absorbs all touches and blocks Back navigation.
 */
@Composable
fun ForceUpdateOverlay(
    update: ReleaseUpdate,
    currentVersion: String
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var downloadState by remember(update.latestTag) { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }

    // Block hardware and gesture Back presses unconditionally while overlay is visible.
    BackHandler(enabled = true) {}

    LaunchedEffect(downloadState) {
        val current = downloadState
        if (current !is UpdateDownloadState.Downloading) return@LaunchedEffect
        val dm = context.getSystemService(DownloadManager::class.java) ?: run {
            downloadState = UpdateDownloadState.Failed("Download manager unavailable.")
            return@LaunchedEffect
        }
        while (true) {
            val query = DownloadManager.Query().setFilterById(current.downloadId)
            val cursor = runCatching { dm.query(query) }.getOrNull()
            if (cursor == null) {
                downloadState = UpdateDownloadState.Failed("Could not track download status.")
                return@LaunchedEffect
            }
            cursor.use { c ->
                if (!c.moveToFirst()) {
                    downloadState = UpdateDownloadState.Failed("Download was canceled or removed.")
                    return@LaunchedEffect
                }
                val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val fileName = safeApkFileName(update.latestTag)
                        val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
                        if (file.exists() && file.length() > 0L) {
                            downloadState = UpdateDownloadState.ReadyToInstall(file)
                        } else {
                            downloadState = UpdateDownloadState.Failed("Downloaded APK could not be found.")
                        }
                        return@LaunchedEffect
                    }
                    DownloadManager.STATUS_FAILED -> {
                        downloadState = UpdateDownloadState.Failed("Download failed. Check your connection and retry.")
                        return@LaunchedEffect
                    }
                    else -> {
                        val soFar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val fraction = if (total > 0L) (soFar.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                        if (current.progress != fraction) {
                            downloadState = current.copy(progress = fraction)
                        }
                    }
                }
            }
            delay(400L)
        }
    }

    fun openInBrowser() {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            downloadState = UpdateDownloadState.Failed("No browser available to open the download link.")
        }
    }

    fun startUpdate() {
        val canInstallDirectly = runCatching { context.packageManager.canRequestPackageInstalls() }
            .getOrDefault(false)
        if (!canInstallDirectly) {
            // Fall back cleanly when REQUEST_INSTALL_PACKAGES is absent or disabled (e.g., store builds).
            openInBrowser()
            return
        }
        val dm = context.getSystemService(DownloadManager::class.java)
        if (dm == null) {
            openInBrowser()
            return
        }
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val fileName = safeApkFileName(update.latestTag)
        if (dir == null) {
            openInBrowser()
            return
        }
        runCatching { File(dir, fileName).takeIf(File::exists)?.delete() }
        val request = runCatching {
            DownloadManager.Request(Uri.parse(update.downloadUrl))
                .setTitle("FocusGuard ${update.latestTag}")
                .setDescription("Downloading required update from GitHub")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
        }.getOrElse {
            openInBrowser()
            return
        }
        val downloadId = runCatching { dm.enqueue(request) }.getOrNull()
        if (downloadId == null) {
            openInBrowser()
        } else {
            downloadState = UpdateDownloadState.Downloading(downloadId, progress = null)
        }
    }

    fun installApk(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(intent)
        }.onFailure {
            openInBrowser()
        }
    }

    // Absorb every touch so nothing underneath can be tapped or scrolled.
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        color = colors.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(Space.edge),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BrandMark(56.dp)
                Text(
                    text = "Update required",
                    style = type.headlineLarge,
                    textAlign = TextAlign.Center,
                    color = colors.onBackground
                )

                val currentLabel = "v${currentVersion.trimStart('v', 'V')}"
                val latestLabel = "v${update.latestTag.trimStart('v', 'V')}"
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.primaryContainer,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "$currentLabel  →  $latestLabel",
                        style = type.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Text(
                    text = "A new version of FocusGuard is available on GitHub. Update now to continue using the app.",
                    style = type.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 96.dp, max = 280.dp),
                    shape = Space.shape,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "What's new in $latestLabel",
                            style = type.titleMedium,
                            color = colors.primary
                        )
                        Text(
                            text = update.releaseNotes,
                            style = type.bodyMedium,
                            color = colors.onSurface
                        )
                    }
                }

                when (val s = downloadState) {
                    is UpdateDownloadState.Idle -> {
                        Button(
                            onClick = ::startUpdate,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        ) {
                            Text("Download & Update from GitHub", fontWeight = FontWeight.Bold)
                        }
                    }

                    is UpdateDownloadState.Downloading -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val pct = s.progress?.let { "${(it * 100).toInt()}%" } ?: "Downloading…"
                            Text(
                                text = "Downloading update · $pct",
                                style = type.labelLarge,
                                color = colors.primary
                            )
                            if (s.progress != null) {
                                LinearProgressIndicator(
                                    progress = { s.progress },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                                )
                            }
                            OutlinedButton(
                                onClick = ::openInBrowser,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                            ) { Text("Open download in browser") }
                        }
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        Button(
                            onClick = { installApk(s.file) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        ) {
                            Text("Install Update", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = ::openInBrowser,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) { Text("Open in browser instead") }
                    }

                    is UpdateDownloadState.Failed -> {
                        Text(
                            text = s.message,
                            style = type.bodySmall,
                            color = colors.error,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = ::startUpdate,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        ) {
                            Text("Retry Download", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = ::openInBrowser,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        ) { Text("Download in browser") }
                    }
                }
            }
        }
    }
}

private fun safeApkFileName(tag: String): String {
    val clean = tag.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    return "FocusGuard-$clean.apk"
}
