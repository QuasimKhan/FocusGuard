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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter


import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle

class MainActivity : ComponentActivity() {
    private var link by mutableStateOf<Route?>(null)
    private var audit by mutableStateOf(PermissionAudit(adminKnown = false))
    private var mandatoryUpdate by mutableStateOf<ReleaseUpdate?>(null)
    private val installedVersion by lazy { UpdateChecker.getInstalledVersion(applicationContext) }
    private val invalidate = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            LaunchableAppInventory.invalidate()
            repo.scope.launch { repo.refreshEligibility() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        link = Route.resolve(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            link = Route.resolve(intent)
            // Package changes may have occurred with no activity registered.
            LaunchableAppInventory.invalidate()
        }
        mandatoryUpdate = UpdateChecker.getPendingUpdate(applicationContext, installedVersion)
        lifecycleScope.launch(Dispatchers.IO) { FocusNotifier.initializeChannels(applicationContext) }
        ContextCompat.registerReceiver(this,invalidate,IntentFilter().apply {
            listOf(Intent.ACTION_PACKAGE_ADDED,Intent.ACTION_PACKAGE_CHANGED,Intent.ACTION_PACKAGE_REMOVED)
                .forEach { addAction(it) }
            addDataScheme("package")
        },ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this,invalidate,IntentFilter(Intent.ACTION_LOCALE_CHANGED).apply {
            addAction(android.telecom.TelecomManager.ACTION_DEFAULT_DIALER_CHANGED)
            addAction(android.provider.Telephony.Sms.Intents.ACTION_DEFAULT_SMS_PACKAGE_CHANGED)
        },
            ContextCompat.RECEIVER_NOT_EXPORTED)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch(Dispatchers.IO) {
                    runCatching { ScheduleCoordinator.check(applicationContext) }
                    repo.state.map { it?.runtime?.hasDeadlines == true }.distinctUntilChanged()
                        .collectLatest { timed ->
                            if (timed) while (isActive) {
                                delay(1000)
                                runCatching { repo.reconcile() }
                            }
                        }
                }
                repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    launch { repo.refreshEligibility() }
                    launch(Dispatchers.IO) {
                        val cached = UpdateChecker.getPendingUpdate(applicationContext, installedVersion)
                        mandatoryUpdate = cached
                        val result = UpdateChecker.checkForUpdate(applicationContext, force = false, installedVersion = installedVersion)
                        when (result) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                mandatoryUpdate = result.update
                                FocusNotifier.update(applicationContext, result.update.latestTag)
                            }
                            is UpdateCheckResult.UpToDate -> mandatoryUpdate = null
                            is UpdateCheckResult.Error -> Unit
                        }
                    }
                    while (isActive) {
                        val previous = audit
                        audit = withContext(Dispatchers.IO) { PermissionAudit.read(applicationContext) }
                        if (previous.usage != audit.usage || previous.display != audit.display)
                            GuardRuntime.refresh(applicationContext)
                        val settling = previous != audit || audit.loading || audit.connected != audit.accessibility
                        delay(if (settling || !audit.rulesReady) 1500L else 5000L)
                    }
                }
            }
        }
        setContent {
            FocusGuardTheme {
                val state by repo.state.collectAsStateWithLifecycle()
                val error by repo.error.collectAsStateWithLifecycle()
                val messages = remember { SnackbarHostState() }
                var route by rememberSaveable { mutableStateOf(Route.HOME) }
                LaunchedEffect(link) { link?.let { route = it; link = null } }
                LaunchedEffect(error) {
                    if (error != null && state != null) {
                        messages.showSnackbar(error!!)
                        repo.error.value = null
                    }
                }
                val value = state
                val blockingUpdate = mandatoryUpdate
                Surface(Modifier.fillMaxSize(),color = colors.background) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),contentAlignment = Alignment.TopCenter) {
                            when {
                                value == null && error != null -> Button({ repo.initialize() }) { Text("$error Retry") }
                                value == null -> CircularProgressIndicator()
                                !value.runtime.ready -> Setup(value,audit)
                                else -> Dashboard(value,audit,route) { route = it }
                            }
                            SnackbarHost(messages, Modifier.align(Alignment.BottomCenter))
                        }
                        if (blockingUpdate != null) {
                            ForceUpdateOverlay(
                                update = blockingUpdate,
                                currentVersion = installedVersion
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(invalidate)
        super.onDestroy()
    }
}

