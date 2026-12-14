package app.nudge.tutor

/** Formats the version shown to testers, e.g. "0.0.1 (42)", where 42 is the CI build number. */
object AppVersion {
    fun label(versionName: String, versionCode: Int): String = "$versionName ($versionCode)"
}
