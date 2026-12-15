package app.nudge.tutor.history

import app.nudge.tutor.tutor.Role
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.KeyGenerator

class HistoryCodecTest {
    private val record = SessionRecord(
        id = "20261214-abcdef12",
        startedAt = 1_000,
        updatedAt = 5_000,
        messages = listOf(
            StoredMessage(Role.STUDENT, "", 1_000, listOf(StoredImage("img-1.bin", "data:image/jpeg;base64,AA=="))),
            StoredMessage(Role.STUDENT, "Perché la derivata di x² è 2x?\nGrazie", 2_000),
            StoredMessage(Role.TUTOR, "Prova a usare la definizione di limite.", 3_000),
            StoredMessage(Role.TUTOR, "", 4_000, error = "NETWORK"),
        ),
    )

    @Test
    fun jsonRoundTrip() {
        val back = HistoryCodec.fromJson(HistoryCodec.toJson(record))
        assertEquals(record, back)
    }

    @Test
    fun summaryUsesFirstWrittenQuestion() {
        val summary = HistoryCodec.summary(record)
        assertEquals("Perché la derivata di x² è 2x?", summary.title)
        assertEquals(2, summary.questions)
        assertEquals(1, summary.images)
        assertEquals(summary, HistoryCodec.summariesFromJson(HistoryCodec.summariesToJson(listOf(summary))).single())
    }

    @Test
    fun longTitlesAreCutOnAWord() {
        val title = HistoryCodec.title("parola ".repeat(30))
        assertTrue(title.endsWith("…"))
        assertTrue(title.length <= HistoryCodec.TITLE_LENGTH + 1)
        assertFalse(title.contains("parol…"))
    }

    @Test
    fun searchIgnoresCaseAndAccents() {
        assertTrue(HistoryCodec.matches(record, "perche DERIVATA"))
        assertTrue(HistoryCodec.matches(record, "limite"))
        assertFalse(HistoryCodec.matches(record, "integrale"))
        assertTrue(HistoryCodec.matches(record, "  "))
    }

    @Test
    fun retention() {
        val day = 24L * 60 * 60 * 1000
        val old = HistoryCodec.summary(record.copy(id = "old-session", updatedAt = 0))
        val fresh = HistoryCodec.summary(record.copy(id = "new-session", updatedAt = 89 * day))
        assertEquals(listOf("old-session"), HistoryCodec.expired(listOf(old, fresh), 91 * day, 90))
        assertEquals(emptyList<String>(), HistoryCodec.expired(listOf(old, fresh), 91 * day, 0))
    }

    @Test
    fun imageNamesFollowContent() {
        val a = HistoryCodec.imageFileName(byteArrayOf(1, 2, 3))
        assertEquals(a, HistoryCodec.imageFileName(byteArrayOf(1, 2, 3)))
        assertNotEquals(a, HistoryCodec.imageFileName(byteArrayOf(1, 2, 4)))
        assertTrue(a.matches(Regex("img-[0-9a-f]{24}\\.bin")))
    }

    @Test
    fun ids() {
        assertTrue(HistoryCodec.isValidId("20261214-abcdef12"))
        assertFalse(HistoryCodec.isValidId("../etc"))
        assertFalse(HistoryCodec.isValidId("short"))
    }

    @Test
    fun transcript() {
        val text = HistoryCodec.transcript(record, "Studente", "Tutor", "Immagine") { "t$it" }
        assertTrue(text.startsWith("t1000\n\nStudente (t1000):\n[Immagine × 1]\n"))
        assertTrue(text.contains("Tutor (t3000):\nProva a usare la definizione di limite.\n"))
    }

    @Test
    fun encryptionRoundTripAndTamperDetection() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val aes = AesGcm(key)
        val plain = "ciao".toByteArray()
        val sealed = aes.encrypt(plain)
        assertArrayEquals(plain, aes.decrypt(sealed))
        assertNotEquals(sealed.toList(), aes.encrypt(plain).toList())
        sealed[sealed.size - 1] = (sealed[sealed.size - 1] + 1).toByte()
        try {
            aes.decrypt(sealed)
            fail("tampered data must not decrypt")
        } catch (expected: Exception) {
        }
    }
}
