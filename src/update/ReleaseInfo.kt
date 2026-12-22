package update

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * latest.json:
 * { "version": "1.0.1", "url": "https://.../CryptoTool-1.0.1.msi",
 *   "sha256": "<64 hex chars>", "notes": "What's new...", "size": 123456789 }
 */
data class ReleaseInfo(
    val version: AppVersion,
    val url: String,
    val sha256: String,
    val notes: String,
    val size: Long?
) {
    companion object {
        private val SHA256 = Regex("^[0-9a-fA-F]{64}$")

        fun parse(json: String, allowLocalHttp: Boolean): ReleaseInfo {
            val obj: JsonObject = try {
                JsonParser.parseString(json).asJsonObject
            } catch (e: Exception) {
                throw UpdateException("Update information is not valid JSON", e)
            }
            fun str(key: String) = obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()

            val version = AppVersion.parse(str("version"))
                ?: throw UpdateException("Update information has an invalid version")
            val url = str("url")
            UrlPolicy.require(url, allowLocalHttp)
            if (!url.substringBefore('?').lowercase().endsWith(".msi"))
                throw UpdateException("Update package must be an .msi file")
            val sha = str("sha256")
            if (!SHA256.matches(sha)) throw UpdateException("Update information has an invalid SHA-256 checksum")
            val size = obj.get("size")?.takeIf { it.isJsonPrimitive }?.asLong?.takeIf { it > 0 }
            return ReleaseInfo(version, url, sha.lowercase(), str("notes").ifBlank { "No release notes." }, size)
        }
    }
}
