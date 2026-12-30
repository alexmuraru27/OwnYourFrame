package io.github.alexmuraru27.ownyourframe.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class WebSecurityTest
{
    private fun ip(a: Int, b: Int, c: Int, d: Int): ByteArray
    {
        return byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte())
    }

    @Test
    fun subnetAcceptsOnlyTheLocalNetwork()
    {
        val subnet = LocalSubnet(ip(192, 168, 1, 50), 24)
        assertTrue(subnet.contains(ip(192, 168, 1, 7)))
        assertFalse(subnet.contains(ip(192, 168, 2, 7)))
        assertFalse(subnet.contains(ip(8, 8, 8, 8)))
        assertFalse(subnet.contains(ByteArray(16)))
    }

    @Test
    fun parserReadsRequestQueryCookieAndBoundedBody()
    {
        val raw = "POST /upload?name=my%20photo.jpg HTTP/1.1\r\n" +
            "Host: 192.168.1.50:8080\r\n" +
            "Cookie: a=1; ownyourframe_session=abc\r\n" +
            "Content-Length: 5\r\n\r\nhelloEXTRA"
        val request = HttpParser.parse(ByteArrayInputStream(raw.toByteArray()))
        assertEquals("POST", request.method)
        assertEquals("/upload", request.path)
        assertEquals("my photo.jpg", request.queryParam("name"))
        assertEquals("abc", request.cookie("ownyourframe_session"))
        assertEquals("hello", String(request.body.readBytes()))
    }

    @Test(expected = HttpException::class)
    fun parserRejectsChunkedBodies()
    {
        val raw = "POST /upload HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n"
        HttpParser.parse(ByteArrayInputStream(raw.toByteArray()))
    }

    @Test
    fun passwordHashDependsOnPasswordAndSalt()
    {
        val salt = ByteArray(16) { it.toByte() }
        val hash = PasswordHasher.hash("correct horse", salt, 1000)
        assertTrue(hash.contentEquals(PasswordHasher.hash("correct horse", salt, 1000)))
        assertFalse(hash.contentEquals(PasswordHasher.hash("correct horsE", salt, 1000)))
        assertFalse(hash.contentEquals(PasswordHasher.hash("correct horse", ByteArray(16), 1000)))
    }

    @Test
    fun sessionsExpireAndAreInvalidatedTogether()
    {
        var now = 0L
        val sessions = SessionManager { now }
        val session = sessions.create()
        assertTrue(session.csrfMatches(session.csrfToken))
        assertFalse(session.csrfMatches("forged"))

        now += SessionManager.IDLE_TIMEOUT_MILLIS + 1
        assertNull(sessions.find(session.token))

        val second = sessions.create()
        sessions.invalidateAll()
        assertNull(sessions.find(second.token))
    }

    @Test
    fun quickLoginCodeWorksOnceAndExpires()
    {
        var now = 0L
        val quickLogin = QuickLogin { now }
        var used = 0
        quickLogin.onUsed = Runnable { used++ }

        val code = quickLogin.issue()
        assertFalse(quickLogin.consume("forged"))
        assertFalse(quickLogin.consume(null))
        assertTrue(quickLogin.consume(code))
        assertFalse(quickLogin.consume(code))
        assertEquals(1, used)

        val replaced = quickLogin.issue()
        val current = quickLogin.issue()
        assertFalse(quickLogin.consume(replaced))
        now += QuickLogin.VALID_MILLIS + 1
        assertFalse(quickLogin.consume(current))

        val cancelled = quickLogin.issue()
        quickLogin.cancel()
        assertFalse(quickLogin.consume(cancelled))
    }

    @Test
    fun uploadChecksumMatchesTheStandardAndTheStoredFile()
    {
        assertEquals(0xCBF43926L, UploadIntegrity.parseCrc32("cbf43926"))
        assertNull(UploadIntegrity.parseCrc32("cbf4392"))
        assertNull(UploadIntegrity.parseCrc32("not-hex!"))

        val file = java.io.File.createTempFile("upload", ".bin")
        try
        {
            val written = UploadIntegrity.writeSynced(ByteArrayInputStream("123456789".toByteArray()), file)
            assertEquals(9L, written.bytes)
            assertEquals(0xCBF43926L, written.crc32)
            assertEquals(written.crc32, UploadIntegrity.crc32Of(file))
            // Same value as PowerShell's Get-FileHash -Algorithm SHA256, which tools/update.ps1 sends.
            assertEquals("15e2b0d3c33891ebb0f1ef609ec419420c20e320ce94c65fbc8c3312448eb225", UploadIntegrity.sha256Of(file))
        }
        finally
        {
            file.delete()
        }
    }

    @Test
    fun throttleLocksAfterRepeatedFailuresAndResets()
    {
        var now = 0L
        val throttle = LoginThrottle { now }
        repeat(4) { throttle.recordFailure() }
        assertEquals(0L, throttle.retryAfterMillis())
        throttle.recordFailure()
        assertTrue(throttle.retryAfterMillis() > 0)
        throttle.reset()
        assertEquals(0L, throttle.retryAfterMillis())
    }
}
