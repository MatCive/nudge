package app.nudge.tutor

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVersionTest {
    @Test
    fun labelCombinesNameAndBuildNumber() {
        assertEquals("0.0.1 (42)", AppVersion.label("0.0.1", 42))
    }
}
