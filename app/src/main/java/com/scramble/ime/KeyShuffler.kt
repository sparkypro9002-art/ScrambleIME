package com.scramble.ime

import java.security.SecureRandom

/**
 * Immutable cryptographically scrambled keyboard layout covering:
 * - 10 digits (`0-9`)
 * - 26 lowercase letters (`a-z`, uppercased when Shift is active)
 * - 32 standard printable ASCII punctuation/symbol characters
 */
data class FixedLayout(
    val digits: String,
    val letters: String,
    val symbols: String
)

/**
 * Abstraction for persisting a [FixedLayout], kept framework-free for pure JVM unit tests.
 */
interface LayoutStorage {
    fun read(): FixedLayout?
    fun write(layout: FixedLayout)
}

/**
 * Generates and persists ONE cryptographically random fixed permutation per character pool
 * using [SecureRandom] and Fisher-Yates. Never auto-reshuffles during typing or input start.
 */
class KeyShuffler(
    private val random: SecureRandom = SecureRandom()
) {
    fun generateFixedLayout(): FixedLayout = FixedLayout(
        digits = shuffleString(DIGITS),
        letters = shuffleString(LETTERS_LOWER),
        symbols = shuffleString(SYMBOLS)
    )

    fun loadOrCreate(storage: LayoutStorage): FixedLayout {
        val existing = storage.read()
        if (existing != null && isValidLayout(existing)) {
            return existing
        }
        val created = generateFixedLayout()
        storage.write(created)
        return created
    }

    fun regenerate(storage: LayoutStorage): FixedLayout {
        val previous = storage.read()
        var next = generateFixedLayout()
        if (previous != null && next == previous) {
            next = generateFixedLayout()
        }
        storage.write(next)
        return next
    }

    private fun shuffleString(source: String): String {
        val chars = source.toCharArray()
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    companion object {
        const val DIGITS: String = "0123456789"
        const val LETTERS_LOWER: String = "abcdefghijklmnopqrstuvwxyz"
        // All 32 printable ASCII punctuation symbols (0x21..0x7E excluding 0-9, A-Z, a-z).
        const val SYMBOLS: String = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"

        private val DIGITS_SET = DIGITS.toSet()
        private val LETTERS_SET = LETTERS_LOWER.toSet()
        private val SYMBOLS_SET = SYMBOLS.toSet()

        fun isValidLayout(layout: FixedLayout): Boolean =
            layout.digits.length == DIGITS.length &&
                layout.digits.toSet() == DIGITS_SET &&
                layout.letters.length == LETTERS_LOWER.length &&
                layout.letters.toSet() == LETTERS_SET &&
                layout.symbols.length == SYMBOLS.length &&
                layout.symbols.toSet() == SYMBOLS_SET
    }
}
