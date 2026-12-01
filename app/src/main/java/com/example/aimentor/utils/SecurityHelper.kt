package com.example.aimentor.utils

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Security & Safety Module:
 * - Password strength validation
 * - SHA-256 hashing for passwords and 2FA PINs
 * - AES-128 encryption for sensitive user data, question history, and image metadata
 * - Abuse & inappropriate content filtering
 */
object SecurityHelper {

    private val BANNED_KEYWORDS = listOf(
        "hack", "cheat exam", "ddos", "malware", "exploit", "gambling",
        "casino", "nsfw", "abuse", "hate speech", "violence", "spam_bot"
    )

    private val aesSecretKey: SecretKeySpec by lazy {
        val seed = "AIStudyMentor_AES_SecretKey_2026".toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(seed)
        SecretKeySpec(digest.copyOf(16), "AES")
    }

    fun validatePasswordStrength(password: String): Pair<Boolean, String> {
        if (password.length < 6) {
            return Pair(false, "Password must be at least 6 characters long")
        }
        val hasLetter = password.any { it.isLetter() }
        val hasDigit = password.any { it.isDigit() }
        if (!hasLetter || !hasDigit) {
            return Pair(false, "Password must contain both letters and numbers")
        }
        return Pair(true, "Strong password")
    }

    fun hashPassword(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(password.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun encryptData(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, aesSecretKey)
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            "ENC:" + encrypted.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            plainText
        }
    }

    fun decryptData(storedText: String): String {
        if (storedText.isEmpty() || !storedText.startsWith("ENC:")) return storedText
        return try {
            val hex = storedText.removePrefix("ENC:")
            val bytes = ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, aesSecretKey)
            val decrypted = cipher.doFinal(bytes)
            String(decrypted, Charsets.UTF_8)
        } catch (_: Exception) {
            storedText
        }
    }

    fun detectAbuseOrInappropriateContent(input: String): Pair<Boolean, String> {
        val trimmed = input.trim()
        if (trimmed.length < 2) {
            return Pair(true, "Please enter a clear academic question.")
        }
        if (trimmed.length > 15 && trimmed.toSet().size <= 2) {
            return Pair(true, "Unusual repetitive text detected. Please enter a valid study question.")
        }
        val lower = trimmed.lowercase()
        for (keyword in BANNED_KEYWORDS) {
            if (lower.contains(keyword)) {
                return Pair(
                    true,
                    "This request cannot be processed because it contains restricted or non-academic content."
                )
            }
        }
        return Pair(false, "Clean")
    }
}
