package app.nudge.tutor.tutor

/** Why the tutor could not answer, as something the UI can explain to a student. */
enum class TutorError {
    NOT_CONNECTED,
    NO_CONSENT,
    UNAUTHORIZED,
    BUDGET,
    DAILY_LIMIT,
    RATE_LIMITED,
    TOO_LARGE,
    NETWORK,
    BUSY,
    REFUSED,
    TRUNCATED,
    GENERIC,
    ;

    companion object {
        /** Maps the proxy's HTTP status and error code (see proxy/src/tutor.ts) to an error. */
        fun from(status: Int, code: String?): TutorError = when (code) {
            "unauthorized" -> UNAUTHORIZED
            "budget_exceeded", "device_budget_exceeded" -> BUDGET
            "daily_limit" -> DAILY_LIMIT
            "rate_limited" -> RATE_LIMITED
            "too_large" -> TOO_LARGE
            "provider_busy" -> BUSY
            else -> when (status) {
                401, 403 -> UNAUTHORIZED
                402 -> BUDGET
                413 -> TOO_LARGE
                429 -> RATE_LIMITED
                503, 529 -> BUSY
                else -> GENERIC
            }
        }
    }
}
