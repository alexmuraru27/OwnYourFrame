package io.github.alexmuraru27.ownyourframe.web

import java.io.File
import java.io.FileInputStream
import java.io.OutputStream

class HttpResponse private constructor(
    val status: Int,
    private val contentType: String,
    private val body: ByteArray?,
    private val file: File?
)
{
    private val extraHeaders = ArrayList<Pair<String, String>>()
    private var cacheControl = "no-store"

    fun header(name: String, value: String): HttpResponse
    {
        extraHeaders.add(Pair(name, value))
        return this
    }

    fun cacheFor(seconds: Int): HttpResponse
    {
        cacheControl = "private, max-age=$seconds"
        return this
    }

    fun writeTo(output: OutputStream)
    {
        val head = StringBuilder()
        head.append("HTTP/1.1 ").append(status).append(' ').append(reasonPhrase(status)).append("\r\n")
        appendHeader(head, "Content-Type", contentType)
        appendHeader(head, "Content-Length", contentLength().toString())
        appendHeader(head, "Connection", "close")
        appendHeader(head, "Cache-Control", cacheControl)
        appendHeader(head, "X-Content-Type-Options", "nosniff")
        appendHeader(head, "X-Frame-Options", "DENY")
        appendHeader(head, "Referrer-Policy", "no-referrer")
        appendHeader(head, "Content-Security-Policy", CONTENT_SECURITY_POLICY)
        for ((name, value) in extraHeaders)
        {
            appendHeader(head, name, value)
        }
        head.append("\r\n")
        output.write(head.toString().toByteArray(Charsets.UTF_8))

        if (body != null)
        {
            output.write(body)
        }
        else if (file != null)
        {
            FileInputStream(file).use { input ->
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                while (true)
                {
                    val read = input.read(buffer)
                    if (read < 0)
                    {
                        break
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
    }

    private fun contentLength(): Long
    {
        if (body != null)
        {
            return body.size.toLong()
        }
        if (file != null)
        {
            return file.length()
        }
        return 0L
    }

    private fun appendHeader(builder: StringBuilder, name: String, value: String)
    {
        builder.append(name).append(": ").append(value.replace("\r", "").replace("\n", "")).append("\r\n")
    }

    companion object
    {
        const val STREAM_BUFFER_BYTES = 64 * 1024
        private const val CONTENT_SECURITY_POLICY =
            "default-src 'self'; img-src 'self' data:; script-src 'self'; style-src 'self'; " +
                "form-action 'self'; frame-ancestors 'none'; base-uri 'none'"

        fun html(status: Int, html: String): HttpResponse
        {
            return HttpResponse(status, "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8), null)
        }

        fun text(status: Int, text: String): HttpResponse
        {
            return HttpResponse(status, "text/plain; charset=utf-8", text.toByteArray(Charsets.UTF_8), null)
        }

        fun bytes(contentType: String, bytes: ByteArray): HttpResponse
        {
            return HttpResponse(200, contentType, bytes, null)
        }

        fun file(contentType: String, file: File): HttpResponse
        {
            return HttpResponse(200, contentType, null, file)
        }

        fun redirect(location: String): HttpResponse
        {
            return HttpResponse(303, "text/plain; charset=utf-8", ByteArray(0), null).header("Location", location)
        }

        private fun reasonPhrase(status: Int): String
        {
            return when (status)
            {
                200 -> "OK"
                303 -> "See Other"
                400 -> "Bad Request"
                401 -> "Unauthorized"
                403 -> "Forbidden"
                404 -> "Not Found"
                411 -> "Length Required"
                413 -> "Payload Too Large"
                415 -> "Unsupported Media Type"
                421 -> "Misdirected Request"
                429 -> "Too Many Requests"
                431 -> "Request Header Fields Too Large"
                503 -> "Service Unavailable"
                507 -> "Insufficient Storage"
                else -> "Error"
            }
        }
    }
}
