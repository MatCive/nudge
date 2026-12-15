package app.nudge.tutor.tutor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SseParserTest {
    private fun parse(vararg lines: String): List<SseEvent> {
        val parser = SseParser()
        return lines.mapNotNull { parser.feed(it) }
    }

    @Test
    fun namedEvents() {
        val events = parse("event: meta", "data: {\"model\":\"m\"}", "", "event: delta", "data: {\"text\":\"Ciao\"}", "")
        assertEquals(listOf(SseEvent("meta", "{\"model\":\"m\"}"), SseEvent("delta", "{\"text\":\"Ciao\"}")), events)
    }

    @Test
    fun multiLineDataAndComments() {
        val events = parse(": keep-alive", "data: a", "data: b", "")
        assertEquals(listOf(SseEvent("message", "a\nb")), events)
    }

    @Test
    fun blankLinesWithoutDataProduceNothing() {
        val parser = SseParser()
        assertNull(parser.feed(""))
        assertNull(parser.feed("event: x"))
        assertNull(parser.feed(""))
        assertEquals(SseEvent("message", "1"), parser.feed("data:1").let { parser.feed("") })
    }
}
