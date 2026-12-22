package update

/** Numeric version such as 1.0.2 (1 to 4 dot-separated parts, optional leading "v"). */
class AppVersion private constructor(private val parts: List<Int>) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int {
        for (i in 0 until maxOf(parts.size, other.parts.size)) {
            val c = (parts.getOrElse(i) { 0 }).compareTo(other.parts.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    override fun equals(other: Any?) = other is AppVersion && compareTo(other) == 0
    override fun hashCode() = parts.dropLastWhile { it == 0 }.hashCode()
    override fun toString() = parts.joinToString(".")

    companion object {
        private val PATTERN = Regex("""^v?(\d{1,6}(?:\.\d{1,6}){0,3})$""")

        fun parse(text: String): AppVersion? {
            val m = PATTERN.matchEntire(text.trim()) ?: return null
            return AppVersion(m.groupValues[1].split('.').map { it.toInt() })
        }

        val current: AppVersion get() = parse(AppInfo.VERSION) ?: error("Invalid AppInfo.VERSION")
    }
}
