package com.scramble.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyShufflerTest {

    private val shuffler = KeyShuffler()

    private class InMemoryLayoutStorage(var saved: FixedLayout? = null) : LayoutStorage {
        var writeCount: Int = 0

        override fun read(): FixedLayout? = saved

        override fun write(layout: FixedLayout) {
            saved = layout
            writeCount++
        }
    }

    @Test
    fun generateFixedLayout_preservesAllDigitsLettersAndSymbolsWithNoDuplicates() {
        val layout = shuffler.generateFixedLayout()

        assertEquals(10, layout.digits.length)
        assertEquals(10, layout.digits.toSet().size)
        assertEquals(KeyShuffler.DIGITS.toSet(), layout.digits.toSet())

        assertEquals(26, layout.letters.length)
        assertEquals(26, layout.letters.toSet().size)
        assertEquals(KeyShuffler.LETTERS_LOWER.toSet(), layout.letters.toSet())

        assertEquals(32, layout.symbols.length)
        assertEquals(32, layout.symbols.toSet().size)
        assertEquals(KeyShuffler.SYMBOLS.toSet(), layout.symbols.toSet())

        assertTrue(KeyShuffler.isValidLayout(layout))
    }

    @Test
    fun generateFixedLayout_containsEveryRequestedAsciiPasswordSymbol() {
        val layout = shuffler.generateFixedLayout()
        val requiredSymbols = "!@#$%^&*()-_=+[]{}|;:',.<>?/~`\"\\"

        val symbolSet = layout.symbols.toSet()
        for (ch in requiredSymbols) {
            assertTrue("Missing symbol: $ch", ch in symbolSet)
        }
    }

    @Test
    fun loadOrCreate_generatesOnceAndPersistsSameLayoutAcrossCalls() {
        val storage = InMemoryLayoutStorage()

        val first = shuffler.loadOrCreate(storage)
        val second = shuffler.loadOrCreate(storage)
        val third = shuffler.loadOrCreate(storage)

        assertEquals(1, storage.writeCount)
        assertEquals(first, second)
        assertEquals(first, third)
        assertTrue(KeyShuffler.isValidLayout(first))
    }

    @Test
    fun loadOrCreate_regeneratesWhenStoredLayoutIsCorrupted() {
        val storage = InMemoryLayoutStorage(
            saved = FixedLayout(
                digits = "0012345678",
                letters = "abc",
                symbols = "!@#"
            )
        )

        val recovered = shuffler.loadOrCreate(storage)

        assertEquals(1, storage.writeCount)
        assertTrue(KeyShuffler.isValidLayout(recovered))
        assertEquals(recovered, storage.saved)
    }

    @Test
    fun regenerate_replacesStoredLayoutWithNewValidDistinctLayout() {
        val storage = InMemoryLayoutStorage()

        val initial = shuffler.loadOrCreate(storage)
        val regenerated = shuffler.regenerate(storage)

        assertEquals(2, storage.writeCount)
        assertTrue(KeyShuffler.isValidLayout(regenerated))
        assertEquals(regenerated, storage.saved)
        assertNotEquals(initial, regenerated)
    }

    @Test
    fun isValidLayout_rejectsDuplicatesAndMissingCharacters() {
        val valid = shuffler.generateFixedLayout()

        assertFalse(KeyShuffler.isValidLayout(valid.copy(digits = "0023456789")))
        assertFalse(KeyShuffler.isValidLayout(valid.copy(digits = "012345678")))
        assertFalse(KeyShuffler.isValidLayout(valid.copy(letters = "a" + valid.letters.drop(1))))
        assertFalse(KeyShuffler.isValidLayout(valid.copy(symbols = valid.symbols.drop(1))))
    }
}
