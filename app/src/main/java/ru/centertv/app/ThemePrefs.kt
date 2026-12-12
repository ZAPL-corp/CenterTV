package ru.centertv.app

import android.content.Context

object ThemePrefs {

    private const val PREFS = "centertv"
    private const val KEY_MY3 = "my3_enabled"

    fun isMy3(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_MY3, false)

    fun setMy3(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MY3, enabled)
            .apply()
    }
}
