/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.security

import com.kitsumed.shizucallrecorder.data.AppPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic PIN manager for CallReel Pro's app-start PIN lock protection.
 *
 * PINs are never stored in plaintext: each PIN is hashed with a random 128-bit salt using
 * PBKDF2WithHmacSHA256 (100,000 iterations) and verified with constant-time comparison.
 */
object PinManager {
    const val PIN_LENGTH = 4
    const val MAX_ATTEMPTS_BEFORE_COOLDOWN = 5
    const val COOLDOWN_SECONDS = 30
    /** Background grace period before re-locking so system pickers/share sheets don't interrupt. */
    const val RELOCK_GRACE_MS = 5_000L

    private const val SALT_BYTES = 16
    private const val KEY_LENGTH_BITS = 256
    private const val PBKDF2_ITERATIONS = 100_000
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    data class HashedPin(val hashBase64: String, val saltBase64: String)

    /** Returns true if [pin] is a valid 4-digit numeric PIN. */
    fun isValidPin(pin: String): Boolean =
        pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

    /** Generates a new random salt and PBKDF2-HMAC-SHA256 hash for [pin]. */
    fun hashPin(pin: String): HashedPin {
        require(isValidPin(pin)) { "PIN must be $PIN_LENGTH numeric digits." }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        val encoder = Base64.getEncoder()
        return HashedPin(
            hashBase64 = encoder.encodeToString(hash),
            saltBase64 = encoder.encodeToString(salt)
        )
    }

    /** Constant-time verification of [candidatePin] against a stored salt and hash. */
    fun verifyPin(candidatePin: String, hashBase64: String?, saltBase64: String?): Boolean {
        if (!isValidPin(candidatePin) || hashBase64.isNullOrBlank() || saltBase64.isNullOrBlank()) {
            return false
        }
        return runCatching {
            val decoder = Base64.getDecoder()
            val expectedHash = decoder.decode(hashBase64)
            val salt = decoder.decode(saltBase64)
            val actualHash = pbkdf2(candidatePin, salt)
            MessageDigest.isEqual(expectedHash, actualHash)
        }.getOrDefault(false)
    }

    /** Saves a new PIN and activates PIN lock in [preferences]. */
    fun saveAndEnablePin(preferences: AppPreferences, pin: String) {
        val hashed = hashPin(pin)
        preferences.setPinCredentials(hashed.hashBase64, hashed.saltBase64)
        preferences.setPinLockEnabled(true)
    }

    /** Disables PIN lock and clears stored credentials from [preferences]. */
    fun disableAndClearPin(preferences: AppPreferences) {
        preferences.setPinLockEnabled(false)
        preferences.setPinCredentials(null, null)
    }

    /** Verifies [candidatePin] against the credentials stored in [preferences]. */
    fun verifyStoredPin(preferences: AppPreferences, candidatePin: String): Boolean =
        verifyPin(candidatePin, preferences.getPinHash(), preferences.getPinSalt())

    /** True when a PIN has been configured in [preferences]. */
    fun hasPinConfigured(preferences: AppPreferences): Boolean =
        !preferences.getPinHash().isNullOrBlank() && !preferences.getPinSalt().isNullOrBlank()

    /**
     * True when the app should require PIN entry on startup / resume.
     * Gated to CallReel Pro so users are never locked out if a subscription expires.
     */
    fun isLockActive(preferences: AppPreferences, hasProAccess: Boolean): Boolean =
        hasProAccess && preferences.isPinLockEnabled() && hasPinConfigured(preferences)

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
