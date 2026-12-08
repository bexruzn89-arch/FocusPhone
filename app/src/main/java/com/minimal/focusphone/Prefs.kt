package com.minimal.focusphone

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils

object Prefs {
    private const val PREF_NAME = "focus_phone_prefs"
    private const val KEY_FOCUS_MODE = "is_focus_mode"
    private const val KEY_BLOCKED_APPS = "blocked_packages"

    fun isFocusMode(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FOCUS_MODE, false)
    }

    fun setFocusMode(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FOCUS_MODE, enabled)
            .apply()
    }

    fun getBlockedApps(context: Context): Set<String> {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_BLOCKED_APPS, emptySet())
            ?.toSet() ?: emptySet()
    }

    fun setBlockedApps(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_BLOCKED_APPS, packages)
            .apply()
    }

    /** Returns package names of all other installed Home launchers on the device. */
    fun getOtherLauncherPackages(context: Context): Set<String> {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.queryIntentActivities(homeIntent, 0)
        val selfPkg = context.packageName
        return resolved
            .mapNotNull { it.activityInfo?.packageName }
            .filter { it != selfPkg && it != "com.android.settings" && it != "android" }
            .toSet()
    }

    /** Checks whether FocusAccessibilityService is enabled in Android Accessibility Settings. */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, FocusAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}
