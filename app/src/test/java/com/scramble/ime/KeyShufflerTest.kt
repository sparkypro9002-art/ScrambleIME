package com.scramble.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class KeyShufflerTest {

    private val shuffler = KeyShuffler()

    @Test
    fun shuffleAlphanumeric_preservesAll36LowercaseKeysWithNoDuplicatesOrMissing() {
        val result = shuffler.shuffleAlphanumeric(uppercase = false)

        assertEquals(36, result.size)
        assertEquals(36, result.toSet().size)
        assertEquals(KeyShuffler.ALPHANUMERIC_LOWER_KEYS.toSet(), result.toSet())
    }

    @Test
    fun shuffleAlphanumeric_preservesAll36UppercaseKeysWithNoDuplicatesOrMissing() {
        val result = shuffler.shuffleAlphanumeric(uppercase = true)

        assertEquals(36, result.size)
        assertEquals(36, result.toSet().size)
        assertEquals(KeyShuffler.ALPHANUMERIC_UPPER_KEYS.toSet(), result.toSet())
    }

    @Test
    fun shuffleSymbols_preservesAllSymbolModeKeysWithNoDuplicatesOrMissing() {
        val expected = ("0123456789" + "!@#$%^&*()-_=+[]{}|;:',.<>?/" + " ").toList()
        val result = shuffler.shuffleSymbols()

        assertEquals(expected.size, result.size)
        assertEquals(expected.size, result.toSet().size)
        assertEquals(expected.toSet(), result.toSet())
    }

    @Test
    fun consecutiveAlphanumericShuffles_produceDistinctLayouts() {
        val first = shuffler.shuffleAlphanumeric()
        val second = shuffler.shuffleAlphanumeric()

        assertNotEquals(first, second)
    }

    @Test
    fun consecutiveSymbolShuffles_produceDistinctLayouts() {
        val first = shuffler.shuffleSymbols()
        val second = shuffler.shuffleSymbols()

        assertNotEquals(first, second)
    }
}
