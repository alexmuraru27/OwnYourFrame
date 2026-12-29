package io.github.alexmuraru27.ownyourframe.web

import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** The single web account. Only a salted PBKDF2 hash of the password is stored. */
class CredentialStore(private val prefs: SharedPreferences)
{
    private val random = SecureRandom()

    val isSet: Boolean
        get() = prefs.contains(KEY_USERNAME) && prefs.contains(KEY_HASH)

    val username: String?
        get() = prefs.getString(KEY_USERNAME, null)

    fun set(username: String, password: String)
    {
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        val hash = PasswordHasher.hash(password, salt, ITERATIONS)
        prefs.edit()
            .putString(KEY_USERNAME, username)
            .putString(KEY_SALT, encode(salt))
            .putString(KEY_HASH, encode(hash))
            .putInt(KEY_ITERATIONS, ITERATIONS)
            .apply()
    }

    fun verify(username: String, password: String): Boolean
    {
        val storedUsername = prefs.getString(KEY_USERNAME, null)
        val salt = prefs.getString(KEY_SALT, null)
        val hash = prefs.getString(KEY_HASH, null)
        if (storedUsername == null || salt == null || hash == null)
        {
            return false
        }
        val iterations = prefs.getInt(KEY_ITERATIONS, ITERATIONS)
        val candidate = PasswordHasher.hash(password, decode(salt), iterations)
        val passwordMatches = MessageDigest.isEqual(candidate, decode(hash))
        val usernameMatches = MessageDigest.isEqual(username.toByteArray(), storedUsername.toByteArray())
        return passwordMatches && usernameMatches
    }

    private fun encode(bytes: ByteArray): String
    {
        return Base64.getEncoder().encodeToString(bytes)
    }

    private fun decode(text: String): ByteArray
    {
        return Base64.getDecoder().decode(text)
    }

    companion object
    {
        const val MAX_USERNAME_LENGTH = 32
        const val MIN_PASSWORD_LENGTH = 8
        const val MAX_PASSWORD_LENGTH = 128

        fun isValid(username: String, password: String): Boolean
        {
            val usernameOk = username.isNotEmpty() && username.length <= MAX_USERNAME_LENGTH
            return usernameOk && password.length in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH
        }

        /** Kept moderate: the frame's low-power CPU hashes once per login. */
        private const val ITERATIONS = 50_000
        private const val SALT_BYTES = 16
        private const val KEY_USERNAME = "username"
        private const val KEY_SALT = "salt"
        private const val KEY_HASH = "hash"
        private const val KEY_ITERATIONS = "iterations"
    }
}

object PasswordHasher
{
    private const val KEY_BITS = 256

    fun hash(password: String, salt: ByteArray, iterations: Int): ByteArray
    {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        try
        {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        }
        finally
        {
            spec.clearPassword()
        }
    }
}
