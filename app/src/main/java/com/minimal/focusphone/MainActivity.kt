package com.minimal.focusphone

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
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
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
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

    private enum class BasicTab { APPS, TODOS }

    // Shared header
    private lateinit var appTitle: TextView

    // Basic mode views
    private lateinit var basicContainer: LinearLayout
    private lateinit var modeStatusText: TextView
    private lateinit var toggleModeButton: Button
    private lateinit var permissionBox: LinearLayout
    private lateinit var basicTabApps: TextView
    private lateinit var basicTabTodos: TextView
    private lateinit var basicAppsSection: LinearLayout
    private lateinit var basicTodosSection: LinearLayout
    private lateinit var basicSearchInput: EditText
    private lateinit var basicAppListContainer: LinearLayout
    private lateinit var todoInput: EditText
    private lateinit var basicTodoListContainer: LinearLayout

    // Focus mode views (swipeable 2-page launcher)
    private lateinit var focusContainer: LinearLayout
    private lateinit var focusPageTabApps: TextView
    private lateinit var focusPageTabTodos: TextView
    private lateinit var focusPager: HorizontalScrollView
    private lateinit var focusPermissionBox: LinearLayout
    private lateinit var focusSearchInput: EditText
    private lateinit var focusAppScrollView: ScrollView
    private lateinit var focusAppListContainer: LinearLayout
    private lateinit var focusTodoCountText: TextView
    private lateinit var focusTodoListContainer: LinearLayout
    private lateinit var bottomToggleButton: Button

    private var allApps: List<AppItem> = emptyList()
    private var blockedSet: MutableSet<String> = mutableSetOf()
    private var todos: MutableList<TodoItem> = mutableListOf()
    private var currentBasicTab: BasicTab = BasicTab.APPS
    private var currentFocusPage: Int = 0
    private var pageWidth: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.setBackgroundColor(Color.BLACK)

        pageWidth = resources.displayMetrics.widthPixels

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (Prefs.isFocusMode(this@MainActivity)) {
                    when {
                        currentFocusPage != 0 -> snapFocusPage(0)
                        !focusSearchInput.text.isNullOrEmpty() -> focusSearchInput.setText("")
                        else -> focusAppScrollView.smoothScrollTo(0, 0)
                    }
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        blockedSet = Prefs.getBlockedApps(this).toMutableSet()
        todos = Prefs.getTodos(this).toMutableList()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }

        // Top Header Row (shared)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(48, 52, 48, 16)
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

        basicContainer = buildBasicContainer()
        focusContainer = buildFocusContainer()

        root.addView(basicContainer)
        root.addView(focusContainer)

        setContentView(root)

        refreshUi()
        loadInstalledAppsAsync()
    }

    private fun buildBasicContainer(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 0, 48, 28)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        modeStatusText = TextView(this).apply {
            text = "MODE: BASIC"
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 4, 0, 20)
        }
        container.addView(modeStatusText)

        toggleModeButton = Button(this).apply {
            text = "SWITCH TO FOCUS MODE"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.06f
            setBackgroundColor(Color.WHITE)
            setTextColor(Color.BLACK)
            setPadding(32, 32, 32, 32)
            setOnClickListener { toggleMode() }
        }
        container.addView(toggleModeButton)

        permissionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 16, 0, 0)
        }
        container.addView(permissionBox)

        // Basic Mode Tabs: Apps vs To-Do
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 22, 0, 14)
        }

        basicTabApps = TextView(this).apply {
            text = "APPS TO BLOCK"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 20)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 8
            }
            setOnClickListener {
                currentBasicTab = BasicTab.APPS
                refreshBasicTabs()
            }
        }

        basicTabTodos = TextView(this).apply {
            text = "TO-DO LIST"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.1f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 20)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
            }
            setOnClickListener {
                currentBasicTab = BasicTab.TODOS
                refreshBasicTabs()
            }
        }

        tabRow.addView(basicTabApps)
        tabRow.addView(basicTabTodos)
        container.addView(tabRow)

        // Apps Section
        basicAppsSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        basicSearchInput = makeSearchEditText("Search apps to block...") {
            renderSelectableAppList(basicSearchInput.text?.toString()?.trim() ?: "")
        }
        basicAppsSection.addView(basicSearchInput)

        val appsScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 14
            }
            isVerticalScrollBarEnabled = false
        }
        basicAppListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        appsScroll.addView(basicAppListContainer)
        basicAppsSection.addView(appsScroll)
        container.addView(basicAppsSection)

        // To-Do Section
        basicTodosSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        todoInput = EditText(this).apply {
            hint = "Add task for Focus Mode..."
            setHintTextColor(Color.parseColor("#555555"))
            setTextColor(Color.WHITE)
            textSize = 15f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_DONE
            setPadding(28, 22, 28, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0C0C0C"))
                setStroke(2, Color.parseColor("#242424"))
                cornerRadius = 14f
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    addTodoFromInput()
                    true
                } else {
                    false
                }
            }
        }

        val addTodoBtn = Button(this).apply {
            text = "ADD"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
            setPadding(28, 22, 28, 22)
            setOnClickListener { addTodoFromInput() }
        }

        addRow.addView(todoInput)
        addRow.addView(addTodoBtn)
        basicTodosSection.addView(addRow)

        val todoScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 14
            }
            isVerticalScrollBarEnabled = false
        }
        basicTodoListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        todoScroll.addView(basicTodoListContainer)
        basicTodosSection.addView(todoScroll)
        container.addView(basicTodosSection)

        return container
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildFocusContainer(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        // Subtle Page Switcher Indicator
        val pageTabsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(48, 0, 48, 8)
        }

        focusPageTabApps = TextView(this).apply {
            text = "APPS"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
            setPadding(0, 6, 28, 6)
            setOnClickListener { snapFocusPage(0) }
        }

        focusPageTabTodos = TextView(this).apply {
            text = "TO-DO"
            textSize = 11f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
            setPadding(0, 6, 20, 6)
            setOnClickListener { snapFocusPage(1) }
        }

        pageTabsRow.addView(focusPageTabApps)
        pageTabsRow.addView(focusPageTabTodos)
        container.addView(pageTabsRow)

        // Horizontal 2-Page Swipe Container
        focusPager = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        var downX = 0f
        focusPager.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = event.x - downX
                    val targetPage = when {
                        dx < -pageWidth * 0.15f -> 1
                        dx > pageWidth * 0.15f -> 0
                        focusPager.scrollX >= pageWidth / 2 -> 1
                        else -> 0
                    }
                    focusPager.post { snapFocusPage(targetPage) }
                }
            }
            false
        }

        val pagesTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Page 0: Launcher (Clock + Search + Allowed Apps)
        val appsPage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 8, 48, 12)
            layoutParams = LinearLayout.LayoutParams(
                pageWidth,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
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
            setPadding(4, 4, 0, 20)
        }

        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
            setBackgroundColor(Color.parseColor("#1A1A1A"))
        }

        appsPage.addView(clockView)
        appsPage.addView(dateView)
        appsPage.addView(divider)

        focusPermissionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 12, 0, 0)
        }
        appsPage.addView(focusPermissionBox)

        focusSearchInput = makeSearchEditText("Search allowed apps...") {
            renderAllowedLauncherApps(focusSearchInput.text?.toString()?.trim() ?: "")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16
            }
        }
        appsPage.addView(focusSearchInput)

        focusAppScrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 12
            }
            isVerticalScrollBarEnabled = false
        }
        focusAppListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        focusAppScrollView.addView(focusAppListContainer)
        appsPage.addView(focusAppScrollView)

        // Page 1: Focus To-Do List
        val todoPage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 12)
            layoutParams = LinearLayout.LayoutParams(
                pageWidth,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        val todoTitle = TextView(this).apply {
            text = "TO-DO LIST"
            setTextColor(Color.WHITE)
            textSize = 28f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }

        focusTodoCountText = TextView(this).apply {
            setTextColor(Color.parseColor("#777777"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.14f
            setPadding(2, 6, 0, 20)
        }

        val todoDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
            setBackgroundColor(Color.parseColor("#1A1A1A"))
        }

        todoPage.addView(todoTitle)
        todoPage.addView(focusTodoCountText)
        todoPage.addView(todoDivider)

        val focusTodoScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = 12
            }
            isVerticalScrollBarEnabled = false
        }
        focusTodoListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        focusTodoScroll.addView(focusTodoListContainer)
        todoPage.addView(focusTodoScroll)

        pagesTrack.addView(appsPage)
        pagesTrack.addView(todoPage)
        focusPager.addView(pagesTrack)
        container.addView(focusPager)

        // Minimalist Bottom Toggle Button
        bottomToggleButton = Button(this).apply {
            text = "SWITCH TO BASIC MODE"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.08f
            setTextColor(Color.parseColor("#BBBBBB"))
            setPadding(32, 24, 32, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0D0D0D"))
                setStroke(2, Color.parseColor("#262626"))
                cornerRadius = 12f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(48, 8, 48, 28)
            }
            setOnClickListener { toggleMode() }
        }
        container.addView(bottomToggleButton)

        return container
    }

    private fun makeSearchEditText(hintText: String, onTextChangedAction: () -> Unit): EditText {
        return EditText(this).apply {
            hint = hintText
            setHintTextColor(Color.parseColor("#555555"))
            setTextColor(Color.WHITE)
            textSize = 15f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(30, 20, 30, 20)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0C0C0C"))
                setStroke(2, Color.parseColor("#242424"))
                cornerRadius = 14f
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    onTextChangedAction()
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
    }

    private fun snapFocusPage(page: Int) {
        currentFocusPage = page.coerceIn(0, 1)
        focusPager.smoothScrollTo(currentFocusPage * pageWidth, 0)
        hideKeyboard(focusSearchInput)
        updateFocusPageIndicators()
    }

    private fun updateFocusPageIndicators() {
        focusPageTabApps.setTextColor(
            if (currentFocusPage == 0) Color.WHITE else Color.parseColor("#555555")
        )
        focusPageTabTodos.setTextColor(
            if (currentFocusPage == 1) Color.WHITE else Color.parseColor("#555555")
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (Prefs.isFocusMode(this)) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
            if (::focusSearchInput.isInitialized) {
                focusSearchInput.setText("")
                hideKeyboard(focusSearchInput)
            }
            if (::focusAppScrollView.isInitialized) {
                focusAppScrollView.scrollTo(0, 0)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        blockedSet = Prefs.getBlockedApps(this).toMutableSet()
        todos = Prefs.getTodos(this).toMutableList()
        refreshUi()
        loadInstalledAppsAsync()
        if (Prefs.isFocusMode(this) && hasAllRequiredPermissions()) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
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
        basicSearchInput.setText("")
        focusSearchInput.setText("")
        hideKeyboard(focusSearchInput)
        currentFocusPage = 0
        focusPager.scrollTo(0, 0)
        focusAppScrollView.scrollTo(0, 0)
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
            basicContainer.visibility = View.GONE
            focusContainer.visibility = View.VISIBLE
            updateFocusPageIndicators()
            renderPermissions(focusPermissionBox, isFocus = true)
            renderAllowedLauncherApps(focusSearchInput.text?.toString()?.trim() ?: "")
            renderTodoList(focusTodoListContainer, allowDelete = false)
        } else {
            appTitle.text = "MINIMAL PHONE"
            basicContainer.visibility = View.VISIBLE
            focusContainer.visibility = View.GONE
            renderPermissions(permissionBox, isFocus = false)
            refreshBasicTabs()
        }
    }

    private fun refreshBasicTabs() {
        val appsSelected = currentBasicTab == BasicTab.APPS
        basicAppsSection.visibility = if (appsSelected) View.VISIBLE else View.GONE
        basicTodosSection.visibility = if (appsSelected) View.GONE else View.VISIBLE

        styleTabButton(basicTabApps, appsSelected)
        styleTabButton(basicTabTodos, !appsSelected)

        if (appsSelected) {
            renderSelectableAppList(basicSearchInput.text?.toString()?.trim() ?: "")
        } else {
            renderTodoList(basicTodoListContainer, allowDelete = true)
        }
    }

    private fun styleTabButton(tab: TextView, selected: Boolean) {
        tab.setTextColor(if (selected) Color.BLACK else Color.parseColor("#999999"))
        tab.background = GradientDrawable().apply {
            setColor(if (selected) Color.WHITE else Color.parseColor("#111111"))
            if (!selected) setStroke(2, Color.parseColor("#242424"))
            cornerRadius = 10f
        }
    }

    private fun renderPermissions(targetBox: LinearLayout, isFocus: Boolean) {
        targetBox.removeAllViews()

        if (!hasUsageStatsPermission()) {
            targetBox.addView(makePermissionButton("1. Grant Usage Access (Required)") {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            })
        }

        if (!Settings.canDrawOverlays(this)) {
            targetBox.addView(makePermissionButton("2. Grant Display Over Other Apps (Required)") {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            })
        }

        if (!isFocus && !Prefs.isAccessibilityServiceEnabled(this)) {
            targetBox.addView(makePermissionButton("3. Enable Instant Home Guard (Recommended)") {
                openAccessibilitySettings()
            })
        }

        if (!isFocus &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            targetBox.addView(makePermissionButton("4. Allow Notifications (Keeps Service Alive)") {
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
            setPadding(28, 20, 28, 20)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#141414"))
                setStroke(2, Color.parseColor("#444444"))
                cornerRadius = 12f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 12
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
                    if (Prefs.isFocusMode(this)) {
                        renderAllowedLauncherApps(focusSearchInput.text?.toString()?.trim() ?: "")
                    } else if (currentBasicTab == BasicTab.APPS) {
                        renderSelectableAppList(basicSearchInput.text?.toString()?.trim() ?: "")
                    }
                }
            }
        }.start()
    }

    private fun renderAllowedLauncherApps(query: String) {
        focusAppListContainer.removeAllViews()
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
            focusAppListContainer.addView(emptyView)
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
                    hideKeyboard(focusSearchInput)
                    launchApp(app)
                }
            }
            focusAppListContainer.addView(appRow)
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
        basicAppListContainer.removeAllViews()
        val filtered = if (query.isBlank()) {
            allApps
        } else {
            allApps.filter { it.label.contains(query, ignoreCase = true) }
        }

        for (app in filtered) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(12, 20, 12, 20)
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
            basicAppListContainer.addView(row)

            val divider = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                setBackgroundColor(Color.parseColor("#181818"))
            }
            basicAppListContainer.addView(divider)
        }
    }

    private fun addTodoFromInput() {
        val text = todoInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        todos.add(0, TodoItem(id = System.currentTimeMillis(), text = text, done = false))
        Prefs.saveTodos(this, todos)
        todoInput.setText("")
        hideKeyboard(todoInput)
        renderTodoList(basicTodoListContainer, allowDelete = true)
    }

    private fun renderTodoList(container: LinearLayout, allowDelete: Boolean) {
        container.removeAllViews()

        val remaining = todos.count { !it.done }
        if (::focusTodoCountText.isInitialized) {
            focusTodoCountText.text = "$remaining LEFT · ${todos.size} TOTAL"
        }

        if (todos.isEmpty()) {
            val emptyView = TextView(this).apply {
                text = if (allowDelete) {
                    "No tasks yet. Add tasks above for Focus Mode."
                } else {
                    "No tasks yet.\nAdd tasks in Basic Mode."
                }
                setTextColor(Color.parseColor("#666666"))
                textSize = 15f
                setPadding(8, 28, 8, 28)
            }
            container.addView(emptyView)
            return
        }

        for (item in todos) {
            container.addView(makeTodoRow(item, allowDelete, container))
            val divider = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                setBackgroundColor(Color.parseColor("#151515"))
            }
            container.addView(divider)
        }
    }

    private fun makeTodoRow(
        item: TodoItem,
        allowDelete: Boolean,
        parentContainer: LinearLayout
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 22, 8, 22)
        }

        val checkBox = CheckBox(this).apply {
            isChecked = item.done
            buttonTintList = ColorStateList.valueOf(
                if (item.done) Color.parseColor("#666666") else Color.WHITE
            )
        }

        val labelView = TextView(this).apply {
            text = item.text
            textSize = if (allowDelete) 16f else 18f
            setPadding(20, 0, 12, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            applyTodoTextStyle(this, item.done)
        }

        val toggleTodo = {
            val idx = todos.indexOfFirst { it.id == item.id }
            if (idx >= 0) {
                val updated = todos[idx].copy(done = !todos[idx].done)
                todos[idx] = updated
                Prefs.saveTodos(this, todos)
                checkBox.isChecked = updated.done
                checkBox.buttonTintList = ColorStateList.valueOf(
                    if (updated.done) Color.parseColor("#666666") else Color.WHITE
                )
                applyTodoTextStyle(labelView, updated.done)
                if (::focusTodoCountText.isInitialized) {
                    val remaining = todos.count { !it.done }
                    focusTodoCountText.text = "$remaining LEFT · ${todos.size} TOTAL"
                }
            }
        }

        checkBox.setOnClickListener { toggleTodo() }
        row.setOnClickListener { toggleTodo() }

        row.addView(checkBox)
        row.addView(labelView)

        if (allowDelete) {
            val deleteBtn = TextView(this).apply {
                text = "×"
                setTextColor(Color.parseColor("#777777"))
                textSize = 22f
                setPadding(24, 4, 12, 4)
                setOnClickListener {
                    todos.removeAll { it.id == item.id }
                    Prefs.saveTodos(this@MainActivity, todos)
                    renderTodoList(parentContainer, allowDelete = true)
                }
            }
            row.addView(deleteBtn)
        }

        return row
    }

    private fun applyTodoTextStyle(textView: TextView, done: Boolean) {
        if (done) {
            textView.setTextColor(Color.parseColor("#555555"))
            textView.paintFlags = textView.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            textView.setTextColor(Color.parseColor("#EAEAEA"))
            textView.paintFlags = textView.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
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
