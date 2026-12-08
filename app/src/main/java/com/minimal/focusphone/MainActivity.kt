package com.minimal.focusphone

import android.Manifest
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    data class AppItem(
        val label: String,
        val packageName: String
    )

    private lateinit var appTitle: TextView
    private lateinit var basicHeaderSection: LinearLayout
    private lateinit var launcherHeaderSection: LinearLayout
    private lateinit var modeStatusText: TextView
    private lateinit var toggleModeButton: Button
    private lateinit var bottomToggleButton: Button
    private lateinit var permissionBox: LinearLayout
    private lateinit var listHeader: TextView
    private lateinit var searchInput: EditText
    private lateinit var appScrollView: ScrollView
    private lateinit var appListContainer: LinearLayout

    private var allApps: List<AppItem> = emptyList()
    private var blockedSet: MutableSet<String> = mutableSetOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.setBackgroundColor(Color.BLACK)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (Prefs.isFocusMode(this@MainActivity)) {
                    appScrollView.smoothScrollTo(0, 0)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        blockedSet = Prefs.getBlockedApps(this).toMutableSet()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(48, 64, 48, 32)
        }

        // Top Header Row (shared across Basic & Focus Launcher modes)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 24)
        }

        appTitle = TextView(this).apply {
            text = "MINIMAL PHONE"
            setTextColor(Color.parseColor("#777777"))
            textSize = 13f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.15f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val hyperOsButton = TextView(this).apply {
            text = "[HyperOS Setup]"
            setTextColor(Color.parseColor("#AAAAAA"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setOnClickListener { showHyperOsDialog() }
        }

        headerRow.addView(appTitle)
        headerRow.addView(hyperOsButton)
        root.addView(headerRow)

        // Basic Mode Top Section
        basicHeaderSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        modeStatusText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 8, 0, 28)
        }
        basicHeaderSection.addView(modeStatusText)

        toggleModeButton = Button(this).apply {
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(32, 36, 32, 36)
            setOnClickListener { toggleMode() }
        }
        basicHeaderSection.addView(toggleModeButton)
        root.addView(basicHeaderSection)

        // Dumb Phone Launcher Clock & Date Section (visible in Focus Mode)
        launcherHeaderSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 36, 0, 32)
        }

        val clockView = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            setTextColor(Color.WHITE)
            textSize = 62f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = -0.02f
        }

        val dateView = TextClock(this).apply {
            format12Hour = "EEEE, MMM d"
            format24Hour = "EEEE, MMM d"
            setTextColor(Color.parseColor("#888888"))
            textSize = 13f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
            isAllCaps = true
            setPadding(4, 8, 0, 0)
        }

        launcherHeaderSection.addView(clockView)
        launcherHeaderSection.addView(dateView)
        root.addView(launcherHeaderSection)

        // Permission Warning Container
        permissionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 24, 0, 0)
        }
        root.addView(permissionBox)

        // Section Label
        listHeader = TextView(this).apply {
            text = "SELECT APPS TO BLOCK IN FOCUS MODE"
            setTextColor(Color.parseColor("#777777"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
            setPadding(0, 36, 0, 16)
        }
        root.addView(listHeader)

        // Search Bar (Basic Mode)
        searchInput = EditText(this).apply {
            hint = "Search apps..."
            setHintTextColor(Color.parseColor("#555555"))
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(32, 24, 32, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111111"))
                setStroke(2, Color.parseColor("#2A2A2A"))
                cornerRadius = 12f
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (!Prefs.isFocusMode(this@MainActivity)) {
                        renderCurrentList()
                    }
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        root.addView(searchInput)

        // Scrollable App List
        appScrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 16
            }
            isVerticalScrollBarEnabled = false
        }

        appListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        appScrollView.addView(appListContainer)
        root.addView(appScrollView)

        // Minimalist Bottom Toggle Button (visible in Focus Mode Launcher)
        bottomToggleButton = Button(this).apply {
            text = "SWITCH TO BASIC MODE"
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#CCCCCC"))
            setPadding(32, 28, 32, 28)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0D0D0D"))
                setStroke(2, Color.parseColor("#2A2A2A"))
                cornerRadius = 10f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16
            }
            setOnClickListener { toggleMode() }
        }
        root.addView(bottomToggleButton)

        setContentView(root)

        loadInstalledApps()
        refreshUi()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::appScrollView.isInitialized) {
            appScrollView.scrollTo(0, 0)
        }
    }

    override fun onResume() {
        super.onResume()
        blockedSet = Prefs.getBlockedApps(this).toMutableSet()
        loadInstalledApps()
        refreshUi()
        if (Prefs.isFocusMode(this) && hasAllRequiredPermissions()) {
            startBlockerService()
        }
    }

    private fun toggleMode() {
        val currentlyFocus = Prefs.isFocusMode(this)
        if (!currentlyFocus) {
            if (!hasAllRequiredPermissions()) {
                refreshUi()
                return
            }
            Prefs.setFocusMode(this, true)
            startBlockerService()
        } else {
            Prefs.setFocusMode(this, false)
            stopService(Intent(this, BlockerService::class.java))
        }
        appScrollView.scrollTo(0, 0)
        refreshUi()
    }

    private fun startBlockerService() {
        val intent = Intent(this, BlockerService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun refreshUi() {
        val isFocus = Prefs.isFocusMode(this)
        if (isFocus) {
            appTitle.text = "FOCUS LAUNCHER"
            basicHeaderSection.visibility = View.GONE
            launcherHeaderSection.visibility = View.VISIBLE
            searchInput.visibility = View.GONE
            bottomToggleButton.visibility = View.VISIBLE
            listHeader.text = "ALLOWED APPS"
            listHeader.setPadding(0, 8, 0, 12)
        } else {
            appTitle.text = "MINIMAL PHONE"
            basicHeaderSection.visibility = View.VISIBLE
            launcherHeaderSection.visibility = View.GONE
            searchInput.visibility = View.VISIBLE
            bottomToggleButton.visibility = View.GONE

            modeStatusText.text = "MODE: BASIC"
            toggleModeButton.text = "SWITCH TO FOCUS MODE"
            toggleModeButton.setBackgroundColor(Color.WHITE)
            toggleModeButton.setTextColor(Color.BLACK)

            listHeader.text = "SELECT APPS TO BLOCK IN FOCUS MODE"
            listHeader.setPadding(0, 36, 0, 16)
        }

        renderPermissions()
        renderCurrentList()
    }

    private fun renderPermissions() {
        permissionBox.removeAllViews()
        val isFocus = Prefs.isFocusMode(this)

        if (!hasUsageStatsPermission()) {
            permissionBox.addView(makePermissionButton("1. Grant Usage Access (Required)") {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            })
        }

        if (!Settings.canDrawOverlays(this)) {
            permissionBox.addView(makePermissionButton("2. Grant Display Over Other Apps (Required)") {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            })
        }

        if (!isFocus &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionBox.addView(makePermissionButton("3. Allow Notifications (Keeps Service Alive)") {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    200
                )
            })
        }

        if (!isFocus && !isDefaultLauncher()) {
            permissionBox.addView(makePermissionButton("Set Focus as Default Home Launcher (Optional)") {
                openHomeLauncherSettings()
            })
        }
    }

    private fun isDefaultLauncher(): Boolean {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName == packageName
    }

    private fun openHomeLauncherSettings() {
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun makePermissionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(32, 24, 32, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#181818"))
                setStroke(2, Color.WHITE)
                cornerRadius = 10f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            setOnClickListener { onClick() }
        }
    }

    private fun hasAllRequiredPermissions(): Boolean {
        return hasUsageStatsPermission() && Settings.canDrawOverlays(this)
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun loadInstalledApps() {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        val items = mutableListOf<AppItem>()
        val seen = mutableSetOf<String>()

        for (info in resolved) {
            val pkg = info.activityInfo.packageName
            if (pkg == packageName || seen.contains(pkg)) continue
            seen.add(pkg)
            val label = info.loadLabel(pm)?.toString() ?: pkg
            items.add(AppItem(label, pkg))
        }

        allApps = items.sortedWith(
            compareByDescending<AppItem> { blockedSet.contains(it.packageName) }
                .thenBy { it.label.lowercase() }
        )
    }

    private fun renderCurrentList() {
        if (Prefs.isFocusMode(this)) {
            renderAllowedLauncherApps()
        } else {
            renderSelectableAppList(searchInput.text?.toString() ?: "")
        }
    }

    private fun renderAllowedLauncherApps() {
        appListContainer.removeAllViews()
        val allowedApps = allApps
            .filter { !blockedSet.contains(it.packageName) }
            .sortedBy { it.label.lowercase() }

        if (allowedApps.isEmpty()) {
            val emptyView = TextView(this).apply {
                text = "All apps are hidden.\nSwitch to Basic Mode to allow apps."
                setTextColor(Color.parseColor("#666666"))
                textSize = 15f
                setPadding(8, 32, 8, 32)
            }
            appListContainer.addView(emptyView)
            return
        }

        val rippleValue = TypedValue()
        val hasRipple = theme.resolveAttribute(android.R.attr.selectableItemBackground, rippleValue, true)

        for (app in allowedApps) {
            val appRow = TextView(this).apply {
                text = app.label
                setTextColor(Color.parseColor("#EAEAEA"))
                textSize = 21f
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                setPadding(8, 26, 8, 26)
                isClickable = true
                isFocusable = true
                if (hasRipple) {
                    setBackgroundResource(rippleValue.resourceId)
                }
                setOnClickListener { launchApp(app) }
            }
            appListContainer.addView(appRow)
        }
    }

    private fun launchApp(app: AppItem) {
        val launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)
        if (launchIntent == null) {
            Toast.makeText(this, "Unable to open ${app.label}", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderSelectableAppList(query: String) {
        appListContainer.removeAllViews()
        val filtered = if (query.isBlank()) {
            allApps
        } else {
            allApps.filter { it.label.contains(query, ignoreCase = true) }
        }

        for (app in filtered) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(16, 24, 16, 24)
            }

            val checkBox = CheckBox(this).apply {
                isChecked = blockedSet.contains(app.packageName)
                buttonTintList = ColorStateList.valueOf(Color.WHITE)
            }

            val nameText = TextView(this).apply {
                text = app.label
                setTextColor(if (checkBox.isChecked) Color.WHITE else Color.parseColor("#AAAAAA"))
                textSize = 16f
                setPadding(24, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val updateSelection = { isBlocked: Boolean ->
                if (isBlocked) {
                    blockedSet.add(app.packageName)
                    nameText.setTextColor(Color.WHITE)
                } else {
                    blockedSet.remove(app.packageName)
                    nameText.setTextColor(Color.parseColor("#AAAAAA"))
                }
                Prefs.setBlockedApps(this, blockedSet)
            }

            checkBox.setOnClickListener { updateSelection(checkBox.isChecked) }
            row.setOnClickListener {
                val newState = !checkBox.isChecked
                checkBox.isChecked = newState
                updateSelection(newState)
            }

            row.addView(checkBox)
            row.addView(nameText)
            appListContainer.addView(row)

            val divider = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1
                )
                setBackgroundColor(Color.parseColor("#181818"))
            }
            appListContainer.addView(divider)
        }
    }

    private fun showHyperOsDialog() {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Redmi Note 14 Pro (HyperOS) Setup")
            .setMessage(
                "To prevent HyperOS from closing Focus Mode in the background:\n\n" +
                "1. Long-press the Focus app icon -> App info.\n" +
                "2. Enable 'Autostart'.\n" +
                "3. Open 'Battery saver' -> select 'No restrictions'.\n" +
                "4. Open 'Other permissions' -> allow 'Display pop-up windows while running in the background'."
            )
            .setPositiveButton("Open App Info") { _, _ ->
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
