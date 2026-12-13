package ru.centertv.app

import android.content.Context

object ThemePrefs {

    private const val PREFS = "centertv"
    private const val KEY_MY3 = "my3_enabled"
    private const val KEY_ART_PULSE = "art_pulse_enabled"

    fun isMy3(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MY3, false)

    fun setMy3(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MY3, enabled).apply()
    }

    fun isArtPulseEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ART_PULSE, true)

    fun setArtPulseEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ART_PULSE, enabled).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
