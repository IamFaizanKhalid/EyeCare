package com.iamfaizankhalid.eyecare

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.text.SpannableString
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import kotlin.math.ceil

class MainActivity : Activity() {

    private companion object {
        const val GITHUB_URL = "https://github.com/IamFaizanKhalid"
    }

    private lateinit var statusDot: View
    private lateinit var statusTitle: TextView
    private lateinit var timerLabel: TextView
    private lateinit var timerText: TextView
    private lateinit var timerHint: TextView
    private lateinit var actionButton: TextView
    private lateinit var overlayValue: TextView
    private lateinit var notificationValue: TextView
    private lateinit var navigationValue: TextView
    private lateinit var shadeValue: TextView
    private lateinit var batteryValue: TextView
    private lateinit var skipSwitch: Switch
    private lateinit var mediaSwitch: Switch
    private lateinit var navigationSkipSwitch: Switch
    private lateinit var longBreakSwitch: Switch
    private lateinit var simpleBreakSwitch: Switch
    private lateinit var autoUpdateSwitch: Switch
    private lateinit var updateValue: TextView
    private var activeUpdateDialog: AlertDialog? = null
    private var promptedReadyVersion: String? = null
    private var pendingInstall = false

    private val handler = Handler(Looper.getMainLooper())
    private var polling = false
    private var lastEnabled: Boolean? = null

