package com.minimal.focusphone

import android.Manifest
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    data class AppItem(
        val label: String,
        val packageName: String
    )

    private lateinit var modeStatusText: TextView
    private lateinit var toggleModeButton: Button
    private lateinit var permissionBox: LinearLayout
    private lateinit var appListContainer: LinearLayout
    private lateinit var searchInput: EditText

    private var allApps: List<AppItem> = emptyList()
    private var blockedSet: MutableSet<String> = mutableSetOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        blockedSet = Prefs.getBlockedApps(this).toMutableSet()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(48, 64, 48, 32)
        }

        // Header Row
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 24)
        }

        val appTitle = TextView(this).apply {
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

        // Current Mode Display
        modeStatusText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 8, 0, 28)
        }
        root.addView(modeStatusText)

        // Big Toggle Button
        toggleModeButton = Button(this).apply {
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(32, 36, 32, 36)
            setOnClickListener { toggleMode() }
        }
        root.addView(toggleModeButton)

        // Permission Warning Container
        permissionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 32, 0, 0)
        }
        root.addView(permissionBox)

        // Section Label
        val listHeader = TextView(this).apply {
            text = "SELECT APPS TO BLOCK IN FOCUS MODE"
            setTextColor(Color.parseColor("#777777"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
            setPadding(0, 48, 0, 16)
        }
        root.addView(listHeader)

        // Search Bar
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
                    renderAppList(s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        root.addView(searchInput)

        // Scrollable App List
        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 20
            }
        }

        appListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(appListContainer)
        root.addView(scrollView)

        setContentView(root)

        loadInstalledApps()
        refreshUi()
    }

    override fun onResume() {
        super.onResume()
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
            modeStatusText.text = "MODE: FOCUS (ACTIVE)"
            toggleModeButton.text = "SWITCH TO BASIC MODE"
            toggleModeButton.setBackgroundColor(Color.parseColor("#1A1A1A"))
            toggleModeButton.setTextColor(Color.WHITE)
        } else {
            modeStatusText.text = "MODE: BASIC"
            toggleModeButton.text = "SWITCH TO FOCUS MODE"
            toggleModeButton.setBackgroundColor(Color.WHITE)
            toggleModeButton.setTextColor(Color.BLACK)
        }

        renderPermissions()
    }

    private fun renderPermissions() {
        permissionBox.removeAllViews()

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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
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
        renderAppList("")
    }

    private fun renderAppList(query: String) {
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
                buttonTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            }

            val nameText = TextView(this).apply {
                text = app.label
                setTextColor(if (checkBox.isChecked) Color.WHITE else Color.parseColor("#AAAAAA"))
                textSize = 16f
                setPadding(24, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val toggleAction = {
                val newState = !checkBox.isChecked
                checkBox.isChecked = newState
                if (newState) {
                    blockedSet.add(app.packageName)
                    nameText.setTextColor(Color.WHITE)
                } else {
                    blockedSet.remove(app.packageName)
                    nameText.setTextColor(Color.parseColor("#AAAAAA"))
                }
                Prefs.setBlockedApps(this, blockedSet)
            }

            checkBox.setOnClickListener {
                if (checkBox.isChecked) {
                    blockedSet.add(app.packageName)
                    nameText.setTextColor(Color.WHITE)
                } else {
                    blockedSet.remove(app.packageName)
                    nameText.setTextColor(Color.parseColor("#AAAAAA"))
                }
                Prefs.setBlockedApps(this, blockedSet)
            }

            row.setOnClickListener { toggleAction() }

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
