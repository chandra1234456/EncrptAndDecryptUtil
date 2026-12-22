package util

import java.util.Base64
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Throws(Exception::class)
fun getEncryptValue(text: String, key: String?): String {
    var modifiedKey = key

    modifiedKey = if (!modifiedKey.isNullOrEmpty()) {
        when {
            modifiedKey.length == 10 -> {
                (modifiedKey + modifiedKey + modifiedKey + modifiedKey).substring(0, 32)
            }
            modifiedKey.length == 36 -> {
                modifiedKey.substring(0, 32)
            }
            else -> {
                modifiedKey.uppercase().substring(0, 32)
            }
        }
    } else {
        throw IllegalArgumentException("Key cannot be null or empty")
    }

    val data = modifiedKey.substring(0, 16)

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")

    val keyBytes = ByteArray(32)
    val keyData = modifiedKey.toByteArray(StandardCharsets.UTF_8)
    val len = minOf(keyData.size, keyBytes.size)

    System.arraycopy(keyData, 0, keyBytes, 0, len)

    val keySpec = SecretKeySpec(keyBytes, "AES")

    val ivBytes = data.toByteArray(StandardCharsets.UTF_8)

    val gcmParameterSpec = GCMParameterSpec(128, ivBytes)

    cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmParameterSpec)

    val encryptedBytes = cipher.doFinal(text.toByteArray(StandardCharsets.UTF_8))

    return Base64.getEncoder().encodeToString(encryptedBytes)
}

@Throws(Exception::class)
fun getDecryptValue(cipherText: String, key: String?): String {
    var modifiedKey = key

    modifiedKey = if (!modifiedKey.isNullOrEmpty()) {
        when {
            modifiedKey.length == 10 -> {
                (modifiedKey + modifiedKey + modifiedKey + modifiedKey).substring(0, 32)
            }
            modifiedKey.length == 36 -> {
                modifiedKey.substring(0, 32)
            }
            else -> {
                modifiedKey.uppercase().substring(0, 32)
            }
        }
    } else {
        throw IllegalArgumentException("Key cannot be null or empty")
    }

    val data = modifiedKey.substring(0, 16)

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")

    val keyBytes = ByteArray(32)
    val keyData = modifiedKey.toByteArray(StandardCharsets.UTF_8)
    val len = minOf(keyData.size, keyBytes.size)

    System.arraycopy(keyData, 0, keyBytes, 0, len)

    val secretKeySpec = SecretKeySpec(keyBytes, "AES")

    val ivBytes = data.toByteArray(StandardCharsets.UTF_8)

    val gcmParameterSpec = GCMParameterSpec(128, ivBytes)

    cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, gcmParameterSpec)
    val cleanCipherText = cleanCipherText(cipherText)
    val decodedBytes = Base64.getDecoder().decode(cleanCipherText)

    return String(cipher.doFinal(decodedBytes), StandardCharsets.UTF_8)
}
/**
 * Accepts cipher text as copied from JSON / logs, e.g.  "encrypted_payload": "ab\/cd+ef==",
 * and returns plain Base64: drops the field name, quotes and trailing comma, and undoes JSON escapes.
 */
fun cleanCipherText(raw: String): String {
    val field = Regex("\"[^\"]*\"\\s*:\\s*\"([^\"]*)\"")
    val value = field.findAll(raw).singleOrNull()?.groupValues?.get(1) ?: raw
    return value
        .replace("\\/", "/")          // JSON escaped slash
        .replace("\\u003d", "=")
        .replace("\\n", "")
        .replace("\\r", "")
        .replace(Regex("[\\s\"\\\\,]"), "")   // none of these can occur in Base64
}
