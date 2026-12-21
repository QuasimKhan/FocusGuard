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


import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.lifecycle.*
import androidx.savedstate.*
import java.time.ZoneId

private class OverlayLife : SavedStateRegistryOwner {
    private val controller = SavedStateRegistryController.create(this)
    override val lifecycle = LifecycleRegistry(this)
    override val savedStateRegistry get() = controller.savedStateRegistry
    init {
        controller.performAttach()
        controller.performRestore(null)
        lifecycle.currentState = Lifecycle.State.RESUMED
    }
}

internal const val BREATH_MS = 15000L
internal const val PASS_MS = 300000L

/** All references to a service and its window stay on the main thread. */
class InterventionOverlayController {
    var target: String? = null
        private set
    var domain: String? = null
        private set
    private var host: Context? = null
    private var owner: OverlayLife? = null
    private var view: ComposeView? = null
    private var frame: Rect? = null
    private var reason: LockDecision? = null
    private var encounter = ""
    private var started = 0L
    private var retryAt = 0L

    fun removeFor(service: Context) {
        if (host === service) remove()
    }

    fun remove() {
        val window = host?.getSystemService(WindowManager::class.java)
        view?.let {
            runCatching { window?.removeViewImmediate(it) }.onFailure { _ -> it.visibility = android.view.View.GONE }
            it.disposeComposition()
        }
        owner?.lifecycle?.currentState = Lifecycle.State.DESTROYED
        owner = null
        view = null
        host = null
        target = null
        domain = null
        frame = null
        reason = null
    }

