package app.nudge.tutor.tutor

/** An image the student attached: the JPEG the tutor receives and a small preview for the chat. */
class ChatImage(val id: Long, val jpeg: ByteArray, val thumbnailDataUrl: String)

enum class Role { STUDENT, TUTOR }

enum class MessageState { DONE, STREAMING, ERROR }

data class ChatMessage(
    val id: Long,
    val role: Role,
    val text: String,
    val images: List<ChatImage> = emptyList(),
    val state: MessageState = MessageState.DONE,
    val error: TutorError? = null,
    /** When the message was written (milliseconds since 1970). */
    val at: Long = System.currentTimeMillis(),
)

/** A turn as sent to the proxy: role, text and the indexes of images still included. */
data class OutgoingTurn(val role: Role, val text: String, val images: List<ChatImage>)

object ConversationRules {
    /** The proxy accepts at most this many images in one request (proxy/src/validate.ts). */
    const val MAX_IMAGES = 8

    /** Shown in place of an image that is no longer sent, so the tutor knows there was one. */
    const val DROPPED_IMAGE_NOTE = "[earlier image no longer attached]"

    /**
     * Turns the chat into what the proxy expects: failed or empty tutor answers are skipped,
     * consecutive student messages are merged (e.g. after an error), and only the newest
     * [maxImages] images are kept.
     */
    fun toTurns(messages: List<ChatMessage>, maxImages: Int = MAX_IMAGES): List<OutgoingTurn> {
        val turns = mutableListOf<OutgoingTurn>()
        for (m in messages) {
            if (m.role == Role.TUTOR && (m.state == MessageState.ERROR || m.text.isBlank())) continue
            if (m.role == Role.TUTOR && m.state == MessageState.STREAMING) continue
            val last = turns.lastOrNull()
            if (last != null && last.role == m.role) {
                val text = listOf(last.text, m.text).filter { it.isNotBlank() }.joinToString("\n\n")
                turns[turns.lastIndex] = OutgoingTurn(m.role, text, last.images + m.images)
            } else {
                turns += OutgoingTurn(m.role, m.text, m.images)
            }
        }
        while (turns.firstOrNull()?.role == Role.TUTOR) turns.removeAt(0)
        return dropOldImages(turns, maxImages)
    }

    private fun dropOldImages(turns: List<OutgoingTurn>, maxImages: Int): List<OutgoingTurn> {
        var budget = maxImages
        val keptFromEnd = turns.asReversed().map { turn ->
            if (turn.images.isEmpty()) return@map turn
            val keep = turn.images.takeLast(budget.coerceAtLeast(0))
            budget -= keep.size
            val dropped = turn.images.size - keep.size
            if (dropped == 0) {
                turn
            } else {
                val notes = List(dropped) { DROPPED_IMAGE_NOTE }.joinToString("\n")
                turn.copy(images = keep, text = listOf(notes, turn.text).filter { it.isNotBlank() }.joinToString("\n"))
            }
        }
        return keptFromEnd.asReversed()
    }
}
