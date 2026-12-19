package com.example.data

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Secure credential manager for the Private Vault PIN.
 *
 * - Never stores PINs in plaintext.
 * - Uses PBKDF2WithHmacSHA256 with a cryptographically random 16-byte salt and 120,000 iterations.
 * - Performs constant-time comparison to prevent timing side-channel leaks.
 * - Seamlessly migrates any legacy plaintext `vault_pin` preference and removes it immediately.
 */
object VaultSecurityManager {
    private const val PREF_FILE = "simple_gallery_prefs"
    private const val KEY_LEGACY_PLAINTEXT_PIN = "vault_pin"
    private const val KEY_PIN_HASH = "vault_pin_hash_v2"
    private const val KEY_PIN_SALT = "vault_pin_salt_v2"
    private const val KEY_HAS_CUSTOM_PIN = "vault_has_custom_pin_v2"
    private const val DEFAULT_INITIAL_PIN = "1234"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    fun initializeAndMigrateIfNeeded(context: Context) {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val hasHash = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_PIN_SALT, null).isNullOrBlank()
        val legacyPin = prefs.getString(KEY_LEGACY_PLAINTEXT_PIN, null)

        if (!hasHash) {
            val seedPin = if (!legacyPin.isNullOrBlank() && legacyPin.length == 4 && legacyPin.all { it.isDigit() }) {
                legacyPin
            } else {
                DEFAULT_INITIAL_PIN
            }
            val isCustom = !legacyPin.isNullOrBlank() && legacyPin != DEFAULT_INITIAL_PIN
            storeHashedPin(context, seedPin, isCustom)
        }

        // Remove legacy plaintext PIN immediately after migration
        if (prefs.contains(KEY_LEGACY_PLAINTEXT_PIN)) {
            prefs.edit().remove(KEY_LEGACY_PLAINTEXT_PIN).apply()
        }
    }

    fun hasCustomPin(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_HAS_CUSTOM_PIN, false)
    }

    fun verifyPin(context: Context, candidatePin: String): Boolean {
        if (candidatePin.length != 4 || !candidatePin.all { it.isDigit() }) return false
        initializeAndMigrateIfNeeded(context)
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val storedHashB64 = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val storedSaltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false

        val storedHash = runCatching { Base64.decode(storedHashB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val salt = runCatching { Base64.decode(storedSaltB64, Base64.NO_WRAP) }.getOrNull() ?: return false
        val candidateHash = deriveHash(candidatePin, salt)
        return MessageDigest.isEqual(storedHash, candidateHash)
    }

    fun updatePin(context: Context, newPin: String): Boolean {
        if (newPin.length != 4 || !newPin.all { it.isDigit() }) return false
        storeHashedPin(context, newPin, isCustom = true)
        return true
    }

    private fun storeHashedPin(context: Context, pin: String, isCustom: Boolean) {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = deriveHash(pin, salt)
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putBoolean(KEY_HAS_CUSTOM_PIN, isCustom)
            .remove(KEY_LEGACY_PLAINTEXT_PIN)
            .apply()
    }

    internal fun deriveHash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