    private val poll = object : Runnable {
        override fun run() {
            refreshState()
            if (polling) handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Palette.bg
        window.navigationBarColor = Palette.bg
        UpdateManager.cleanupAfterInstall(this)
        UpdateManager.loadReadyIfNeeded(this)
        setContentView(buildUi())
        refreshPermissions()
        refreshUpdateUi()
        handleUpdateIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUpdateIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        polling = true
        lastEnabled = null
        handler.post(poll)
        refreshPermissions()
        if (::skipSwitch.isInitialized) {
            skipSwitch.isChecked = BreakService.isSkipAllowed(this)
        }
        if (::mediaSwitch.isInitialized) {
            mediaSwitch.isChecked = BreakService.shouldPauseMedia(this)
        }
        if (::navigationSkipSwitch.isInitialized) {
            navigationSkipSwitch.isChecked = BreakService.shouldSkipNavigation(this)
        }
        if (::longBreakSwitch.isInitialized) {
            longBreakSwitch.isChecked = BreakService.shouldLongBreak(this)
        }
        if (::simpleBreakSwitch.isInitialized) {
            simpleBreakSwitch.isChecked = BreakService.shouldSimpleBreaks(this)
        }
        if (::autoUpdateSwitch.isInitialized) {
            autoUpdateSwitch.isChecked = UpdateManager.isAutoUpdateEnabled(this)
        }
        UpdateManager.cleanupAfterInstall(this)
        UpdateManager.loadReadyIfNeeded(this)
        refreshUpdateUi()
        UpdateManager.maybeAutoCheck(this)
        if (pendingInstall && canInstallPackages()) {
            installDownloadedUpdate()
        }

        // If protection is enabled but the process was killed, bring the service back.
        if (BreakService.isEnabled(this) && !ServiceState.running) {
            runCatching {
                startForegroundService(
                    Intent(this, BreakService::class.java)
                        .setAction(BreakService.ACTION_ENSURE),
                )
            }
        }
    }

    override fun onPause() {
        polling = false
        handler.removeCallbacks(poll)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        activeUpdateDialog?.dismiss()
        activeUpdateDialog = null
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshPermissions()
    }

    // ---------------------------------------------------------------------------------------------
    // UI
    // ---------------------------------------------------------------------------------------------

    private fun buildUi(): View {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Palette.bg)
            clipToPadding = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(34), dp(24), dp(36))
        }
        scroll.addView(
            root,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        root.addView(
            uiText(this, 11f, Palette.accent, Typeface.BOLD).apply {
                text = "EYECARE  ·  20–20–20"
                letterSpacing = 0.18f
            },
        )

        root.addView(
            uiText(this, 38f, Palette.textPrimary, Typeface.NORMAL, "sans-serif-light").apply {
                text = "Give your eyes\na break."
                setLineSpacing(dp(2).toFloat(), 1f)
            },
            matchWrap(top = 14),
        )

        root.addView(
            uiText(this, 15f, Palette.textSecondary).apply {
                text = "Every 20 minutes of screen time, look 20 feet away for 20 seconds."
                setLineSpacing(dp(4).toFloat(), 1f)
            },
            matchWrap(top = 12),
        )

        root.addView(buildStatusCard(), matchWrap(top = 24))

        root.addView(
            uiText(this, 10f, Palette.textTertiary, Typeface.BOLD).apply {
                text = "SETUP"
                letterSpacing = 0.18f
            },
            matchWrap(top = 32),
        )

        val overlayRow = permissionRow(
            "Display over other apps",
            "Shows the break screen above any app",
        ) { openOverlaySettings() }
        overlayValue = overlayRow.second
        root.addView(overlayRow.first, matchWrap(top = 10))

        val notificationRow = permissionRow(
            "Notifications",
            "Keeps the protection service visible",
        ) { openNotificationSettings() }
        notificationValue = notificationRow.second
        root.addView(notificationRow.first, matchWrap(top = 8))

        val shadeRow = permissionRow(
            "Block notification shade",
            "Optional: stops pulling down the panel during a break",
        ) { openShadeGuardSettings() }
        shadeValue = shadeRow.second
        root.addView(shadeRow.first, matchWrap(top = 8))

        val navigationRow = permissionRow(
            "Skip during navigation",
            "Optional: no breaks while Maps or Waze is navigating",
        ) { openNavigationSettings() }
        navigationValue = navigationRow.second
        root.addView(navigationRow.first, matchWrap(top = 8))

        val batteryRow = permissionRow(
            "Unrestricted background",
            "Stops the system from pausing the timer",
        ) { openBatterySettings() }
        batteryValue = batteryRow.second
        root.addView(batteryRow.first, matchWrap(top = 8))

        root.addView(
            uiText(this, 10f, Palette.textTertiary, Typeface.BOLD).apply {
                text = "BREAK SCREEN"
                letterSpacing = 0.18f
            },
            matchWrap(top = 28),
        )

        val mediaRow = toggleRow(
            "Pause media on breaks",
            "Stops video when the break screen appears. It won’t resume it.",
            BreakService.shouldPauseMedia(this),
        ) { checked -> BreakService.setPauseMedia(this, checked) }
        mediaSwitch = mediaRow.second
        root.addView(mediaRow.first, matchWrap(top = 10))

        val navigationSkipRow = toggleRow(
            "Skip during navigation",
            "No breaks while Maps or Waze is navigating",
            BreakService.shouldSkipNavigation(this),
        ) { checked -> BreakService.setSkipNavigation(this, checked) }
        navigationSkipSwitch = navigationSkipRow.second
        root.addView(navigationSkipRow.first, matchWrap(top = 10))

        val longBreakRow = toggleRow(
            "Long break every hour",
            "A full 60 second break after an hour of screen time",
            BreakService.shouldLongBreak(this),
        ) { checked -> BreakService.setLongBreak(this, checked) }
        longBreakSwitch = longBreakRow.second
        root.addView(longBreakRow.first, matchWrap(top = 10))

        val simpleBreakRow = toggleRow(
            "Simple breaks",
            "Plain black screen with “Look Away” and a sound when done",
            BreakService.shouldSimpleBreaks(this),
        ) { checked -> BreakService.setSimpleBreaks(this, checked) }
        simpleBreakSwitch = simpleBreakRow.second
        root.addView(simpleBreakRow.first, matchWrap(top = 10))

        val skipRow = toggleRow(
                "Allow skipping",
                "Show a Skip button on the break screen",
                BreakService.isSkipAllowed(this),
            ) { checked -> BreakService.setAllowSkip(this, checked) }
        skipSwitch = skipRow.second
        root.addView(
            skipRow.first,
            matchWrap(top = 10),
        )

        val preview = uiText(this, 14f, Palette.accent, Typeface.BOLD).apply {
            text = "Preview the break screen"
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(16))
            background = rippled(Palette.bg, 14)
            isClickable = true
            isFocusable = true
        }
        preview.setOnClickListener { previewBreak() }
        root.addView(preview, matchWrap(top = 4))

        root.addView(
            uiText(this, 12f, Palette.textTertiary).apply {
                text = "EyeCare runs as a foreground service and restarts after a reboot. " +
                    "On Xiaomi, Oppo, Vivo or Samsung devices, also allow autostart in the " +
                    "system settings so the timer is never interrupted."
                setLineSpacing(dp(4).toFloat(), 1f)
            },
            matchWrap(top = 20),
        )

        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull() ?: ""

        root.addView(
            uiText(this, 10f, Palette.textTertiary, Typeface.BOLD).apply {
                text = "UPDATES"
                letterSpacing = 0.18f
            },
            matchWrap(top = 28),
        )

        val updateRow = permissionRow(
            "Check for updates",
            "Current version v$versionName",
        ) { onCheckUpdatesClicked() }
        updateValue = updateRow.second
        updateValue.text = "Check"
        updateValue.setTextColor(Palette.textSecondary)
        root.addView(updateRow.first, matchWrap(top = 10))

        val autoUpdateRow = toggleRow(
            "Automatic updates",
            "Check and download new versions in the background",
            UpdateManager.isAutoUpdateEnabled(this),
        ) { checked ->
            UpdateManager.setAutoUpdateEnabled(this, checked)
            if (checked) {
                maybeRequestNotificationPermission()
                UpdateManager.maybeAutoCheck(this, force = true)
            }
            refreshUpdateUi()
        }
        autoUpdateSwitch = autoUpdateRow.second
        root.addView(autoUpdateRow.first, matchWrap(top = 10))

        val credit = uiText(this, 12f, Palette.textTertiary).apply {
            val line = "Made with \u2764\uFE0E by Faizan Khalid"
            val nameStart = line.indexOf("Faizan Khalid")
            text = SpannableString(line).apply {
                setSpan(
                    object : ClickableSpan() {
                        override fun onClick(widget: View) {
                            launchSettings(
                                Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)),
                                "Open $GITHUB_URL",
                            )
                        }

                        override fun updateDrawState(ds: android.text.TextPaint) {
                            ds.color = Palette.accent
                            ds.isUnderlineText = true
                        }
                    },
                    nameStart,
                    line.length,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            movementMethod = LinkMovementMethod.getInstance()
            highlightColor = android.graphics.Color.TRANSPARENT
            gravity = Gravity.CENTER
        }

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(16))
        }

        footer.addView(
            ImageView(this).apply {
                setImageDrawable(packageManager.getApplicationIcon(packageName))
                contentDescription = "EyeCare app icon"
            },
            LinearLayout.LayoutParams(dp(48), dp(48)),
        )

        footer.addView(
            uiText(this, 14f, Palette.textPrimary, Typeface.BOLD).apply {
                text = getString(R.string.app_name)
                gravity = Gravity.CENTER
            },
            matchWrap(top = 6),
        )
        footer.addView(
            uiText(this, 12f, Palette.textTertiary).apply {
                text = "v$versionName"
                gravity = Gravity.CENTER
            },
            matchWrap(top = 2),
        )
        footer.addView(credit, matchWrap(top = 22))

        root.addView(footer)

        return scroll
    }

    private fun buildStatusCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = roundedBg(Palette.card, 22, Palette.stroke)
        }

        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusDot = View(this).apply { background = ovalBg(Palette.textTertiary) }
        statusRow.addView(statusDot, LinearLayout.LayoutParams(dp(8), dp(8)))

        statusTitle = uiText(this, 14f, Palette.textSecondary, Typeface.BOLD).apply {
            text = "Protection is off"
            letterSpacing = 0.01f
        }
        statusRow.addView(
            statusTitle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(8) },
        )
        card.addView(statusRow)

        timerLabel = uiText(this, 10f, Palette.textTertiary, Typeface.BOLD).apply {
            text = "NEXT BREAK"
            letterSpacing = 0.18f
        }
        card.addView(timerLabel, matchWrap(top = 18))

        timerText = uiText(this, 42f, Palette.textPrimary, Typeface.NORMAL, "sans-serif-light").apply {
            text = formatTime(BreakService.SESSION_MS)
            letterSpacing = 0.02f
            fontFeatureSettings = "tnum"
        }
        card.addView(timerText, matchWrap(top = 2))

        timerHint = uiText(this, 13f, Palette.textTertiary).apply {
            text = "Start protection to begin the 20 minute cycle."
        }
        card.addView(timerHint, matchWrap(top = 6))

        actionButton = uiText(this, 16f, Palette.accentInk, Typeface.BOLD).apply {
            text = "Start protection"
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(16))
            background = rippled(Palette.accent, 16)
            isClickable = true
            isFocusable = true
        }
        actionButton.setOnClickListener { onActionClicked() }
        card.addView(
            actionButton,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(20) },
        )

        return card
    }

    private fun permissionRow(
        title: String,
        subtitle: String,
        onClick: () -> Unit,
    ): Pair<View, TextView> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rippled(Palette.card, 16, Palette.stroke)
            isClickable = true
            isFocusable = true
        }

        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(
            uiText(this, 14f, Palette.textPrimary, Typeface.BOLD).apply { text = title },
        )
        texts.addView(
            uiText(this, 12f, Palette.textTertiary).apply {
                text = subtitle
                setLineSpacing(dp(2).toFloat(), 1f)
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(3) },
        )
        row.addView(
            texts,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )

        val value = uiText(this, 12f, Palette.textSecondary, Typeface.BOLD).apply {
            text = "Needed"
            letterSpacing = 0.04f
        }
        row.addView(
            value,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(12) },
        )

        row.setOnClickListener { onClick() }
        return row to value
    }

    private fun toggleRow(
        title: String,
        subtitle: String,
        initial: Boolean,
        onChange: (Boolean) -> Unit,
    ): Pair<View, Switch> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rippled(Palette.card, 16, Palette.stroke)
            isClickable = true
            isFocusable = true
        }

        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(
            uiText(this, 14f, Palette.textPrimary, Typeface.BOLD).apply { text = title },
        )
        texts.addView(
            uiText(this, 12f, Palette.textTertiary).apply {
                text = subtitle
                setLineSpacing(dp(2).toFloat(), 1f)
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(3) },
        )
        row.addView(
            texts,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )

        val toggle = Switch(this).apply {
            isChecked = initial
            contentDescription = title
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        }
        row.addView(
            toggle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(8) },
        )

        row.setOnClickListener { toggle.isChecked = !toggle.isChecked }
        return row to toggle
    }

    private fun matchWrap(top: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(top) }

    private fun refreshState() {
        val enabled = ServiceState.enabled
        val running = ServiceState.running
        val breakActive = ServiceState.breakActive
        val pausedUntil = if (ServiceState.pausedUntilMs > 0L) {
            ServiceState.pausedUntilMs
        } else {
            BreakService.pausedUntil(this)
        }
        val paused = pausedUntil > System.currentTimeMillis()

        timerLabel.text = if (paused) "BREAKS PAUSED" else "NEXT BREAK"

        statusTitle.text = when {
            breakActive -> "Break in progress"
            paused -> "Protection is paused"
            enabled -> "Protection is on"
            else -> "Protection is off"
        }
        (statusDot.background as? GradientDrawable)?.setColor(
            if (enabled) Palette.accent else Palette.textTertiary,
        )

        timerText.text = when {
            breakActive -> formatTime(ServiceState.breakRemainingMs)
            paused -> formatPause(pausedUntil - System.currentTimeMillis())
            enabled && running -> formatTime(ServiceState.remainingMs)
            else -> formatTime(BreakService.SESSION_MS)
        }
        timerText.setTextColor(if (enabled) Palette.textPrimary else Palette.textTertiary)

        timerHint.text = when {
            breakActive -> "Look 20 feet away. The screen will clear itself."
            paused -> "No breaks until " + clockTime(pausedUntil) + "."
            enabled && !running -> "Starting…"
            enabled -> "The timer runs while your phone is unlocked."
            else -> "Start protection to begin the 20 minute cycle."
        }

        actionButton.text = when {
            paused -> "Resume protection"
            enabled -> "Pause protection"
            else -> "Start protection"
        }
        if (paused || enabled) {
            actionButton.setTextColor(Palette.textPrimary)
            actionButton.background = rippled(Palette.card, 16, Palette.stroke)
        } else {
            actionButton.setTextColor(Palette.accentInk)
            actionButton.background = rippled(Palette.accent, 16)
        }

        refreshUpdateUi()
        maybePromptReadyUpdate()
    }

    private fun refreshPermissions() {
        setPermissionValue(overlayValue, Settings.canDrawOverlays(this))

        val notificationsOn =
            getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED)
        setPermissionValue(notificationValue, notificationsOn)
        setPermissionValue(navigationValue, NavigationMonitor.isAccessGranted(this))
        setPermissionValue(shadeValue, ShadeGuardService.isEnabled(this))

        val powerManager = getSystemService(PowerManager::class.java)
        setPermissionValue(
            batteryValue,
            powerManager.isIgnoringBatteryOptimizations(packageName),
        )
    }

    private fun setPermissionValue(view: TextView, granted: Boolean) {
        view.text = if (granted) "Granted" else "Needed"
        view.setTextColor(if (granted) Palette.accent else Palette.textSecondary)
    }

    // ---------------------------------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------------------------------

    private fun onActionClicked() {
        val pausedUntil = if (ServiceState.pausedUntilMs > 0L) {
            ServiceState.pausedUntilMs
        } else {
            BreakService.pausedUntil(this)
        }
        when {
            pausedUntil > System.currentTimeMillis() -> resumeProtection()
            BreakService.isEnabled(this) || ServiceState.enabled -> showPauseOptions()
            else -> startProtection()
        }
    }

    private fun startProtection() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Allow “Display over other apps” to show the break screen.")
            openOverlaySettings()
            return
        }

        maybeRequestNotificationPermission()
        BreakService.setEnabled(this, true)
        runCatching {
            startForegroundService(
                Intent(this, BreakService::class.java).setAction(BreakService.ACTION_START),
            )
        }.onFailure {
            toast("Could not start protection: ${it.message}")
        }
        handler.postDelayed({ refreshState() }, 300L)
    }

    private fun showPauseOptions() {
        val options = arrayOf(
            "30 minutes",
            "1 hour",
            "2 hours",
            "4 hours",
            "Until tomorrow",
        )
        AlertDialog.Builder(this)
            .setTitle("Pause protection")
            .setItems(options) { _, which ->
                val now = System.currentTimeMillis()
                val until = when (which) {
                    0 -> now + 30L * 60_000L
                    1 -> now + 60L * 60_000L
                    2 -> now + 120L * 60_000L
                    3 -> now + 240L * 60_000L
                    else -> Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, 1)
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                }
                pauseProtection(until)
            }
            .show()
    }

    private fun pauseProtection(untilMs: Long) {
        BreakService.pauseUntil(this, untilMs)
        runCatching {
            startForegroundService(
                Intent(this, BreakService::class.java).setAction(BreakService.ACTION_PAUSE),
            )
        }
        refreshState()
    }

    private fun resumeProtection() {
        BreakService.clearPause(this)
        runCatching {
            startForegroundService(
                Intent(this, BreakService::class.java).setAction(BreakService.ACTION_RESUME),
            )
        }
        handler.postDelayed({ refreshState() }, 300L)
    }

    private fun previewBreak() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Allow “Display over other apps” to preview the break screen.")
            openOverlaySettings()
            return
        }
        maybeRequestNotificationPermission()
        runCatching {
            startForegroundService(
                Intent(this, BreakService::class.java).setAction(BreakService.ACTION_PREVIEW),
            )
        }.onFailure {
            toast("Could not open the preview: ${it.message}")
        }
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Updates
    // ---------------------------------------------------------------------------------------------

    private fun refreshUpdateUi() {
        if (!::updateValue.isInitialized) return
        UpdateManager.loadReadyIfNeeded(this)
        updateValue.text = when (UpdateManager.phase) {
            UpdateManager.Phase.CHECKING -> "Checking…"
            UpdateManager.Phase.AVAILABLE -> "Available"
            UpdateManager.Phase.DOWNLOADING -> "Downloading…"
            UpdateManager.Phase.READY -> "Install"
            UpdateManager.Phase.UP_TO_DATE -> "Up to date"
            UpdateManager.Phase.ERROR -> "Retry"
            UpdateManager.Phase.IDLE -> "Check"
        }
        updateValue.setTextColor(
            if (UpdateManager.phase == UpdateManager.Phase.READY ||
                UpdateManager.phase == UpdateManager.Phase.AVAILABLE
            ) {
                Palette.accent
            } else {
                Palette.textSecondary
            },
        )
    }

    private fun maybePromptReadyUpdate() {
        if (UpdateManager.phase != UpdateManager.Phase.READY) return
        if (activeUpdateDialog?.isShowing == true) return
        val version = UpdateManager.phaseVersion ?: return
        if (promptedReadyVersion == version) return
        if (UpdateManager.postponedVersion(this) == version) return
        promptedReadyVersion = version
        showReadyDialog(version)
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent?.action != UpdateManager.ACTION_INSTALL_UPDATE) return
        UpdateManager.loadReadyIfNeeded(this)
        val version = intent.getStringExtra(UpdateManager.EXTRA_VERSION)
        intent.action = null
        if (UpdateManager.phase == UpdateManager.Phase.READY) {
            if (version != null) promptedReadyVersion = version
            installDownloadedUpdate()
        } else {
            toast("No downloaded update is ready to install.")
        }
    }

    private fun onCheckUpdatesClicked() {
        UpdateManager.loadReadyIfNeeded(this)
        if (UpdateManager.phase == UpdateManager.Phase.READY) {
            val version = UpdateManager.phaseVersion
            if (version != null) showReadyDialog(version)
            return
        }
        if (UpdateManager.isBusy()) {
            toast("Already checking for updates.")
            return
        }
        UpdateManager.checkForUpdates(this) { result ->
            when (result) {
                is UpdateManager.CheckResult.Available -> showAvailableDialog(result.release)
                is UpdateManager.CheckResult.Ready -> {
                    promptedReadyVersion = result.release.versionName
                    showReadyDialog(result.release.versionName)
                }
                is UpdateManager.CheckResult.UpToDate -> showInfoDialog(
                    "You're up to date",
                    "You're up to date.",
                )
                is UpdateManager.CheckResult.Error -> showInfoDialog(
                    "Couldn't check for updates",
                    result.message,
                )
                UpdateManager.CheckResult.Busy -> toast("Already checking for updates.")
            }
        }
        refreshUpdateUi()
    }

    private fun showAvailableDialog(release: UpdateManager.Release) {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Update available")
            .setMessage("A newer version v${release.versionName} is available.")
            .setPositiveButton("Download") { _, _ -> startUpdateDownload(release) }
            .setNegativeButton("Later", null)
            .setNeutralButton("Skip this version") { _, _ -> skipUpdate(release.versionName) }
            .create()
        showUpdateDialog(dialog)
    }

    private fun startUpdateDownload(release: UpdateManager.Release) {
        UpdateManager.downloadRelease(this, release) { result ->
            when (result) {
                is UpdateManager.CheckResult.Ready -> {
                    promptedReadyVersion = result.release.versionName
                    showReadyDialog(result.release.versionName)
                }
                is UpdateManager.CheckResult.Error -> showInfoDialog(
                    "Update download failed",
                    result.message,
                )
                UpdateManager.CheckResult.Busy -> toast("An update is already downloading.")
                else -> {}
            }
        }
        refreshUpdateUi()
    }

    private fun showReadyDialog(version: String) {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Update ready")
            .setMessage("A newer version v$version is available.")
            .setPositiveButton("Install") { _, _ -> installDownloadedUpdate() }
            .setNegativeButton("Later") { _, _ -> postponeUpdate(version) }
            .setNeutralButton("Skip this version") { _, _ -> skipUpdate(version) }
            .setOnCancelListener { postponeUpdate(version) }
            .create()
        showUpdateDialog(dialog)
    }

    private fun showInfoDialog(title: String, message: String) {
        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .create()
        showUpdateDialog(dialog)
    }

    private fun showUpdateDialog(dialog: AlertDialog) {
        activeUpdateDialog?.dismiss()
        dialog.setOnDismissListener { if (activeUpdateDialog === dialog) activeUpdateDialog = null }
        activeUpdateDialog = dialog
        dialog.show()
    }

    private fun postponeUpdate(version: String) {
        UpdateManager.postponeUpdate(this, version)
        toast("You can install v$version later from Check for updates.")
        refreshUpdateUi()
    }

    private fun skipUpdate(version: String) {
        UpdateManager.skipVersion(this, version)
        refreshUpdateUi()
    }

    private fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            packageManager.canRequestPackageInstalls()

    private fun installDownloadedUpdate() {
        UpdateManager.loadReadyIfNeeded(this)
        if (UpdateManager.phase != UpdateManager.Phase.READY ||
            !UpdateManager.updateFile(this).exists()
        ) {
            pendingInstall = false
            toast("The update is no longer available.")
            refreshUpdateUi()
            return
        }
        if (!canInstallPackages()) {
            pendingInstall = true
            toast("Allow “Install unknown apps” for EyeCare, then come back to finish.")
            val launched = launchSettings(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName"),
                ),
                "Open Settings → Apps → EyeCare → Install unknown apps.",
            )
            if (!launched) pendingInstall = false
            return
        }
        pendingInstall = false
        UpdateManager.cancelNotification(this)
        UpdateManager.phaseVersion?.let { promptedReadyVersion = it }
        runCatching { startActivity(UpdateManager.installIntent(this)) }
            .onFailure { toast("Could not open the installer: ${it.message}") }
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        launchSettings(intent, "Open Settings → Apps → EyeCare → Display over other apps.")
    }

    private fun openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            return
        }
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        launchSettings(intent, "Open Settings → Apps → EyeCare → Notifications.")
    }

    private fun openNavigationSettings() {
        if (NavigationMonitor.isAccessGranted(this)) {
            launchSettings(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                "Open Settings → Notifications → Notification access.",
            )
            return
        }
        launchSettings(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            "Open Settings → Notifications → Notification access, then allow EyeCare.",
        )
    }

    private fun openShadeGuardSettings() {
        if (ShadeGuardService.isEnabled(this)) {
            launchSettings(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                "Open Settings → Accessibility → Installed apps → EyeCare.",
            )
            return
        }
        val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(
                Intent.EXTRA_COMPONENT_NAME,
                ComponentName(this, ShadeGuardService::class.java).flattenToString(),
            )
        if (launchSettings(details, null)) return
        launchSettings(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            "Open Settings → Accessibility → Installed apps → EyeCare, then turn on EyeCare.",
        )
    }

    private fun openBatterySettings() {
        val powerManager = getSystemService(PowerManager::class.java)
        if (powerManager.isIgnoringBatteryOptimizations(packageName)) {
            launchSettings(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                "Open Settings → Battery → Battery optimization.",
            )
            return
        }

        val request = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName"),
        )
        if (!launchSettings(request, null)) {
            launchSettings(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                "Open Settings → Battery → Battery optimization → EyeCare → Don't optimize.",
            )
        }
    }

    private fun launchSettings(intent: Intent, fallbackMessage: String?): Boolean =
        runCatching { startActivity(intent) }.isSuccess.also { launched ->
            if (!launched && fallbackMessage != null) toast(fallbackMessage)
        }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun formatPause(ms: Long): String {
        val totalSeconds = ceil(ms / 1000.0).toLong().coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    private fun clockTime(epochMs: Long): String =
        android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(epochMs))

    private fun formatTime(ms: Long): String {
        val totalSeconds = ceil(ms / 1000.0).toInt().coerceAtLeast(0)
        return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
    }
}
