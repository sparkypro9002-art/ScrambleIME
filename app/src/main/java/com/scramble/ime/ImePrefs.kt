package com.scramble.ime

import android.content.Context
import android.content.SharedPreferences

/**
 * Device-protected SharedPreferences wrapper so preferences remain safely accessible
 * during Direct Boot (on the lock screen before first unlock).
 */
object ImePrefs {
    private const val PREFS_NAME = "scramble_ime_prefs"
    private const val KEY_SHUFFLE_ON_EVERY_TAP = "shuffle_on_every_tap"

    private fun prefs(context: Context): SharedPreferences {
        val deviceProtectedContext = context.createDeviceProtectedStorageContext()
        return deviceProtectedContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isShuffleOnEveryTap(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHUFFLE_ON_EVERY_TAP, true)

    fun setShuffleOnEveryTap(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHUFFLE_ON_EVERY_TAP, enabled).apply()
    }
}
