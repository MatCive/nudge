package app.nudge.tutor.tutor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TutorConfigTest {
    @Test
    fun normalisesTypedAddresses() {
        assertEquals("https://nudge-proxy.abc.workers.dev", TutorConfig.normaliseServerUrl(" nudge-proxy.abc.workers.dev/ "))
        assertEquals("https://x.example.com", TutorConfig.normaliseServerUrl("https://X.example.com/admin"))
        assertEquals("https://x.example.com:8443", TutorConfig.normaliseServerUrl("https://x.example.com:8443"))
    }

    @Test
    fun refusesInsecureOrBrokenAddresses() {
        assertNull(TutorConfig.normaliseServerUrl("http://x.example.com"))
        assertNull(TutorConfig.normaliseServerUrl("localhost"))
        assertNull(TutorConfig.normaliseServerUrl(""))
        assertNull(TutorConfig.normaliseServerUrl("https://"))
    }

    @Test
    fun mapsProxyErrors() {
        assertEquals(TutorError.BUDGET, TutorError.from(402, "budget_exceeded"))
        assertEquals(TutorError.DAILY_LIMIT, TutorError.from(429, "daily_limit"))
        assertEquals(TutorError.RATE_LIMITED, TutorError.from(429, null))
        assertEquals(TutorError.UNAUTHORIZED, TutorError.from(401, "unauthorized"))
        assertEquals(TutorError.BUSY, TutorError.from(200, "provider_busy"))
        assertEquals(TutorError.GENERIC, TutorError.from(200, "provider_error"))
    }
}
