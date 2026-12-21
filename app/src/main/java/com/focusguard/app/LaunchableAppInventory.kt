package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class AppEntry(
    val label: String,
    val packageName: String,
    val generation: Long = 0
)

/** Load only while a visible list or picker needs app labels. */
@Composable
internal fun rememberAppInventory(): List<AppEntry>? {
    val app = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var entries by remember(app) { mutableStateOf<List<AppEntry>?>(null) }
    LaunchedEffect(app, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            LaunchableAppInventory.generation.collectLatest {
                entries = try {
                    withContext(Dispatchers.IO) {
                        ProtectedApps.refresh(app)
                        LaunchableAppInventory.load(app).filterNot { ProtectedApps.contains(it.packageName) }
                    }
                } catch (_: RuntimeException) {
                    currentCoroutineContext().ensureActive()
                    app.repo.error.value = "Couldn’t load apps. Reopen this list to try again."
                    emptyList()
                }
            }
        }
    }
    return entries
}

object LaunchableAppInventory {
    private val loader = Mutex()
    internal val generation = MutableStateFlow(0L)
    @Volatile private var inventory: List<AppEntry>? = null

    // Never wait for a PackageManager query from the main-thread broadcast receiver.
    @Synchronized fun invalidate() {
        inventory = null
        generation.value++
        AppIconBitmapCache.clear()
    }

    fun cachedApps(): List<AppEntry>? = inventory

    suspend fun load(context: Context): List<AppEntry> {
        inventory?.let { return it }
        return withContext(Dispatchers.IO) {
            loader.withLock {
                inventory?.let { return@withLock it }
                val version = generation.value
                val app = context.applicationContext
                val manager = app.packageManager
                val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val seen = hashSetOf(app.packageName)
                val job = currentCoroutineContext()
                val apps = manager.queryIntentActivities(launch, PackageManager.MATCH_ALL)
                    .mapNotNull { info ->
                        job.ensureActive()
                        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                        if (!seen.add(pkg)) return@mapNotNull null
                        val label = runCatching { info.loadLabel(manager).toString() }.getOrDefault(pkg)
                        AppEntry(label, pkg, version)
                    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, AppEntry::label))
                synchronized(this@LaunchableAppInventory) {
                    if (version == generation.value) inventory = apps
                }
                apps
            }
        }
    }
}

/** Small bitmap cache so lazy app rows do icon work only when they enter the viewport. */
object AppIconBitmapCache {
    private val bitmaps = object : LruCache<String, Bitmap>(2 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun clear() = bitmaps.evictAll()
    fun cached(packageName: String): Bitmap? = bitmaps.get(packageName)

    suspend fun load(context: Context, packageName: String): Bitmap? {
        cached(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            val version = LaunchableAppInventory.generation.value
            cached(packageName) ?: runCatching {
                context.applicationContext.packageManager
                    .getApplicationIcon(packageName)
                    .toBitmap(width = 96, height = 96)
                    .also { icon ->
                        synchronized(LaunchableAppInventory) {
                            if (version == LaunchableAppInventory.generation.value) bitmaps.put(packageName, icon)
                        }
                    }
            }.getOrNull()
        }
    }
}
