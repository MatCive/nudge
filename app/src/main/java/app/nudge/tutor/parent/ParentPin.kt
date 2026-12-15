package app.nudge.tutor.parent

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import androidx.core.content.edit

/**
 * The parent PIN that protects the parent area. Stored as a salted PBKDF2 hash in private
 * preferences. Forgotten PIN: clear the app's storage (Settings → Apps → Nudge → Storage),
 * which also resets the profile and the tutor connection.
 */
object ParentPin {
    private const val PREFS = "parent"
    private const val KEY_HASH = "pin_hash"
    private const val KEY_SALT = "pin_salt"
    private const val KEY_FAILURES = "pin_failures"
    private const val KEY_LOCKED_UNTIL = "pin_locked_until"

    /** How long the parent area stays unlocked after the PIN (only while the app process lives). */
    private const val UNLOCK_MS = 5 * 60_000L
    private var unlockedUntil = 0L

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isSet(context: Context): Boolean = prefs(context).contains(KEY_HASH)

    fun set(context: Context, pin: String) {
        require(PinHasher.isValidPin(pin))
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash(pin, salt)
        prefs(context).edit {
            putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            putString(KEY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            putInt(KEY_FAILURES, 0)
            remove(KEY_LOCKED_UNTIL)
        }
        unlock()
    }

    sealed interface Check {
        data object Ok : Check
        data object Wrong : Check
        data class LockedOut(val secondsLeft: Long) : Check
    }

    /** Milliseconds of wall-clock time left in a lockout, 0 if none. */
    fun lockedFor(context: Context): Long {
        val until = prefs(context).getLong(KEY_LOCKED_UNTIL, 0)
        return (until - System.currentTimeMillis()).coerceAtLeast(0)
    }

    fun check(context: Context, pin: String): Check {
        val p = prefs(context)
        val locked = lockedFor(context)
        if (locked > 0) return Check.LockedOut((locked + 999) / 1000)
        val salt = p.getString(KEY_SALT, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return Check.Wrong
        val hash = p.getString(KEY_HASH, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return Check.Wrong
        if (PinHasher.matches(pin, salt, hash)) {
            p.edit { putInt(KEY_FAILURES, 0) }
            unlock()
            return Check.Ok
        }
        val failures = p.getInt(KEY_FAILURES, 0) + 1
        val wait = PinHasher.lockoutMillis(failures)
        p.edit {
            putInt(KEY_FAILURES, failures)
            if (wait > 0) putLong(KEY_LOCKED_UNTIL, System.currentTimeMillis() + wait)
        }
        return if (wait > 0) Check.LockedOut((wait + 999) / 1000) else Check.Wrong
    }

    fun unlock() {
        unlockedUntil = SystemClock.elapsedRealtime() + UNLOCK_MS
    }

    fun lock() {
        unlockedUntil = 0
    }

    val isUnlocked: Boolean get() = SystemClock.elapsedRealtime() < unlockedUntil
}
