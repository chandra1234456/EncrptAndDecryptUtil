package update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

private const val MAX_MANIFEST_BYTES = 256 * 1024
private const val MAX_PACKAGE_BYTES = 600L * 1024 * 1024

/**
 * Plain HttpURLConnection (java.base only). The newer java.net.http client fails to start on some
 * Windows machines ("Unable to establish loopback connection"), so it is deliberately not used.
 * Redirects are followed by the JDK only when the protocol does not change (https -> https).
 */
private fun open(uri: URI, readTimeoutMs: Int): HttpURLConnection =
    (uri.toURL().openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = readTimeoutMs
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "${AppInfo.NAME}/${AppInfo.VERSION}")
        setRequestProperty("Accept-Encoding", "identity")   // keep Content-Length meaningful for the progress bar
    }

sealed class CheckResult {
    object UpToDate : CheckResult()
    data class Available(val release: ReleaseInfo) : CheckResult()
    data class Failed(val message: String) : CheckResult()
}

/** Step 1: ask the server what the newest version is. Blocking - call from a background thread. */
class UpdateChecker(private val config: UpdateConfig) {
    fun check(current: AppVersion = AppVersion.current): CheckResult = try {
        val uri = UrlPolicy.require(config.manifestUrl, config.allowLocalHttp)
        val conn = open(uri, 15_000)
        val bytes = try {
            if (conn.responseCode != 200) throw UpdateException("Update server returned HTTP ${conn.responseCode}")
            conn.inputStream.use { it.readNBytes(MAX_MANIFEST_BYTES + 1) }
        } finally { conn.disconnect() }
        if (bytes.size > MAX_MANIFEST_BYTES) throw UpdateException("Update information is too large")
        val release = ReleaseInfo.parse(String(bytes, Charsets.UTF_8), config.allowLocalHttp)
        UpdateLog.log.info("Latest published version ${release.version}, running $current")
        if (release.version > current) CheckResult.Available(release) else CheckResult.UpToDate
    } catch (e: UpdateException) {
        UpdateLog.log.warning("Update check failed: ${e.message}")
        CheckResult.Failed(e.message ?: "Update check failed")
    } catch (e: IOException) {
        UpdateLog.log.warning("Update check network error: $e")
        CheckResult.Failed("Could not reach the update server. Check your internet connection.")
    } catch (e: Exception) {
        UpdateLog.log.log(java.util.logging.Level.WARNING, "Update check error", e)
        CheckResult.Failed("Update check failed: ${e.message}")
    }
}

object ChecksumVerifier {
    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun matches(file: File, expectedHex: String): Boolean =
        MessageDigest.isEqual(sha256(file).toByteArray(), expectedHex.trim().lowercase().toByteArray())
}

/** Step 2: download to a .part file, verify SHA-256, and only then expose it as a .msi. */
class UpdateDownloader(private val config: UpdateConfig) {

    /** @return the verified installer. Throws UpdateException (message is safe to show) on any problem. */
    fun download(
        release: ReleaseInfo,
        onProgress: (done: Long, total: Long) -> Unit,
        isCancelled: () -> Boolean
    ): File {
        val dir = AppPaths.updatesDir
        dir.listFiles()?.forEach { if (it.name.endsWith(".part") || it.name.endsWith(".msi")) it.delete() } // stale leftovers
        val part = File(dir, "${AppInfo.NAME}-${release.version}.msi.part")
        val target = File(dir, "${AppInfo.NAME}-${release.version}.msi")
        try {
            val uri = UrlPolicy.require(release.url, config.allowLocalHttp)
            val conn = open(uri, 60_000)
            if (conn.responseCode != 200) { conn.disconnect(); throw UpdateException("Download failed: HTTP ${conn.responseCode}") }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: (release.size ?: -1L)
            if (total > MAX_PACKAGE_BYTES) throw UpdateException("Update package is unexpectedly large")

            var done = 0L
            conn.inputStream.use { input ->
                part.outputStream().buffered().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (isCancelled()) throw UpdateException("Download cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done > MAX_PACKAGE_BYTES) throw UpdateException("Update package is unexpectedly large")
                        onProgress(done, total)
                    }
                }
            }
            if (total > 0 && done != total) throw UpdateException("Download was interrupted. Please try again.")
            if (done == 0L) throw UpdateException("Downloaded file is empty")

            if (!ChecksumVerifier.matches(part, release.sha256)) {
                UpdateLog.log.severe("SHA-256 mismatch for ${release.url}")
                throw UpdateException("The downloaded update failed its security check (checksum mismatch) and was discarded.")
            }
            if (!part.renameTo(target)) throw UpdateException("Could not save the update file")
            UpdateLog.log.info("Downloaded and verified ${target.name} ($done bytes)")
            return target
        } catch (e: UpdateException) {
            part.delete(); throw e
        } catch (e: IOException) {
            part.delete()
            UpdateLog.log.warning("Download network error: $e")
            throw UpdateException("Download failed. Check your internet connection and try again.", e)
        }
    }
}
