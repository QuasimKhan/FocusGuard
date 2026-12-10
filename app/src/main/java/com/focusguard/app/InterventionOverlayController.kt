package com.focusguard.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.Duration
import java.time.Instant
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Manages the full-screen focus intervention overlay and themed anti-tamper protection notice
 * on behalf of [FocusAccessibilityService].
 */
internal class InterventionOverlayController(
    private val service: AccessibilityService,
    private val mainHandler: Handler,
    private val lockDecisionProvider: (String) -> LockDecision,
    private val onReevaluateForeground: () -> Unit,
    private val onExitToHome: (String?) -> Unit,
    private val onTemporaryPassGranted: (String) -> Unit,
    private val onOpenFocusGuard: () -> Unit
) {
    var overlayTarget: String? = null
        private set
    var overlayDecision: LockDecision? = null
        private set

    private var overlayView: FrameLayout? = null
    private var overlayTitle: TextView? = null
    private var overlayTargetLabel: TextView? = null
    private var overlayReason: TextView? = null
    private var overlayRemaining: TextView? = null
    private var overlayProceed: Button? = null
    private var protectionNoticeView: FrameLayout? = null
    private var pauseEndsElapsedMs = 0L

    private val overlayTick = object : Runnable {
        override fun run() {
            mainHandler.removeCallbacks(this)
            if (overlayTarget == null) return

            onReevaluateForeground()
            val target = overlayTarget ?: return
            val decision = lockDecisionProvider(target)
            if (decision.action == LockAction.ALLOW) {
                removeInterventionOverlay()
                return
            }
            overlayDecision = decision
            if (overlayView?.isAttachedToWindow == true) updateOverlayText()

            if (overlayTarget != null) {
                mainHandler.removeCallbacks(this)
                mainHandler.postDelayed(this, 1000L)
            }
        }
    }

    fun showInterventionOverlay(
        pkg: String,
        decision: LockDecision,
        forceRebuild: Boolean = false
    ) {
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val currentView = overlayView
        if (!forceRebuild &&
            currentView != null &&
            currentView.isAttachedToWindow &&
            overlayTarget == pkg
        ) {
            val previousAction = overlayDecision?.action
            overlayDecision = decision
            when {
                decision.action != LockAction.PAUSE -> pauseEndsElapsedMs = 0L
                previousAction != LockAction.PAUSE -> pauseEndsElapsedMs = nowElapsedMs + 15_000L
            }
            updateOverlayText()
            return
        }

        val preservedPauseDeadline =
            if (overlayTarget == pkg &&
                overlayDecision?.action == LockAction.PAUSE &&
                decision.action == LockAction.PAUSE
            ) {
                pauseEndsElapsedMs
            } else {
                0L
            }

        mainHandler.removeCallbacks(overlayTick)
        detachInterventionOverlayView()
        overlayTarget = pkg
        overlayDecision = decision
        pauseEndsElapsedMs = if (decision.action == LockAction.PAUSE) {
            preservedPauseDeadline.takeIf { it > 0L } ?: (nowElapsedMs + 15_000L)
        } else {
            0L
        }

        val targetLabel = runCatching {
            service.packageManager
                .getApplicationLabel(service.packageManager.getApplicationInfo(pkg, 0))
                .toString()
        }.getOrDefault(pkg)

        val overlayBackgroundColor = service.getColor(R.color.focus_overlay_background)
        val overlaySurfaceColor = service.getColor(R.color.focus_overlay_surface)
        val overlaySurfaceVariantColor = service.getColor(R.color.focus_overlay_surface_variant)
        val overlayTextColor = service.getColor(R.color.focus_overlay_text)
        val overlayMutedColor = service.getColor(R.color.focus_overlay_muted)
        val overlayAccentColor = service.getColor(R.color.focus_overlay_accent)
        val overlayOnAccentColor = service.getColor(R.color.focus_overlay_on_accent)
        val overlayAccentContainerColor = service.getColor(R.color.focus_overlay_accent_container)
        val overlayOnAccentContainerColor = service.getColor(R.color.focus_overlay_on_accent_container)
        val overlayOutlineColor = service.getColor(R.color.focus_overlay_outline)
        val overlayTimerColor = service.getColor(R.color.focus_overlay_timer)

        val displayFrame = calculateDisplayFrame()
        val contentFrame = calculateOverlayFrame()
        val isLandscape = contentFrame.width > contentFrame.height
        val density = service.resources.displayMetrics.density
        val overlayWidthDp = (contentFrame.width / density).roundToInt()
        val overlayHeightDp = contentFrame.height / density
        val isShortLandscape = isLandscape && overlayHeightDp < 240f
        val brandSizeDp = when {
            isShortLandscape -> 28
            isLandscape -> 32
            else -> 44
        }

        val root = FrameLayout(service).apply {
            setBackgroundColor(overlayBackgroundColor)
            isClickable = true
            setOnTouchListener { _, _ -> true }
        }
        val scrollView = if (isLandscape) null else ScrollView(service).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val column = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val panel = LinearLayout(service).apply {
            orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            val panelPadding = when {
                isShortLandscape -> 8
                isLandscape -> 12
                else -> 20
            }
            setPadding(dp(panelPadding), dp(panelPadding), dp(panelPadding), dp(panelPadding))
            background = overlayRoundedBackground(overlaySurfaceColor, overlayOutlineColor, 20)
        }
        val brandRow = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val brandMark = ImageView(service).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = overlayRoundedBackground(overlayAccentContainerColor, overlayOutlineColor, 14)
            contentDescription = null
        }
        brandRow.addView(
            brandMark,
            LinearLayout.LayoutParams(dp(brandSizeDp), dp(brandSizeDp)).apply {
                marginEnd = dp(if (isLandscape) 8 else 10)
            }
        )
        val brandName = TextView(service).apply {
            text = "FocusGuard"
            textSize = if (isLandscape) 14f else 17f
            letterSpacing = 0.02f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(overlayAccentColor)
            gravity = Gravity.CENTER_VERTICAL
        }
        brandRow.addView(
            brandName,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(brandSizeDp))
        )

        val title = TextView(service).apply {
            textSize = when {
                isShortLandscape -> 18f
                isLandscape -> 21f
                else -> 26f
            }
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(overlayTextColor)
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        val target = TextView(service).apply {
            text = targetLabel
            contentDescription = targetLabel
            textSize = when {
                isShortLandscape -> 14f
                isLandscape -> 16f
                else -> 18f
            }
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(overlayOnAccentContainerColor)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            maxLines = if (isLandscape) 2 else 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, dp(2))
        }
        val targetCard = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val hPad = if (isLandscape) 8 else 12
            val vPad = if (isLandscape) 6 else 10
            setPadding(dp(hPad), dp(vPad), dp(hPad), dp(vPad))
            background = overlayRoundedBackground(overlaySurfaceVariantColor, overlayOutlineColor, 14)
        }
        val targetIcon = ImageView(service).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(3), dp(3), dp(3), dp(3))
            background = overlayRoundedBackground(overlaySurfaceColor, overlayOutlineColor, 12)
            contentDescription = "$targetLabel icon"
            val installedIcon = runCatching { service.packageManager.getApplicationIcon(pkg) }.getOrNull()
            setImageDrawable(installedIcon ?: service.getDrawable(R.drawable.ic_launcher_foreground))
        }
        val targetIconSizeDp = when {
            isShortLandscape -> 32
            isLandscape -> 36
            else -> 48
        }
        targetCard.addView(
            targetIcon,
            LinearLayout.LayoutParams(dp(targetIconSizeDp), dp(targetIconSizeDp)).apply {
                marginEnd = dp(if (isLandscape) 8 else 12)
            }
        )
        targetCard.addView(
            target,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        val reason = TextView(service).apply {
            textSize = when {
                isShortLandscape -> 12f
                isLandscape -> 13f
                else -> 15f
            }
            setTextColor(overlayTextColor)
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(if (isLandscape) 1 else 4), dp(4), dp(if (isLandscape) 1 else 4))
        }
        val remaining = TextView(service).apply {
            textSize = when {
                isShortLandscape -> 13f
                isLandscape -> 14f
                else -> 16f
            }
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(overlayTimerColor)
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(if (isLandscape) 1 else 6), dp(4), dp(if (isLandscape) 2 else 8))
        }
        val witty = TextView(service).apply {
            text = "Phone rakh de bhai, abhi focus ka time hai!"
            textSize = 13f
            setTextColor(overlayMutedColor)
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(16))
            if (isLandscape) visibility = View.GONE
        }

        val stackOverlayButtons =
            !isLandscape && (overlayWidthDp < 380 || service.resources.configuration.fontScale > 1.25f)
        val buttons = LinearLayout(service).apply {
            orientation = if (stackOverlayButtons) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val exit = Button(service).apply {
            text = if (isLandscape) "Exit" else "Exit to Home"
            contentDescription = "Exit to Home"
            minHeight = dp(if (isShortLandscape) 40 else if (isLandscape) 44 else 48)
            isSingleLine = false
            maxLines = 2
            gravity = Gravity.CENTER
            if (isLandscape) textSize = if (isShortLandscape) 11f else 12f
            setTextColor(overlayTextColor)
            backgroundTintList = ColorStateList.valueOf(overlaySurfaceVariantColor)
            setOnClickListener {
                val targetPkg = overlayTarget
                removeInterventionOverlay()
                onExitToHome(targetPkg)
            }
        }
        val proceed = Button(service).apply {
            text = if (isLandscape) "Open 5m" else "Open for 5 mins"
            contentDescription = "Open with a 5-minute pass"
            minHeight = dp(if (isShortLandscape) 40 else if (isLandscape) 44 else 48)
            isSingleLine = false
            maxLines = 2
            gravity = Gravity.CENTER
            if (isLandscape) textSize = if (isShortLandscape) 11f else 12f
            setTextColor(overlayOnAccentColor)
            backgroundTintList = ColorStateList.valueOf(overlayAccentColor)
            visibility = if (decision.action == LockAction.PAUSE) View.VISIBLE else View.GONE
            isEnabled = false
            setOnClickListener {
                val targetPackage = overlayTarget ?: return@setOnClickListener
                val currentAction = overlayDecision?.action ?: decision.action
                if (!InterventionOverlayRules.canProceed(
                        currentAction,
                        SystemClock.elapsedRealtime(),
                        pauseEndsElapsedMs
                    )
                ) {
                    return@setOnClickListener
                }
                removeInterventionOverlay()
                onTemporaryPassGranted(targetPackage)
            }
        }

        if (stackOverlayButtons) {
            buttons.addView(
                exit,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
            )
            buttons.addView(
                proceed,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        } else {
            buttons.addView(
                exit,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6)
                }
            )
            buttons.addView(
                proceed,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(6)
                }
            )
        }

        if (isLandscape) {
            val identityColumn = LinearLayout(service).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
            }
            identityColumn.addView(
                brandRow,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(if (isShortLandscape) 2 else 4) }
            )
            identityColumn.addView(
                title,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(if (isShortLandscape) 3 else 6) }
            )
            identityColumn.addView(
                targetCard,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            val detailsColumn = LinearLayout(service).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
            }
            detailsColumn.addView(
                reason,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(2) }
            )
            detailsColumn.addView(
                remaining,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(2) }
            )
            detailsColumn.addView(
                buttons,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            panel.addView(
                identityColumn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f)
            )
            panel.addView(
                detailsColumn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(if (isShortLandscape) 6 else 10)
                }
            )
        } else {
            panel.addView(
                brandRow,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            )
            panel.addView(
                title,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
            )
            panel.addView(
                targetCard,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            )
            panel.addView(
                reason,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(4) }
            )
            panel.addView(
                remaining,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            panel.addView(
                witty,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            panel.addView(
                buttons,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val panelWidthDp = if (isLandscape) {
            minOf(720, (overlayWidthDp - 32).coerceAtLeast(240))
        } else {
            (overlayWidthDp - 44).coerceIn(240, 520)
        }
        column.addView(
            panel,
            LinearLayout.LayoutParams(dp(panelWidthDp), LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        if (isLandscape) {
            root.addView(column, safeContentLayoutParams(displayFrame, contentFrame))
            root.setOnApplyWindowInsetsListener { _, insets ->
                updateOverlayContentBounds(column)
                insets
            }
        } else {
            val portraitScrollView = checkNotNull(scrollView)
            portraitScrollView.addView(
                column,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
            root.addView(portraitScrollView, safeContentLayoutParams(displayFrame, contentFrame))
            root.setOnApplyWindowInsetsListener { _, insets ->
                updateOverlayContentBounds(portraitScrollView)
                insets
            }
        }

        overlayTitle = title
        overlayTargetLabel = target
        overlayReason = reason
        overlayRemaining = remaining
        overlayProceed = proceed

        val window = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            displayFrame.width,
            displayFrame.height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setFitInsetsTypes(0)
                setFitInsetsSides(0)
                setFitInsetsIgnoringVisibility(true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        try {
            window.addView(root, params)
            overlayView = root
            if (decision.action == LockAction.BLOCK) {
                FocusNotifier.sendAppBlockAlert(service, pkg, decision.reason)
            }
            updateOverlayText()
            mainHandler.removeCallbacks(overlayTick)
            mainHandler.postDelayed(overlayTick, 1000L)
        } catch (_: WindowManager.BadTokenException) {
            removeInterventionOverlay()
        } catch (_: SecurityException) {
            removeInterventionOverlay()
        }
    }

    fun updateOverlayText() {
        val decision = overlayDecision ?: return
        val action = decision.action
        overlayTitle?.text = if (action == LockAction.PAUSE) "Take a quick breath" else "App paused for focus"
        overlayReason?.text = when (decision.reason) {
            LockReason.DAILY_AUTO_LOCK -> "Your Daily Study Hours are active right now."
            LockReason.GLOBAL_BLOCK -> "You blocked this app to protect your focus."
            LockReason.MINDFUL_PAUSE -> "Take a short pause before deciding to open this app."
            LockReason.NONE -> "FocusGuard is helping you stay on track."
        }
        overlayProceed?.visibility = if (action == LockAction.PAUSE) View.VISIBLE else View.GONE
        if (action == LockAction.PAUSE) {
            val seconds = InterventionOverlayRules.remainingPauseSeconds(
                SystemClock.elapsedRealtime(),
                pauseEndsElapsedMs
            )
            overlayRemaining?.text =
                if (seconds > 0) "Wait ${seconds}s before opening"
                else "Your 5-minute pass is ready."
            overlayProceed?.isEnabled = InterventionOverlayRules.canProceed(
                action,
                SystemClock.elapsedRealtime(),
                pauseEndsElapsedMs
            )
        } else if (decision.endsAt != null) {
            val seconds = Duration.between(Instant.now(), decision.endsAt).seconds.coerceAtLeast(0L)
            val minutes = (seconds + 59) / 60
            overlayRemaining?.text =
                if (minutes == 0L) "Study hours ending now"
                else "Available again in about ${minutes} min"
        } else {
            overlayRemaining?.text = "Change this rule inside FocusGuard when you are ready."
        }
    }

    fun removeInterventionOverlay() {
        mainHandler.removeCallbacks(overlayTick)
        detachInterventionOverlayView()
        overlayTarget = null
        overlayDecision = null
        pauseEndsElapsedMs = 0L
    }

    private fun detachInterventionOverlayView() {
        val view = overlayView
        overlayView = null
        if (view != null) {
            runCatching {
                (service.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view)
            }
        }
        clearOverlayReferences()
    }

    private fun clearOverlayReferences() {
        overlayTitle = null
        overlayTargetLabel = null
        overlayReason = null
        overlayRemaining = null
        overlayProceed = null
    }

    fun showProtectionNotice(
        type: TamperProtectionType,
        isHardLocked: Boolean
    ) {
        removeProtectionNotice()
        val surfaceColor = service.getColor(R.color.focus_overlay_surface)
        val surfaceVariantColor = service.getColor(R.color.focus_overlay_surface_variant)
        val outlineColor = service.getColor(R.color.focus_overlay_outline)
        val textColor = service.getColor(R.color.focus_overlay_text)
        val mutedColor = service.getColor(R.color.focus_overlay_muted)
        val accentColor = service.getColor(R.color.focus_overlay_accent)
        val onAccentColor = service.getColor(R.color.focus_overlay_on_accent)
        val accentContainer = service.getColor(R.color.focus_overlay_accent_container)

        val (noticeTitle, noticeBody) = protectionNoticeContent(type, isHardLocked)

        val root = FrameLayout(service).apply {
            setPadding(dp(16), systemDimensionPx("status_bar_height").coerceAtLeast(dp(24)) + dp(8), dp(16), dp(8))
        }
        val card = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            background = overlayRoundedBackground(surfaceColor, outlineColor, 18)
            elevation = dp(8).toFloat()
        }

        val headerRow = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(service).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = overlayRoundedBackground(accentContainer, outlineColor, 10)
            contentDescription = null
        }
        headerRow.addView(
            icon,
            LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(10) }
        )
        val titleView = TextView(service).apply {
            text = noticeTitle
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
        }
        headerRow.addView(
            titleView,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        val messageView = TextView(service).apply {
            text = noticeBody
            textSize = 14f
            setTextColor(mutedColor)
            setPadding(0, dp(8), 0, dp(12))
        }

        val actionRow = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val openAppButton = Button(service).apply {
            text = "Open FocusGuard"
            minHeight = dp(44)
            setTextColor(textColor)
            backgroundTintList = ColorStateList.valueOf(surfaceVariantColor)
            setOnClickListener {
                removeProtectionNotice()
                onOpenFocusGuard()
            }
        }
        val dismissButton = Button(service).apply {
            text = "Got it"
            minHeight = dp(44)
            setTextColor(onAccentColor)
            backgroundTintList = ColorStateList.valueOf(accentColor)
            setOnClickListener { removeProtectionNotice() }
        }
        actionRow.addView(
            openAppButton,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        )
        actionRow.addView(
            dismissButton,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        card.addView(headerRow)
        card.addView(messageView)
        card.addView(actionRow)
        root.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
        }

        try {
            (service.getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(root, params)
            protectionNoticeView = root
        } catch (_: WindowManager.BadTokenException) {
            protectionNoticeView = null
        } catch (_: SecurityException) {
            protectionNoticeView = null
        }
    }

    fun removeProtectionNotice() {
        val view = protectionNoticeView ?: return
        protectionNoticeView = null
        runCatching {
            (service.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view)
        }
    }

    private fun calculateOverlayFrame(): OverlayWindowFrame {
        val metrics = currentDisplayMetrics()
        val isLandscape = metrics.widthPixels > metrics.heightPixels
        val minimumGestureInset = dp(24)
        val statusBarHeight = systemDimensionPx("status_bar_height").coerceAtLeast(dp(32))
        val gestureWidth = max(minimumGestureInset, systemDimensionPx("navigation_bar_gesture_width"))
        val gestureHeight = max(minimumGestureInset, systemDimensionPx("navigation_bar_gesture_height"))
        val navigationBarHeight = max(
            gestureHeight,
            systemDimensionPx(
                if (isLandscape) "navigation_bar_height_landscape" else "navigation_bar_height"
            )
        )
        val navigationBarWidth = max(gestureWidth, systemDimensionPx("navigation_bar_width"))

        val systemBars = if (isLandscape) {
            OverlayInsetsPx(
                left = statusBarHeight,
                right = navigationBarWidth,
                bottom = navigationBarHeight
            )
        } else {
            OverlayInsetsPx(top = statusBarHeight, bottom = navigationBarHeight)
        }
        val systemGestures = OverlayInsetsPx(
            left = gestureWidth,
            top = minimumGestureInset,
            right = gestureWidth,
            bottom = gestureHeight
        )
        return OverlayWindowFrameCalculator.calculate(
            displayWidthPx = metrics.widthPixels,
            displayHeightPx = metrics.heightPixels,
            systemBars = systemBars,
            systemGestures = systemGestures,
            minimumGestureInsetPx = minimumGestureInset
        )
    }

    private fun calculateDisplayFrame(): OverlayWindowFrame {
        val metrics = currentDisplayMetrics()
        return OverlayWindowFrame(
            x = 0,
            y = 0,
            width = metrics.widthPixels,
            height = metrics.heightPixels
        )
    }

    private fun currentDisplayMetrics(): DisplayMetrics {
        val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION") windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics
    }

    private fun systemDimensionPx(name: String): Int {
        val resourceId = service.resources.getIdentifier(name, "dimen", "android")
        return if (resourceId == 0) 0
        else runCatching { service.resources.getDimensionPixelSize(resourceId) }.getOrDefault(0)
    }

    private fun safeContentLayoutParams(
        displayFrame: OverlayWindowFrame,
        contentFrame: OverlayWindowFrame
    ): FrameLayout.LayoutParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        FrameLayout.LayoutParams.MATCH_PARENT
    ).apply {
        setMargins(
            contentFrame.x,
            contentFrame.y,
            displayFrame.width - contentFrame.x - contentFrame.width,
            displayFrame.height - contentFrame.y - contentFrame.height
        )
    }

    private fun updateOverlayContentBounds(contentView: View) {
        if (!contentView.isAttachedToWindow) return
        val params = contentView.layoutParams as? FrameLayout.LayoutParams ?: return
        val contentFrame = calculateOverlayFrame()
        val displayFrame = calculateDisplayFrame()
        val left = contentFrame.x
        val top = contentFrame.y
        val right = displayFrame.width - contentFrame.x - contentFrame.width
        val bottom = displayFrame.height - contentFrame.y - contentFrame.height
        if (params.leftMargin == left &&
            params.topMargin == top &&
            params.rightMargin == right &&
            params.bottomMargin == bottom
        ) {
            return
        }
        params.setMargins(left, top, right, bottom)
        contentView.layoutParams = params
    }

    private fun dp(value: Int): Int = (value * service.resources.displayMetrics.density).toInt()

    private fun overlayRoundedBackground(
        fillColor: Int,
        outlineColor: Int,
        radiusDp: Int
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(fillColor)
        setStroke(dp(1), outlineColor)
    }

    companion object {
        internal fun protectionNoticeContent(
            type: TamperProtectionType,
            isHardLocked: Boolean
        ): Pair<String, String> {
            val unlockHint = if (isHardLocked) {
                "You can change or uninstall FocusGuard once your active focus lock ends."
            } else {
                "To change or uninstall FocusGuard, open FocusGuard and pause your Main Shield first."
            }
            return when (type) {
                TamperProtectionType.UNINSTALL_CONFIRMATION ->
                    "Uninstall is paused" to
                        "FocusGuard protection is currently active. $unlockHint"
                TamperProtectionType.APP_INFO_OR_FORCE_STOP ->
                    "App controls are protected" to
                        "Force Stop and Reset Data are paused while FocusGuard is protecting you. $unlockHint"
                TamperProtectionType.ACCESSIBILITY_TOGGLE,
                TamperProtectionType.DEVICE_ADMIN_DEACTIVATION ->
                    "Guard protection is locked" to
                        "Screen Guard and Uninstall Protection stay active while your protection mode is running. $unlockHint"
                TamperProtectionType.VPN_DISCONNECT ->
                    "Website Blocker is protected" to
                        "Your Website Blocker cannot be turned off while FocusGuard protection is active. $unlockHint"
                TamperProtectionType.PROTECTED_SYSTEM_SETTING,
                TamperProtectionType.NONE ->
                    "Setting protected during focus" to
                        "Time, Private DNS, and protection settings are locked while your focus lock is active."
            }
        }
    }
}
