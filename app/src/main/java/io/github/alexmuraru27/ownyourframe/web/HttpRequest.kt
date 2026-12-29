package io.github.alexmuraru27.ownyourframe.web

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder

class HttpException(val status: Int, message: String) : Exception(message)

class HttpRequest(
    val method: String,
    val path: String,
    private val query: Map<String, List<String>>,
    private val headers: Map<String, String>,
    val contentLength: Long,
    val body: InputStream
)
{
    fun header(name: String): String?
    {
        return headers[name.lowercase()]
    }

    fun queryParam(name: String): String?
    {
        return query[name]?.firstOrNull()
    }

    fun cookie(name: String): String?
    {
        val cookieHeader = header("cookie") ?: return null
        for (part in cookieHeader.split(';'))
        {
            val trimmed = part.trim()
            val separator = trimmed.indexOf('=')
            if (separator > 0 && trimmed.substring(0, separator) == name)
            {
                return trimmed.substring(separator + 1)
            }
        }
        return null
    }

    /** Reads an `application/x-www-form-urlencoded` body of at most [maxBytes]. */
    fun readForm(maxBytes: Int): Map<String, List<String>>
    {
        if (contentLength > maxBytes)
        {
            throw HttpException(413, "Form too large")
        }
        val bytes = HttpParser.readFully(body, contentLength.toInt())
        return HttpParser.parseUrlEncoded(String(bytes, Charsets.UTF_8))
    }
}

object HttpParser
{
    private const val MAX_LINE_BYTES = 8192
    private const val MAX_HEADERS = 64

    fun parse(input: InputStream): HttpRequest
    {
        val requestLine = readLine(input) ?: throw IOException("Connection closed before request")
        val parts = requestLine.split(' ')
        if (parts.size != 3 || !parts[2].startsWith("HTTP/1."))
        {
            throw HttpException(400, "Malformed request line")
        }
        val method = parts[0]
        val target = parts[1]

        val headers = HashMap<String, String>()
        while (true)
        {
            val line = readLine(input) ?: throw IOException("Connection closed in headers")
            if (line.isEmpty())
            {
                break
            }
            if (headers.size >= MAX_HEADERS)
            {
                throw HttpException(431, "Too many headers")
            }
            val colon = line.indexOf(':')
            if (colon <= 0)
            {
                throw HttpException(400, "Malformed header")
            }
            headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }

        if (headers.containsKey("transfer-encoding"))
        {
            throw HttpException(411, "Content-Length required")
        }
        val contentLength = parseContentLength(headers["content-length"])

        val questionMark = target.indexOf('?')
        var path = target
        var query: Map<String, List<String>> = emptyMap()
        if (questionMark >= 0)
        {
            path = target.substring(0, questionMark)
            query = parseUrlEncoded(target.substring(questionMark + 1))
        }
        if (!path.startsWith("/"))
        {
            throw HttpException(400, "Malformed path")
        }

        return HttpRequest(method, path, query, headers, contentLength, LimitedInputStream(input, contentLength))
    }

    fun parseUrlEncoded(text: String): Map<String, List<String>>
    {
        val result = HashMap<String, MutableList<String>>()
        if (text.isEmpty())
        {
            return result
        }
        for (pair in text.split('&'))
        {
            if (pair.isEmpty())
            {
                continue
            }
            val equals = pair.indexOf('=')
            var key = pair
            var value = ""
            if (equals >= 0)
            {
                key = pair.substring(0, equals)
                value = pair.substring(equals + 1)
            }
            result.getOrPut(decode(key)) { ArrayList() }.add(decode(value))
        }
        return result
    }

    fun readFully(input: InputStream, length: Int): ByteArray
    {
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length)
        {
            val read = input.read(bytes, offset, length - offset)
            if (read < 0)
            {
                throw IOException("Body ended early")
            }
            offset += read
        }
        return bytes
    }

    private fun parseContentLength(value: String?): Long
    {
        if (value == null)
        {
            return 0L
        }
        val length = value.toLongOrNull()
        if (length == null || length < 0)
        {
            throw HttpException(400, "Invalid Content-Length")
        }
        return length
    }

    private fun decode(text: String): String
    {
        try
        {
            return URLDecoder.decode(text, "UTF-8")
        }
        catch (e: IllegalArgumentException)
        {
            throw HttpException(400, "Malformed URL encoding")
        }
    }

    /** Reads one CRLF-terminated line. Returns null on end of stream before any byte. */
    private fun readLine(input: InputStream): String?
    {
        val buffer = ByteArrayOutputStream(128)
        while (true)
        {
            val value = input.read()
            if (value < 0)
            {
                if (buffer.size() == 0)
                {
                    return null
                }
                break
            }
            if (value == '\n'.code)
            {
                break
            }
            if (buffer.size() >= MAX_LINE_BYTES)
            {
                throw HttpException(431, "Line too long")
            }
            buffer.write(value)
        }
        var line = buffer.toString("UTF-8")
        if (line.endsWith("\r"))
        {
            line = line.substring(0, line.length - 1)
        }
        return line
    }
}

/** Exposes exactly the request body so handlers can never read past it. */
class LimitedInputStream(private val input: InputStream, private var remaining: Long) : InputStream()
{
    override fun read(): Int
    {
        if (remaining <= 0)
        {
            return -1
        }
        val value = input.read()
        if (value >= 0)
        {
            remaining--
        }
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int
    {
        if (remaining <= 0)
        {
            return -1
        }
        val toRead = minOf(length.toLong(), remaining).toInt()
        val read = input.read(buffer, offset, toRead)
        if (read > 0)
        {
            remaining -= read
        }
        return read
    }
}
