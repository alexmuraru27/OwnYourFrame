package io.github.alexmuraru27.ownyourframe.web

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.math.max
import kotlin.math.min

/** In-memory web sessions. Each session has its own anti-CSRF token. */
class SessionManager(private val clock: () -> Long = System::currentTimeMillis)
{
    class Session(val token: String, val csrfToken: String, var lastSeen: Long)
    {
        fun csrfMatches(candidate: String?): Boolean
        {
            if (candidate == null)
            {
                return false
            }
            return MessageDigest.isEqual(candidate.toByteArray(), csrfToken.toByteArray())
        }
    }

    private val random = SecureRandom()
    private val sessions = HashMap<String, Session>()

    @Synchronized
    fun create(): Session
    {
        removeExpired()
        if (sessions.size >= MAX_SESSIONS)
        {
            val oldest = sessions.values.minByOrNull { it.lastSeen }
            if (oldest != null)
            {
                sessions.remove(oldest.token)
            }
        }
        val session = Session(newToken(), newToken(), clock())
        sessions[session.token] = session
        return session
    }

    @Synchronized
    fun find(token: String?): Session?
    {
        if (token == null)
        {
            return null
        }
        val session = sessions[token] ?: return null
        val now = clock()
        if (now - session.lastSeen > IDLE_TIMEOUT_MILLIS)
        {
            sessions.remove(token)
            return null
        }
        session.lastSeen = now
        return session
    }

    @Synchronized
    fun remove(token: String)
    {
        sessions.remove(token)
    }

    @Synchronized
    fun invalidateAll()
    {
        sessions.clear()
    }

    private fun removeExpired()
    {
        val now = clock()
        sessions.values.removeAll { now - it.lastSeen > IDLE_TIMEOUT_MILLIS }
    }

    private fun newToken(): String
    {
        val bytes = ByteArray(TOKEN_BYTES)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    companion object
    {
        const val IDLE_TIMEOUT_MILLIS = 30L * 60L * 1000L
        private const val MAX_SESSIONS = 16
        private const val TOKEN_BYTES = 32
    }
}

/** Increasing lockout after repeated failed logins for the single web account. */
class LoginThrottle(private val clock: () -> Long = System::currentTimeMillis)
{
    private var failures = 0
    private var lockedUntil = 0L

    @Synchronized
    fun retryAfterMillis(): Long
    {
        return max(0L, lockedUntil - clock())
    }

    @Synchronized
    fun recordFailure()
    {
        failures++
        if (failures >= FREE_ATTEMPTS)
        {
            val doublings = min(failures - FREE_ATTEMPTS, MAX_DOUBLINGS)
            val lockMillis = min(BASE_LOCK_MILLIS shl doublings, MAX_LOCK_MILLIS)
            lockedUntil = clock() + lockMillis
        }
    }

    @Synchronized
    fun reset()
    {
        failures = 0
        lockedUntil = 0L
    }

    companion object
    {
        private const val FREE_ATTEMPTS = 5
        private const val MAX_DOUBLINGS = 10
        private const val BASE_LOCK_MILLIS = 30_000L
        private const val MAX_LOCK_MILLIS = 15L * 60L * 1000L
    }
}
