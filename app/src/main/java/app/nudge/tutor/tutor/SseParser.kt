package app.nudge.tutor.tutor

/** One Server-Sent Event: its name and its (joined) data lines. */
data class SseEvent(val name: String, val data: String)

/**
 * Minimal Server-Sent Events parser: feed it the response line by line; it returns an event
 * each time a blank line ends one. Handles `event:`, multi-line `data:` and comments.
 */
class SseParser {
    private var name = "message"
    private val data = StringBuilder()
    private var hasData = false

    fun feed(line: String): SseEvent? {
        if (line.isEmpty()) {
            if (!hasData) {
                name = "message"
                return null
            }
            val event = SseEvent(name, data.toString())
            name = "message"
            data.clear()
            hasData = false
            return event
        }
        if (line.startsWith(":")) return null
        val colon = line.indexOf(':')
        val field = if (colon == -1) line else line.substring(0, colon)
        var value = if (colon == -1) "" else line.substring(colon + 1)
        if (value.startsWith(" ")) value = value.substring(1)
        when (field) {
            "event" -> name = value
            "data" -> {
                if (hasData) data.append('\n')
                data.append(value)
                hasData = true
            }
        }
        return null
    }
}
