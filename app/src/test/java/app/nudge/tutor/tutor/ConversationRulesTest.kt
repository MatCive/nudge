package app.nudge.tutor.tutor

import org.junit.Assert.assertEquals
import org.junit.Test

class ConversationRulesTest {
    private var id = 0L
    private fun image() = ChatImage(++id, byteArrayOf(1), "")
    private fun student(text: String, vararg images: ChatImage) = ChatMessage(++id, Role.STUDENT, text, images.toList())
    private fun tutor(text: String, state: MessageState = MessageState.DONE) = ChatMessage(++id, Role.TUTOR, text, state = state)

    @Test
    fun keepsAlternatingConversation() {
        val turns = ConversationRules.toTurns(listOf(student("a"), tutor("b"), student("c")))
        assertEquals(listOf(Role.STUDENT, Role.TUTOR, Role.STUDENT), turns.map { it.role })
    }

    @Test
    fun skipsFailedAnswersAndMergesStudentMessages() {
        val img = image()
        val turns = ConversationRules.toTurns(
            listOf(student("first", img), tutor("", MessageState.ERROR), student("second")),
        )
        assertEquals(1, turns.size)
        assertEquals("first\n\nsecond", turns[0].text)
        assertEquals(listOf(img), turns[0].images)
    }

    @Test
    fun skipsStreamingAndEmptyAnswers() {
        val turns = ConversationRules.toTurns(listOf(student("a"), tutor(""), student("b"), tutor("x", MessageState.STREAMING)))
        assertEquals(1, turns.size)
    }

    @Test
    fun keepsOnlyTheNewestImages() {
        val old = List(3) { image() }
        val recent = List(2) { image() }
        val turns = ConversationRules.toTurns(
            listOf(student("old", *old.toTypedArray()), tutor("ok"), student("new", *recent.toTypedArray())),
            maxImages = 3,
        )
        assertEquals(recent, turns[2].images)
        assertEquals(listOf(old[2]), turns[0].images)
        assertEquals(
            "${ConversationRules.DROPPED_IMAGE_NOTE}\n${ConversationRules.DROPPED_IMAGE_NOTE}\nold",
            turns[0].text,
        )
    }
}
