package com.scramble.ime

import android.content.Context
import android.content.SharedPreferences

/**
 * Device-protected SharedPreferences wrapper so the persistent fixed scramble layout
 * remains safely readable during Direct Boot (on the lock screen before first unlock).
 */
object ImePrefs {
    private const val PREFS_NAME = "scramble_ime_prefs"
    private const val KEY_FIXED_DIGITS = "fixed_digits"
    private const val KEY_FIXED_LETTERS = "fixed_letters"
    private const val KEY_FIXED_SYMBOLS = "fixed_symbols"

    private val shuffler = KeyShuffler()

    private fun prefs(context: Context): SharedPreferences {
        val deviceProtectedContext = context.createDeviceProtectedStorageContext()
        return deviceProtectedContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun storage(context: Context): LayoutStorage {
        val sharedPrefs = prefs(context)
        return object : LayoutStorage {
            override fun read(): FixedLayout? {
                val digits = sharedPrefs.getString(KEY_FIXED_DIGITS, null) ?: return null
                val letters = sharedPrefs.getString(KEY_FIXED_LETTERS, null) ?: return null
                val symbols = sharedPrefs.getString(KEY_FIXED_SYMBOLS, null) ?: return null
                return FixedLayout(digits = digits, letters = letters, symbols = symbols)
            }

            override fun write(layout: FixedLayout) {
                sharedPrefs.edit()
                    .putString(KEY_FIXED_DIGITS, layout.digits)
                    .putString(KEY_FIXED_LETTERS, layout.letters)
                    .putString(KEY_FIXED_SYMBOLS, layout.symbols)
                    .apply()
            }
        }
    }

    fun loadOrCreateLayout(context: Context): FixedLayout =
        shuffler.loadOrCreate(storage(context))

    fun regenerateLayout(context: Context): FixedLayout =
        shuffler.regenerate(storage(context))
}
