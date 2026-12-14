package app.nudge.tutor.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {
    private fun it(tex: String) = SpeechText.formula(tex, "it")

    @Test
    fun powersAndFractions() {
        assertEquals("x al quadrato meno 5 x più 6 uguale 0", it("x^2 - 5x + 6 = 0"))
        assertEquals("a fratto b", it("\\frac{a}{b}"))
        assertEquals("x elevato alla n più 1", it("x^{n+1}"))
        assertEquals("1 fratto 2 per 3 al cubo", it("\\frac{1}{2} \\cdot 3^3"))
    }

    @Test
    fun rootsAndSymbols() {
        assertEquals("radice quadrata di b al quadrato meno 4 a c", it("\\sqrt{b^2-4ac}"))
        assertEquals("x uguale meno b più o meno radice quadrata di delta fratto 2 a", it("x = \\frac{-b \\pm \\sqrt{\\Delta}}{2a}"))
        assertEquals("x 1 minore o uguale a pi greco", it("x_1 \\leq \\pi"))
        assertEquals("radice 3 di 8", it("\\sqrt[3]{8}"))
        assertEquals("seno di x", it("\\sin x"))
    }

    @Test
    fun english() {
        assertEquals("x squared plus 1 over 2", SpeechText.formula("x^2 + \\frac{1}{2}", "en"))
    }

    @Test
    fun markdownAnswer() {
        val answer = "Ok! **Primo passo**: risolvi \$x^2 = 9\$.\n\n1. Fai la radice\n2. Scrivi \$\$x = \\pm 3\$\$"
        assertEquals(
            "Ok! Primo passo: risolvi x al quadrato uguale 9 .\n1. Fai la radice\n2. Scrivi x uguale più o meno 3",
            SpeechText.fromMarkdown(answer, "it"),
        )
    }

    @Test
    fun dollarAmountsAreNotFormulas() {
        assertEquals("Costa 5\$ o 10\$?", SpeechText.fromMarkdown("Costa 5\$ o 10\$?", "it"))
    }

    @Test
    fun chunksSplitAtSentenceEndsWithinLimit() {
        val text = (1..50).joinToString(" ") { "Frase numero $it." }
        val parts = SpeechText.chunks(text, 100)
        assertTrue(parts.size > 1)
        parts.forEach { assertTrue(it, it.length <= 100) }
        parts.dropLast(1).forEach { assertTrue(it, it.endsWith(".")) }
        assertEquals(text, parts.joinToString(" "))
    }

    @Test
    fun chunksCutLongWordsAtLimit() {
        val parts = SpeechText.chunks("a".repeat(250), 100)
        assertEquals(listOf(100, 100, 50), parts.map { it.length })
        assertEquals(emptyList<String>(), SpeechText.chunks("   ", 100))
    }
}
