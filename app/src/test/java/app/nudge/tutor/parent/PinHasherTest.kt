package app.nudge.tutor.parent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    @Test
    fun validPins() {
        assertTrue(PinHasher.isValidPin("1234"))
        assertTrue(PinHasher.isValidPin("12345678"))
        assertFalse(PinHasher.isValidPin("123"))
        assertFalse(PinHasher.isValidPin("123456789"))
        assertFalse(PinHasher.isValidPin("12a4"))
    }

    @Test
    fun hashMatchesOnlyTheSamePin() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("2468", salt)
        assertTrue(PinHasher.matches("2468", salt, hash))
        assertFalse(PinHasher.matches("2469", salt, hash))
        assertFalse(PinHasher.matches("2468", PinHasher.newSalt(), hash))
    }

    @Test
    fun lockoutGrowsAndIsCapped() {
        assertEquals(0, PinHasher.lockoutMillis(4))
        assertEquals(30_000, PinHasher.lockoutMillis(5))
        assertEquals(60_000, PinHasher.lockoutMillis(6))
        assertEquals(15 * 60_000L, PinHasher.lockoutMillis(50))
    }
}
