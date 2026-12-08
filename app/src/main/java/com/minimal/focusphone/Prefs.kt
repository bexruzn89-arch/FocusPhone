package com.minimal.focusphone

import android.content.Context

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
}
