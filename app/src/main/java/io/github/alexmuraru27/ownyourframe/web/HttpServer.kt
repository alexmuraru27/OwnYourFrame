package io.github.alexmuraru27.ownyourframe.web

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

fun interface RequestHandler
{
    fun handle(request: HttpRequest): HttpResponse
}

/**
 * Minimal HTTP/1.1 server bound to the Wi-Fi address only. Connections from outside the local subnet are
 * closed immediately. A small fixed worker pool keeps memory use bounded.
 */
class HttpServer(
    private val bindAddress: InetAddress,
    private val port: Int,
    private val subnet: LocalSubnet,
    private val handler: RequestHandler,
    private val listener: Listener
)
{
    interface Listener
    {
        fun onStarted()
        fun onFailed(error: Exception)
    }

    private val workers = ThreadPoolExecutor(WORKERS, WORKERS, 30, TimeUnit.SECONDS, ArrayBlockingQueue(QUEUED_CONNECTIONS))

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var stopped = false

    fun start()
    {
        thread(name = "ownyourframe-http-accept", isDaemon = true) { acceptLoop() }
    }

    fun stop()
    {
        stopped = true
        closeQuietly(serverSocket)
        workers.shutdownNow()
    }

    private fun acceptLoop()
    {
        val socket = ServerSocket()
        try
        {
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(bindAddress, port), BACKLOG)
            serverSocket = socket
            if (stopped)
            {
                return
            }
            listener.onStarted()
            while (!stopped)
            {
                dispatch(socket.accept())
            }
        }
        catch (e: IOException)
        {
            if (!stopped)
            {
                listener.onFailed(e)
            }
        }
        finally
        {
            closeQuietly(socket)
        }
    }

    private fun dispatch(client: Socket)
    {
        if (!subnet.contains(client.inetAddress.address))
        {
            closeQuietly(client)
            return
        }
        try
        {
            workers.execute { serve(client) }
        }
        catch (e: RejectedExecutionException)
        {
            closeQuietly(client)
        }
    }

    private fun serve(client: Socket)
    {
        try
        {
            client.soTimeout = SOCKET_TIMEOUT_MILLIS
            val input = BufferedInputStream(client.getInputStream(), INPUT_BUFFER_BYTES)
            val output = BufferedOutputStream(client.getOutputStream(), OUTPUT_BUFFER_BYTES)
            respond(input).writeTo(output)
            output.flush()
        }
        catch (e: IOException)
        {
            // Client went away or timed out; nothing to report.
        }
        finally
        {
            closeQuietly(client)
        }
    }

    private fun respond(input: BufferedInputStream): HttpResponse
    {
        try
        {
            return handler.handle(HttpParser.parse(input))
        }
        catch (e: HttpException)
        {
            return HttpResponse.text(e.status, e.message ?: "Error")
        }
        catch (e: IOException)
        {
            throw e
        }
        catch (e: Exception)
        {
            return HttpResponse.text(500, "Internal error")
        }
    }

    private fun closeQuietly(closeable: Closeable?)
    {
        try
        {
            closeable?.close()
        }
        catch (e: IOException)
        {
            // Already closed.
        }
    }

    companion object
    {
        private const val WORKERS = 3
        private const val QUEUED_CONNECTIONS = 32
        private const val BACKLOG = 16
        private const val SOCKET_TIMEOUT_MILLIS = 30_000
        private const val INPUT_BUFFER_BYTES = 8 * 1024
        private const val OUTPUT_BUFFER_BYTES = 16 * 1024
    }
}
