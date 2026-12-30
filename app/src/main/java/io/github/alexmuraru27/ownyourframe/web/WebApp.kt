package io.github.alexmuraru27.ownyourframe.web

import android.content.res.AssetManager
import io.github.alexmuraru27.ownyourframe.OwnYourFrameApp
import io.github.alexmuraru27.ownyourframe.image.ImageProbe
import io.github.alexmuraru27.ownyourframe.storage.FileNames
import io.github.alexmuraru27.ownyourframe.storage.PhotoLibrary
import io.github.alexmuraru27.ownyourframe.update.SelfUpdater
import java.io.File
import java.io.IOException

/** Routes and handlers of the local web interface. */
class WebApp(
    private val app: OwnYourFrameApp,
    private val assets: AssetManager,
    private val hostAddress: String,
    private val port: Int
) : RequestHandler
{
    override fun handle(request: HttpRequest): HttpResponse
    {
        if (!isAllowedHost(request.header("host")))
        {
            // Blocks DNS-rebinding: browsers must address the frame by its IP.
            return HttpResponse.text(421, "Open http://$hostAddress:$port")
        }

        val route = request.method + " " + request.path
        val publicResponse = handlePublic(route, request)
        if (publicResponse != null)
        {
            return publicResponse
        }

        val session = app.sessions.find(request.cookie(SESSION_COOKIE))
        if (session == null)
        {
            if (request.method == "GET")
            {
                return HttpResponse.redirect("/login")
            }
            return HttpResponse.text(401, "Your session expired. Reload the page and log in again.")
        }

        return when (route)
        {
            "GET /" -> gallery(request, session)
            "GET /has" -> hasPhoto(request)
            "GET /thumb" -> thumbnail(request)
            "GET /photo" -> photo(request)
            "POST /upload" -> upload(request, session)
            "POST /update" -> update(request, session)
            "POST /delete" -> delete(request, session)
            "POST /logout" -> logout(request, session)
            else -> HttpResponse.text(404, "Not found")
        }
    }

    private fun handlePublic(route: String, request: HttpRequest): HttpResponse?
    {
        return when (route)
        {
            "GET /static/app.js" -> asset("web/app.js", "text/javascript; charset=utf-8")
            "GET /static/style.css" -> asset("web/style.css", "text/css; charset=utf-8")
            "GET /static/icon.svg" -> asset("web/icon.svg", "image/svg+xml")
            "GET /login" -> HttpResponse.html(200, WebPages.login(null))
            "POST /login" -> login(request)
            "GET /q" -> quickLogin(request)
            else -> null
        }
    }

    /** Opened by scanning the QR code on the frame's Manage photos page. */
    private fun quickLogin(request: HttpRequest): HttpResponse
    {
        if (!app.quickLogin.consume(request.queryParam("code")))
        {
            val message = "This QR code was already used or has expired. Tap the frame, then Manage photos, to get a new one."
            return HttpResponse.html(401, WebPages.login(message))
        }
        val session = app.sessions.create()
        // A page rather than a redirect: the phone's browser was opened by the camera app, and only a navigation
        // started by our own page reliably sends the new SameSite=Strict cookie.
        return HttpResponse.html(200, WebPages.signedIn())
            .header("Set-Cookie", "$SESSION_COOKIE=${session.token}; HttpOnly; SameSite=Strict; Path=/")
    }

    private fun login(request: HttpRequest): HttpResponse
    {
        val waitMillis = app.loginThrottle.retryAfterMillis()
        if (waitMillis > 0)
        {
            val seconds = (waitMillis + 999) / 1000
            return HttpResponse.html(429, WebPages.login("Too many failed attempts. Try again in $seconds seconds."))
        }

        val form = request.readForm(MAX_FORM_BYTES)
        val username = form["username"]?.firstOrNull() ?: ""
        val password = form["password"]?.firstOrNull() ?: ""
        val withinLimits = username.length <= CredentialStore.MAX_USERNAME_LENGTH &&
            password.length <= CredentialStore.MAX_PASSWORD_LENGTH
        if (!withinLimits || !app.credentials.verify(username, password))
        {
            app.loginThrottle.recordFailure()
            return HttpResponse.html(401, WebPages.login("Wrong username or password."))
        }

        app.loginThrottle.reset()
        val session = app.sessions.create()
        return HttpResponse.redirect("/")
            .header("Set-Cookie", "$SESSION_COOKIE=${session.token}; HttpOnly; SameSite=Strict; Path=/")
    }

    private fun logout(request: HttpRequest, session: SessionManager.Session): HttpResponse
    {
        val form = request.readForm(MAX_FORM_BYTES)
        if (!session.csrfMatches(form["csrf"]?.firstOrNull()))
        {
            return HttpResponse.text(403, "Invalid form token. Reload the page and try again.")
        }
        app.sessions.remove(session.token)
        return HttpResponse.redirect("/login")
            .header("Set-Cookie", "$SESSION_COOKIE=; HttpOnly; SameSite=Strict; Path=/; Max-Age=0")
    }

    private fun gallery(request: HttpRequest, session: SessionManager.Session): HttpResponse
    {
        val snapshot = app.library.snapshot()
        val username = app.credentials.username ?: ""
        val notice = noticeFor(request)
        val root = snapshot.root
        if (snapshot.status != PhotoLibrary.Status.READY || root == null)
        {
            val model = WebPages.GalleryModel(emptyList(), 0, 1, 0, 0L, session.csrfToken, username, notice, cardProblem(snapshot.status))
            return HttpResponse.html(200, WebPages.gallery(model))
        }

        val total = snapshot.names.size
        val pageCount = maxOf(1, (total + PAGE_SIZE - 1) / PAGE_SIZE)
        val page = (request.queryParam("page")?.toIntOrNull() ?: 0).coerceIn(0, pageCount - 1)
        val from = page * PAGE_SIZE
        val to = minOf(total, from + PAGE_SIZE)
        val items = snapshot.names.subList(from, to).map { name ->
            WebPages.GalleryItem(name, File(root, name).lastModified())
        }
        val model = WebPages.GalleryModel(items, page, pageCount, total, root.usableSpace, session.csrfToken, username, notice, null)
        return HttpResponse.html(200, WebPages.gallery(model))
    }

    private fun thumbnail(request: HttpRequest): HttpResponse
    {
        val photo = app.library.fileFor(request.queryParam("name") ?: "") ?: return HttpResponse.text(404, "Not found")
        val thumbnail = app.thumbnails.get(photo) ?: return HttpResponse.text(415, "Cannot read this image")
        return HttpResponse.file("image/jpeg", thumbnail).cacheFor(THUMBNAIL_CACHE_SECONDS)
    }

    private fun photo(request: HttpRequest): HttpResponse
    {
        val photo = app.library.fileFor(request.queryParam("name") ?: "") ?: return HttpResponse.text(404, "Not found")
        return HttpResponse.file(mimeTypeFor(photo.name), photo)
    }

    private fun upload(request: HttpRequest, session: SessionManager.Session): HttpResponse
    {
        if (!session.csrfMatches(request.header("x-csrf-token")))
        {
            return HttpResponse.text(403, "Invalid form token. Reload the page and try again.")
        }
        val requestedName = request.queryParam("name") ?: return HttpResponse.text(400, "Missing file name")
        val expectedCrc = UploadIntegrity.parseCrc32(request.header(UploadIntegrity.HEADER))
            ?: return HttpResponse.text(400, "Missing upload checksum. Reload the page and try again.")
        val length = request.contentLength
        if (length <= 0)
        {
            return HttpResponse.text(400, "The file is empty")
        }
        if (length > MAX_UPLOAD_BYTES)
        {
            return HttpResponse.text(413, "The file is larger than ${MAX_UPLOAD_BYTES / (1024 * 1024)} MB")
        }

        val snapshot = app.library.snapshot()
        val root = snapshot.root
        if (snapshot.status != PhotoLibrary.Status.READY || root == null)
        {
            return HttpResponse.text(503, cardProblem(snapshot.status))
        }
        if (root.usableSpace < length + FREE_SPACE_MARGIN_BYTES)
        {
            return HttpResponse.text(507, "Not enough free space on the SD card")
        }

        val temp = app.library.newTempFile() ?: return HttpResponse.text(503, cardProblem(snapshot.status))
        try
        {
            val written = UploadIntegrity.writeSynced(request.body, temp)
            if (written.bytes != length)
            {
                return HttpResponse.text(400, "The upload was incomplete")
            }
            if (written.crc32 != expectedCrc)
            {
                return HttpResponse.text(400, "The photo was corrupted on the way. Try again.")
            }
            if (UploadIntegrity.crc32Of(temp) != expectedCrc)
            {
                return HttpResponse.text(500, "The SD card did not store the photo correctly. Try again or check the card.")
            }
            val extension = ImageProbe.photoExtension(temp)
                ?: return HttpResponse.text(415, "Only JPEG, PNG and WebP photos are supported")
            val stored = app.library.commit(temp, FileNames.sanitize(requestedName, extension))
                ?: return HttpResponse.text(500, "Could not save the photo. The card may be full or read-only.")
            return HttpResponse.text(200, stored)
        }
        catch (e: IOException)
        {
            return HttpResponse.text(500, "Could not write the photo to the SD card")
        }
        finally
        {
            if (temp.exists())
            {
                temp.delete()
            }
        }
    }

    /** A new version of OwnYourFrame from tools/update.ps1. Android then asks for a tap on the frame to install it. */
    private fun update(request: HttpRequest, session: SessionManager.Session): HttpResponse
    {
        if (!session.csrfMatches(request.header("x-csrf-token")))
        {
            return HttpResponse.text(403, "Invalid form token. Sign in again and retry.")
        }
        val expectedHash = request.header(UploadIntegrity.UPDATE_HASH_HEADER)?.lowercase()
        if (expectedHash == null || expectedHash.length != SHA256_HEX_LENGTH)
        {
            return HttpResponse.text(400, "Missing SHA-256 checksum. Send updates with tools\\update.ps1.")
        }
        val length = request.contentLength
        if (length <= 0)
        {
            return HttpResponse.text(400, "The file is empty")
        }
        if (length > MAX_UPDATE_BYTES)
        {
            return HttpResponse.text(413, "The file is larger than ${MAX_UPDATE_BYTES / (1024 * 1024)} MB")
        }
        synchronized(UPDATE_LOCK) {
            val apk = File(app.cacheDir, "update.apk")
            try
            {
                val written = UploadIntegrity.writeSynced(request.body, apk)
                if (written.bytes != length)
                {
                    return HttpResponse.text(400, "The upload was incomplete. Nothing was installed; try again.")
                }
                // Hashed from the stored file, so both the transfer and the write to storage are checked.
                if (UploadIntegrity.sha256Of(apk) != expectedHash)
                {
                    return HttpResponse.text(400, "The update was damaged on the way (SHA-256 mismatch). Nothing was installed; try again.")
                }
                val problem = SelfUpdater(app).install(apk)
                if (problem != null)
                {
                    return HttpResponse.text(400, problem)
                }
                return HttpResponse.text(200, "Update sent. Tap Install on the frame to finish.")
            }
            catch (e: IOException)
            {
                return HttpResponse.text(500, "Could not receive the update")
            }
            finally
            {
                apk.delete()
            }
        }
    }

    /**
     * Answers "yes" when a photo with this name, size and CRC32 is already on the card, so a restarted batch skips
     * it instead of storing a duplicate.
     */
    private fun hasPhoto(request: HttpRequest): HttpResponse
    {
        val name = request.queryParam("name") ?: return HttpResponse.text(400, "Missing file name")
        val size = request.queryParam("size")?.toLongOrNull() ?: return HttpResponse.text(400, "Missing size")
        val crc = UploadIntegrity.parseCrc32(request.queryParam("crc")) ?: return HttpResponse.text(400, "Missing checksum")
        var extension = FileNames.extensionOf(name)
        if (extension == "jpeg")
        {
            extension = "jpg"
        }
        val existing = app.library.fileFor(FileNames.sanitize(name, extension))
        val identical = existing != null && existing.length() == size && UploadIntegrity.crc32Of(existing) == crc
        if (identical)
        {
            return HttpResponse.text(200, "yes")
        }
        return HttpResponse.text(200, "no")
    }

    private fun delete(request: HttpRequest, session: SessionManager.Session): HttpResponse
    {
        val form = request.readForm(MAX_FORM_BYTES)
        if (!session.csrfMatches(form["csrf"]?.firstOrNull()))
        {
            return HttpResponse.text(403, "Invalid form token. Reload the page and try again.")
        }
        var deleted = 0
        for (name in form["name"] ?: emptyList())
        {
            if (app.library.delete(name))
            {
                deleted++
            }
        }
        val page = form["page"]?.firstOrNull()?.toIntOrNull() ?: 0
        return HttpResponse.redirect("/?page=$page&deleted=$deleted")
    }

    private fun noticeFor(request: HttpRequest): String?
    {
        val deleted = request.queryParam("deleted")?.toIntOrNull() ?: return null
        if (deleted == 1)
        {
            return "1 photo deleted"
        }
        return "$deleted photos deleted"
    }

    private fun cardProblem(status: PhotoLibrary.Status): String
    {
        if (status == PhotoLibrary.Status.NO_PERMISSION)
        {
            return "OwnYourFrame does not have All files access. Grant it in OwnYourFrame's settings on the frame."
        }
        return "No SD card is mounted in the frame."
    }

    private fun asset(path: String, contentType: String): HttpResponse
    {
        val bytes = assets.open(path).use { it.readBytes() }
        return HttpResponse.bytes(contentType, bytes)
    }

    private fun isAllowedHost(host: String?): Boolean
    {
        return host == "$hostAddress:$port" || host == hostAddress
    }

    private fun mimeTypeFor(name: String): String
    {
        return when (FileNames.extensionOf(name))
        {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }

    companion object
    {
        const val PORT = 8080
        private const val SESSION_COOKIE = "ownyourframe_session"
        private const val PAGE_SIZE = 60
        private const val MAX_FORM_BYTES = 64 * 1024
        private const val MAX_UPLOAD_BYTES = 50L * 1024 * 1024
        private const val MAX_UPDATE_BYTES = 64L * 1024 * 1024
        private const val SHA256_HEX_LENGTH = 64
        private val UPDATE_LOCK = Any()
        private const val FREE_SPACE_MARGIN_BYTES = 16L * 1024 * 1024
        private const val THUMBNAIL_CACHE_SECONDS = 86_400
    }
}
