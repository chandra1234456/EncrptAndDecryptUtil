package update

import java.io.File
import java.util.Properties

/** Remembers when we last checked / when the user asked to be reminded, to avoid repeated checks. */
class UpdateState(private val config: UpdateConfig) {
    private val file = File(AppPaths.dataDir, "update-state.properties")
    private val props = Properties().apply {
        runCatching { if (file.isFile) file.inputStream().use { load(it) } }
    }

    private fun ms(key: String) = props.getProperty(key)?.toLongOrNull() ?: 0L

    fun shouldCheck(now: Long = System.currentTimeMillis()): Boolean =
        now >= ms("snoozeUntil") && now - ms("lastCheck") >= config.checkIntervalHours * 3_600_000L

    fun recordCheck(now: Long = System.currentTimeMillis()) { props.setProperty("lastCheck", now.toString()); save() }

    fun remindLater(now: Long = System.currentTimeMillis()) {
        props.setProperty("snoozeUntil", (now + config.remindLaterHours * 3_600_000L).toString()); save()
    }

    fun clearSnooze() { props.remove("snoozeUntil"); save() }

    private fun save() = runCatching { file.outputStream().use { props.store(it, "CryptoTool update state") } }
}
