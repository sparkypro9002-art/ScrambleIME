package com.scramble.ime

import java.security.SecureRandom

/**
 * Cryptographically shuffles keyboard key layouts using [SecureRandom] and Fisher-Yates.
 *
 * Main mode contains 36 unique keys (`0-9`, `a-z`; or `A-Z` when shifted), fitting a 4x9 grid.
 *
 * Symbols mode preserves all 39 specified characters without dropping any password character:
 * 10 digits (`0-9`) + 28 punctuation symbols (`!@#$%^&*()-_=+[]{}|;:',.<>?/`) + 1 space (`' '`).
 */
class KeyShuffler(
    private val random: SecureRandom = SecureRandom()
) {
    fun shuffleAlphanumeric(uppercase: Boolean = false): List<Char> {
        val source = if (uppercase) ALPHANUMERIC_UPPER_KEYS else ALPHANUMERIC_LOWER_KEYS
        return fisherYatesShuffle(source)
    }

    fun shuffleSymbols(): List<Char> = fisherYatesShuffle(SYMBOL_KEYS)

    private fun fisherYatesShuffle(source: List<Char>): List<Char> {
        val result = source.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = result[i]
            result[i] = result[j]
            result[j] = tmp
        }
        return result
    }

    companion object {
        val ALPHANUMERIC_LOWER_KEYS: List<Char> =
            ("0123456789" + "abcdefghijklmnopqrstuvwxyz").toList()

        val ALPHANUMERIC_UPPER_KEYS: List<Char> =
            ("0123456789" + "ABCDEFGHIJKLMNOPQRSTUVWXYZ").toList()

        val SYMBOL_KEYS: List<Char> =
            ("0123456789" + "!@#$%^&*()-_=+[]{}|;:',.<>?/" + " ").toList()
    }
}