    // Window bounds are measured from physical left, including on RTL devices.
    @android.annotation.SuppressLint("RtlHardcoded")
    fun show(service: Context, pkg: String, decision: LockDecision, bounds: Rect?, site: String?, visit: Long) {
        if (bounds?.isEmpty == true || ProtectedApps.contains(pkg) || decision.action == LockAction.ALLOW) return remove()
        val token = "$pkg/$visit/${decision.action}/${site.orEmpty()}"
        if (view?.isAttachedToWindow == true && host === service && encounter == token &&
            frame == bounds && reason == decision) return
        val now = SystemClock.elapsedRealtime()
        if (now < retryAt) return
        val fresh = encounter != token || target == null
        remove()
        if (fresh) started = now
        val life = OverlayLife()
        owner = life
        host = service
        frame = bounds?.let(::Rect)
        target = pkg
        domain = site
        encounter = token
        reason = decision
        val paused = decision.action == LockAction.PAUSE && site == null
        val access = service is AccessibilityService
        val params = LayoutParams(bounds?.width() ?: LayoutParams.MATCH_PARENT, bounds?.height() ?: LayoutParams.MATCH_PARENT,
            if (access) LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                if (bounds != null) flags = flags or LayoutParams.FLAG_LAYOUT_IN_SCREEN
                x = bounds?.left ?: 0
                y = bounds?.top ?: 0
                title = "FocusGuard"
            }
        try {
            val screen = ComposeView(service)
            view = screen
            screen.setViewTreeLifecycleOwner(life)
            screen.setViewTreeSavedStateRegistryOwner(life)
            screen.setContent {
                FocusGuardTheme {
                    var label by remember(pkg) { mutableStateOf(pkg) }
                    LaunchedEffect(pkg) {
                        label = withContext(Dispatchers.IO) {
                            runCatching { service.packageManager.getApplicationLabel(
                                service.packageManager.getApplicationInfo(pkg,0)).toString() }.getOrDefault(pkg)
                        }
                    }
                    var left by remember { mutableLongStateOf(BREATH_MS) }
                    if (paused) LaunchedEffect(started) {
                        do {
                            left = (BREATH_MS - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(0)
                            if (left > 0) delay(minOf(left,1000))
                        } while (left > 0)
                    }
                    Surface(Modifier.fillMaxSize(),color = colors.background) {
                        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),contentAlignment = Alignment.Center) {
                            Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(Space.edge),horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = stack) {
                                val mode = when {
                                    paused -> "Mindful pause"
                                    site != null -> "Web shield"
                                    decision.reason == LockReason.DAILY_AUTO_LOCK -> "Study hours"
                                    else -> "App rule"
                                }
                                Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    BrandMark(32.dp)
                                    Text("FocusGuard",style = type.titleMedium)
                                }
                                if (paused) {
                                    Ring(1f-left.toFloat()/BREATH_MS,"Pause remaining",left > 0) {
                                        Text("${(left+999)/1000}",style = type.headlineLarge)
                                    }
                                } else {
                                    val tint = colors.primary
                                    Box(Modifier.widthIn(max = 156.dp).fillMaxWidth().aspectRatio(1f),contentAlignment = Alignment.Center) {
                                        Canvas(Modifier.fillMaxSize()) {
                                            val r = size.minDimension/2
                                            drawCircle(tint.copy(alpha = .055f),r)
                                            drawCircle(tint.copy(alpha = .14f),r*.8f,style = Stroke(1.dp.toPx()))
                                            drawCircle(tint.copy(alpha = .22f),r*.62f,style = Stroke(1.dp.toPx()))
                                            drawCircle(tint,r*.045f,Offset(center.x + r*.64f,center.y-r*.48f))
                                            drawCircle(tint,r*.035f,Offset(center.x - r*.64f,center.y+r*.48f))
                                        }
                                        var icon by remember(pkg) { mutableStateOf(AppIconBitmapCache.cached(pkg)) }
                                        LaunchedEffect(pkg) { icon = AppIconBitmapCache.load(service,pkg) }
                                        val bitmap = icon
                                        if (bitmap == null) BrandMark(62.dp)
                                        else Image(bitmap.asImageBitmap(),null,Modifier.fillMaxWidth(.43f).aspectRatio(1f))
                                    }
                                }
                                Text(when {
                                    paused && left == 0L -> "Choose your next step"
                                    paused -> "Take a breath"
                                    site != null -> "Website blocked"
                                    else -> "Time to refocus"
                                },style = type.headlineLarge,textAlign = TextAlign.Center)
                                Surface(Modifier.fillMaxWidth(),color = colors.surface,shape = Space.shape,
                                    border = BorderStroke(1.dp,colors.outlineVariant)) {
                                    Column(Modifier.padding(16.dp),horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(mode,style = type.labelLarge,color = colors.primary)
                                        Text(site ?: label,style = type.titleLarge,textAlign = TextAlign.Center)
                                        val until = decision.endsAt?.atZone(ZoneId.systemDefault())
                                            ?.format(DateTimeFormatter.ofPattern("EEE, HH:mm"))
                                        val detail = when {
                                            paused && left == 0L -> "A five-minute pass is available."
                                            paused -> "Breathe in as the ring grows. Breathe out as it shrinks."
                                            site != null -> "This address matches a blocked domain."
                                            until != null -> "Study hours end $until."
                                            else -> "This app is on your block list."
                                        }
                                        Text(detail,style = type.bodyMedium,color = colors.onSurfaceVariant,textAlign = TextAlign.Center)
                                    }
                                }
                                Button({
                                    runCatching {
                                        if (service !is AccessibilityService || !service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
                                            service.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                },Modifier.fillMaxWidth()) { Text("Go home") }
                                if (site != null && service is AccessibilityService) OutlinedButton({
                                    runCatching { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }
                                }) { Text("Previous page") }
                                if (paused) OutlinedButton({
                                    val state = service.repo.state.value ?: return@OutlinedButton
                                    val clock = service.repo.now()
                                    if (encounter == token && GuardRuntime.foreground == pkg && clock.elapsed >= started + BREATH_MS &&
                                        GuardRuntime.decision(pkg,state,clock).action == LockAction.PAUSE) {
                                        GuardRuntime.passes[pkg] = clock.elapsed + PASS_MS
                                        remove()
                                        GuardRuntime.hybrid?.wake()
                                    }
                                },modifier = Modifier.fillMaxWidth(),enabled = left == 0L) { Text("Continue for 5 minutes",textAlign = TextAlign.Center) }
                                TextButton({ runCatching { service.startActivity(Route.TIMER.intent(service)) } }) { Text("Open Study Mode") }
                            }
                        }
                    }
                }
            }
            service.getSystemService(WindowManager::class.java).addView(screen,params)
        } catch (_: RuntimeException) {
            remove()
            retryAt = now + 2000
            GuardRuntime.problem.value = "Couldn’t show the block screen. Check display permission."
            return
        }
        if (fresh) {
            // Store only an app identifier. A browser address never enters history or notifications.
            service.repo.update { state,time ->
                state.record(time.local.toLocalDate()) { it.attempt(pkg) }
            }
            val tone = service.repo.state.value?.settings?.profile?.coachingTone ?: return
            service.repo.scope.launch {
                val label = runCatching { service.packageManager.getApplicationLabel(
                    service.packageManager.getApplicationInfo(pkg,0)).toString() }.getOrDefault(pkg)
                FocusNotifier.blocked(service,pkg,label,tone,decision.reason)
            }
        }
    }
}