@Composable
private fun Dashboard(state: FocusState, audit: PermissionAudit, route: Route, go: (Route) -> Unit) {
    val context = LocalContext.current
    val holder = rememberSaveableStateHolder()
    BackHandler(enabled = route != Route.HOME) { go(Route.HOME) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val result = UpdateChecker.checkForUpdate(context)
            if (result is UpdateCheckResult.UpdateAvailable) FocusNotifier.update(context,result.update.latestTag)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp || (maxWidth > 480.dp && maxHeight < 360.dp)
        val pages = listOf(Route.HOME,Route.APPS,Route.TIMER,Route.STATS,Route.HEALTH)
        val bar: @Composable () -> Unit = {
            Surface(color = colors.surface) {
                if (wide) Column(Modifier.width(130.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(8.dp)) {
                    pages.forEach { NavItem(it.page,it.page == route.page) { go(it) } }
                } else {
                    val compact = maxWidth.value / LocalDensity.current.fontScale < 370f || maxHeight < 380.dp
                    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                        pages.forEach {
                            NavItem(it.page,it.page == route.page,Modifier.weight(1f),compact) { go(it) }
                        }
                    }
                }
            }
        }
        Row {
            if (wide) bar()
            Column {
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment = Alignment.TopCenter) {
                    AnimatedContent(route.page,Modifier.widthIn(max = 760.dp).fillMaxSize(),
                        transitionSpec = { (fadeIn(tween(180)) + slideInVertically { it/32 }) togetherWith fadeOut(tween(100)) },
                        label = "Page") { page ->
                        holder.SaveableStateProvider(page.name) {
                            when (page) {
                                Destination.FOCUS -> FocusDashboard(state,audit,go)
                                Destination.BLOCK -> AppsTab(state,audit,route)
                                Destination.STUDY -> StudyModeTab(state,route,audit)
                                Destination.INSIGHTS -> InsightsTab(state,audit)
                                Destination.SETTINGS -> ArmorTab(state,audit,route,go)
                            }
                        }
                    }
                }
                if (!wide) bar()
            }
        }
    }
}

@Composable
private fun NavItem(page: Destination, active: Boolean, modifier: Modifier = Modifier, compact: Boolean = false, go: () -> Unit) {
    val progress by animateFloatAsState(if (active) 1f else 0f,spring(dampingRatio = 0.78f),label = "Tab")
    val tone = if (active) colors.primary else colors.onSurfaceVariant
    Column(modifier.clickable(onClick = go).semantics { selected = active; contentDescription = page.label }
        .heightIn(min = 48.dp).padding(horizontal = 1.dp,vertical = if (compact) 10.dp else 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(50.dp).height(28.dp),contentAlignment = Alignment.Center) {
            Spacer(Modifier.fillMaxSize().graphicsLayer { scaleX = progress }.background(colors.primaryContainer,CircleShape))
            Canvas(Modifier.size(20.dp)) {
                val s = size.width
                val stroke = Stroke(s*.09f,cap = StrokeCap.Round)
                when (page) {
                    Destination.FOCUS -> { drawCircle(tone,s*.42f,style=stroke); drawCircle(tone,s*.14f) }
                    Destination.BLOCK -> { drawCircle(tone,s*.42f,style=stroke)
                        drawLine(tone,Offset(.2f*s,.2f*s),Offset(.8f*s,.8f*s),stroke.width) }
                    Destination.STUDY -> { drawCircle(tone,s*.42f,style=stroke)
                        drawLine(tone,center,Offset(.5f*s,.25f*s),stroke.width)
                        drawLine(tone,center,Offset(.7f*s,.6f*s),stroke.width) }
                    Destination.INSIGHTS -> listOf(.6f,.15f,.38f).forEachIndexed { i,h ->
                        val x = s*(.18f+.32f*i)
                        drawLine(tone,Offset(x,.85f*s),Offset(x,h*s),stroke.width*1.7f,StrokeCap.Round) }
                    Destination.SETTINGS -> listOf(.3f,.7f).forEachIndexed { i,h ->
                        drawLine(tone,Offset(.1f*s,h*s),Offset(.9f*s,h*s),stroke.width)
                        drawCircle(tone,.15f*s,Offset((if (i==0) .35f else .65f)*s,h*s)) }
                }
            }
        }
        if (!compact) Text(if (page == Destination.STUDY) "Study" else page.label,style = type.labelMedium,color = tone)
    }
}
