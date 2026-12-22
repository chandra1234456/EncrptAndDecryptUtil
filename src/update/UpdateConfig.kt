package update

import java.io.File
import java.net.URI
import java.util.Properties

/**
 * Update settings. Server URL lookup order (first found wins):
 *   1. -Dcryptotool.update.url=...           (JVM option, e.g. in the .cfg file)
 *   2. CRYPTOTOOL_UPDATE_URL environment variable
 *   3. update.properties  (key: update.url) next to the installed .exe, or in %LOCALAPPDATA%\CryptoTool
 *   4. DEFAULT_URL below
 */
data class UpdateConfig(
    val manifestUrl: String,
    val checkIntervalHours: Long = 6,
    val remindLaterHours: Long = 24,
    val allowLocalHttp: Boolean = false
) {
    val enabled: Boolean get() = manifestUrl.isNotBlank() && !manifestUrl.contains(PLACEHOLDER)

    companion object {
        const val PLACEHOLDER = "YOUR_GITHUB_USER"
        // GitHub serves the newest release's asset at this stable URL.
        const val DEFAULT_URL =
            "https://github.com/chandra1234456/EncrptAndDecryptUtil/releases/latest/download/latest.json"

        fun load(): UpdateConfig {
            val props = Properties()
            val candidates = listOfNotNull(
                AppPaths.launcherExe?.parentFile?.let { File(it, "update.properties") },
                File(AppPaths.dataDir, "update.properties")
            )
            candidates.firstOrNull { it.isFile }?.let { f ->
                runCatching { f.inputStream().use { props.load(it) } }
            }
            val url = System.getProperty("cryptotool.update.url")
                ?: System.getenv("CRYPTOTOOL_UPDATE_URL")
                ?: props.getProperty("update.url")
                ?: DEFAULT_URL
            return UpdateConfig(
                manifestUrl = url.trim(),
                checkIntervalHours = props.getProperty("update.checkIntervalHours")?.toLongOrNull()?.coerceAtLeast(0) ?: 6,
                remindLaterHours = props.getProperty("update.remindLaterHours")?.toLongOrNull()?.coerceAtLeast(0) ?: 24,
                allowLocalHttp = System.getProperty("cryptotool.update.allowLocalHttp") == "true"
            )
        }
    }
}

class UpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Only HTTPS is accepted (plain http to localhost only when explicitly enabled for testing). */
object UrlPolicy {
    fun require(url: String, allowLocalHttp: Boolean): URI {
        val uri = try { URI.create(url) } catch (e: Exception) { throw UpdateException("Invalid URL: $url") }
        val host = uri.host ?: throw UpdateException("Invalid URL: $url")
        val local = host == "localhost" || host == "127.0.0.1"
        when {
            uri.scheme.equals("https", true) -> Unit
            uri.scheme.equals("http", true) && local && allowLocalHttp -> Unit
            else -> throw UpdateException("Refusing insecure update URL (HTTPS required): $url")
        }
        return uri
    }
}
