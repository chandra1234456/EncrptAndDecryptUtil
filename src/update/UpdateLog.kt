package update

import java.io.File
import java.util.logging.FileHandler
import java.util.logging.Level
import java.util.logging.Logger
import java.util.logging.SimpleFormatter

/** App data folder and update logger (file log in %LOCALAPPDATA%\CryptoTool\logs). */
object AppPaths {
    val dataDir: File by lazy {
        val base = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            ?.let { File(it) } ?: File(System.getProperty("user.home"), ".cryptotool-data")
        File(base, AppInfo.NAME).also { it.mkdirs() }
    }
    val updatesDir: File get() = File(dataDir, "updates").also { it.mkdirs() }

    /** Path of the installed launcher (set by jpackage), or null when run from an IDE. */
    val launcherExe: File? get() =
        System.getProperty("jpackage.app-path")?.let { File(it) }?.takeIf { it.isFile }
}

object UpdateLog {
    val log: Logger = Logger.getLogger("update").apply {
        useParentHandlers = true
        try {
            val dir = File(AppPaths.dataDir, "logs").also { it.mkdirs() }
            addHandler(FileHandler(File(dir, "update.log").path, 512 * 1024, 2, true).apply {
                formatter = SimpleFormatter()
            })
        } catch (e: Exception) {
            // logging must never stop the app
        }
        level = Level.INFO
    }
}
