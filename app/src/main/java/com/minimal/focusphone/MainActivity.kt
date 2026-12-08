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
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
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
                    if (!searchInput.text.isNullOrEmpty()) {
                        searchInput.setText("")
                    }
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
            setPadding(48, 56, 48, 32)
        }

        // Top Header Row
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 20)
        }

        appTitle = TextView(this).apply {
            text = "MINIMAL PHONE"
            setTextColor(Color.parseColor("#777777"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val hyperOsButton = TextView(this).apply {
            text = "[HyperOS Setup]"
            setTextColor(Color.parseColor("#999999"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(16, 8, 0, 8)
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
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 8, 0, 24)
        }
        basicHeaderSection.addView(modeStatusText)

        toggleModeButton = Button(this).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
            setPadding(32, 34, 32, 34)
            setOnClickListener { toggleMode() }
        }
        basicHeaderSection.addView(toggleModeButton)
        root.addView(basicHeaderSection)

        // Dumb Phone Launcher Clock & Date Section (Focus Mode)
        launcherHeaderSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 20, 0, 20)
        }

        val clockView = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            setTextColor(Color.WHITE)
            textSize = 58f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = -0.02f
        }

        val dateView = TextClock(this).apply {
            format12Hour = "EEEE, MMM d"
            format24Hour = "EEEE, MMM d"
            setTextColor(Color.parseColor("#777777"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
            isAllCaps = true
            setPadding(4, 6, 0, 24)
        }

        val headerDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                1
            )
            setBackgroundColor(Color.parseColor("#1A1A1A"))
        }

        launcherHeaderSection.addView(clockView)
        launcherHeaderSection.addView(dateView)
        launcherHeaderSection.addView(headerDivider)
        root.addView(launcherHeaderSection)

        // Permission Warning Container
        permissionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 16, 0, 0)
        }
        root.addView(permissionBox)

        // Section Label
        listHeader = TextView(this).apply {
            text = "SELECT APPS TO BLOCK IN FOCUS MODE"
            setTextColor(Color.parseColor("#777777"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.12f
            setPadding(0, 28, 0, 14)
        }
        root.addView(listHeader)

        // Search Bar (active in both Basic and Focus modes)
        searchInput = EditText(this).apply {
            hint = "Search apps..."
            setHintTextColor(Color.parseColor("#555555"))
            setTextColor(Color.WHITE)
            textSize = 15f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(32, 22, 32, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0C0C0C"))
                setStroke(2, Color.parseColor("#242424"))
                cornerRadius = 14f
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    renderCurrentList()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
            setOnEditorActionListener { v, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideKeyboard(v)
                    true
                } else {
                    false
                }
            }
        }
        root.addView(searchInput)

        // Scrollable App List
        appScrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 14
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
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
            setTextColor(Color.parseColor("#BBBBBB"))
            setPadding(32, 26, 32, 26)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0D0D0D"))
                setStroke(2, Color.parseColor("#262626"))
                cornerRadius = 12f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 14
            }
            setOnClickListener { toggleMode() }
        }
        root.addView(bottomToggleButton)

        setContentView(root)

        refreshUi()
        loadInstalledAppsAsync()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::appScrollView.isInitialized) {
            appScrollView.scrollTo(0, 0)
        }
        if (::searchInput.isInitialized && Prefs.isFocusMode(this)) {
            searchInput.setText("")
            hideKeyboard(searchInput)
        }
    }

    override fun onResume() {
        super.onResume()
        blockedSet = Prefs.getBlockedApps(this).toMutableSet()
        refreshUi()
        loadInstalledAppsAsync()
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
        searchInput.setText("")
        hideKeyboard(searchInput)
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
            appTitle.text = "FOCUS MODE"
            basicHeaderSection.visibility = View.GONE
            launcherHeaderSection.visibility = View.VISIBLE
            bottomToggleButton.visibility = View.VISIBLE
            searchInput.hint = "Search allowed apps..."
            listHeader.text = "ALLOWED APPS"
            listHeader.setPadding(0, 8, 0, 12)
        } else {
            appTitle.text = "MINIMAL PHONE"
            basicHeaderSection.visibility = View.VISIBLE
            launcherHeaderSection.visibility = View.GONE
            bottomToggleButton.visibility = View.GONE

            modeStatusText.text = "MODE: BASIC"
            toggleModeButton.text = "SWITCH TO FOCUS MODE"
            toggleModeButton.setBackgroundColor(Color.WHITE)
            toggleModeButton.setTextColor(Color.BLACK)

            searchInput.hint = "Search apps to block..."
            listHeader.text = "SELECT APPS TO BLOCK IN FOCUS MODE"
            listHeader.setPadding(0, 28, 0, 14)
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

        if (!isFocus && !Prefs.isAccessibilityServiceEnabled(this)) {
            permissionBox.addView(makePermissionButton("3. Enable Instant Home Guard (Recommended)") {
                openAccessibilitySettings()
            })
        }

        if (!isFocus &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionBox.addView(makePermissionButton("4. Allow Notifications (Keeps Service Alive)") {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    200
                )
            })
        }
    }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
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
            setPadding(32, 22, 32, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#141414"))
                setStroke(2, Color.parseColor("#444444"))
                cornerRadius = 12f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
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

    private fun loadInstalledAppsAsync() {
        val pm = packageManager
        val selfPkg = packageName
        val blockedSnapshot = blockedSet.toSet()

        Thread {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            val items = mutableListOf<AppItem>()
            val seen = mutableSetOf<String>()

            for (info in resolved) {
                val pkg = info.activityInfo.packageName
                if (pkg == selfPkg || seen.contains(pkg)) continue
                seen.add(pkg)
                val label = info.loadLabel(pm)?.toString() ?: pkg
                items.add(AppItem(label, pkg))
            }

            val sorted = items.sortedWith(
                compareByDescending<AppItem> { blockedSnapshot.contains(it.packageName) }
                    .thenBy { it.label.lowercase() }
            )

            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    allApps = sorted
                    renderCurrentList()
                }
            }
        }.start()
    }

    private fun renderCurrentList() {
        val query = searchInput.text?.toString()?.trim() ?: ""
        if (Prefs.isFocusMode(this)) {
            renderAllowedLauncherApps(query)
        } else {
            renderSelectableAppList(query)
        }
    }

    private fun renderAllowedLauncherApps(query: String) {
        appListContainer.removeAllViews()
        val allowedApps = allApps
            .filter { !blockedSet.contains(it.packageName) }
            .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
            .sortedBy { it.label.lowercase() }

        if (allowedApps.isEmpty()) {
            val emptyView = TextView(this).apply {
                text = if (query.isBlank()) {
                    "All apps are hidden.\nSwitch to Basic Mode to allow apps."
                } else {
                    "No allowed apps matching \"$query\"."
                }
                setTextColor(Color.parseColor("#666666"))
                textSize = 15f
                setPadding(8, 28, 8, 28)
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
                textSize = 20f
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                setPadding(12, 24, 12, 24)
                isClickable = true
                isFocusable = true
                if (hasRipple) {
                    setBackgroundResource(rippleValue.resourceId)
                }
                setOnClickListener {
                    hideKeyboard(searchInput)
                    launchApp(app)
                }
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
                setPadding(16, 22, 16, 22)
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

    private fun hideKeyboard(view: View) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun showHyperOsDialog() {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Redmi Note 14 Pro (HyperOS) Setup")
            .setMessage(
                "To prevent HyperOS from closing Focus Mode in the background:\n\n" +
                "1. Long-press the Focus app icon -> App info.\n" +
                "2. Enable 'Autostart'.\n" +
                "3. Open 'Battery saver' -> select 'No restrictions'.\n" +
                "4. Open 'Other permissions' -> allow 'Display pop-up windows while running in the background'.\n" +
                "5. Enable 'Focus Mode Guard' in Accessibility Settings for instant Home-button lock."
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
