package io.github.alexmuraru27.ownyourframe.web

import io.github.alexmuraru27.ownyourframe.Formats
import java.net.URLEncoder

/** Server-rendered HTML pages. Every dynamic value goes through [escape] or [encode]. */
object WebPages
{
    class GalleryItem(val name: String, val lastModified: Long)

    class GalleryModel(
        val items: List<GalleryItem>,
        val page: Int,
        val pageCount: Int,
        val totalPhotos: Int,
        val freeBytes: Long,
        val csrfToken: String,
        val username: String,
        val notice: String?,
        val cardProblem: String?
    )

    private val uploadIcon = icon("M12 15V3m-4 4 4-4 4 4M4 15v4a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-4")
    private val previousIcon = icon("m15 6-6 6 6 6")
    private val nextIcon = icon("m9 6 6 6-6 6")
    private val closeIcon = icon("m6 6 12 12M18 6 6 18")

    private fun icon(path: String): String
    {
        return "<svg viewBox=\"0 0 24 24\" aria-hidden=\"true\" fill=\"none\" stroke=\"currentColor\" " +
            "stroke-width=\"1.8\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"$path\"/></svg>"
    }

    fun login(error: String?): String
    {
        val body = StringBuilder()
        body.append("<main class=\"login-page\"><form class=\"card login-card\" method=\"post\" action=\"/login\">")
        body.append("<img class=\"login-logo\" src=\"/static/icon.svg\" alt=\"\">")
        body.append("<h1>OwnYourFrame</h1>")
        body.append("<p class=\"muted\">Sign in to manage the photos on your frame.</p>")
        if (error != null)
        {
            body.append("<p class=\"alert\" role=\"alert\">").append(escape(error)).append("</p>")
        }
        body.append(
            "<label class=\"field\"><span>Username</span>" +
                "<input name=\"username\" autocomplete=\"username\" autocapitalize=\"none\" required autofocus></label>" +
                "<label class=\"field\"><span>Password</span>" +
                "<input name=\"password\" type=\"password\" autocomplete=\"current-password\" required></label>" +
                "<button class=\"btn primary wide\" type=\"submit\">Sign in</button>" +
                "</form></main>"
        )
        return layout("OwnYourFrame — Sign in", null, body.toString())
    }

    /** Shown after a QR-code login; moves on to the gallery by itself. */
    fun signedIn(): String
    {
        val body = "<meta http-equiv=\"refresh\" content=\"0; url=/\">" +
            "<main class=\"login-page\"><div class=\"card login-card\">" +
            "<img class=\"login-logo\" src=\"/static/icon.svg\" alt=\"\">" +
            "<h1>Signed in</h1>" +
            "<a class=\"btn primary wide\" href=\"/\">Open your photos</a>" +
            "</div></main>"
        return layout("OwnYourFrame — Signed in", null, body)
    }

    fun gallery(model: GalleryModel): String
    {
        val body = StringBuilder()
        appendTopBar(body, model)
        body.append("<main class=\"content\">")
        if (model.notice != null)
        {
            body.append("<div class=\"toast\" role=\"status\">").append(escape(model.notice)).append("</div>")
        }
        if (model.cardProblem != null)
        {
            body.append("<section class=\"card empty\"><h2>SD card unavailable</h2><p class=\"muted\">")
                .append(escape(model.cardProblem)).append("</p></section></main>")
            return layout("OwnYourFrame", model.csrfToken, body.toString())
        }

        appendUpload(body)
        appendGallery(body, model)
        appendPager(body, model)
        body.append("</main>")
        appendLightbox(body)
        return layout("OwnYourFrame", model.csrfToken, body.toString())
    }

    private fun appendTopBar(body: StringBuilder, model: GalleryModel)
    {
        body.append("<header class=\"topbar\"><div class=\"brand\"><img src=\"/static/icon.svg\" alt=\"\">OwnYourFrame</div>")
        if (model.cardProblem == null)
        {
            body.append("<div class=\"stats\"><span class=\"chip\">").append(model.totalPhotos).append(photoWord(model.totalPhotos))
                .append("</span><span class=\"chip\">").append(escape(Formats.bytes(model.freeBytes))).append(" free</span></div>")
        }
        body.append("<form class=\"account\" method=\"post\" action=\"/logout\">")
        body.append(csrfField(model.csrfToken))
        body.append("<span class=\"user\">").append(escape(model.username)).append("</span>")
        body.append("<button class=\"btn ghost\" type=\"submit\">Log out</button></form></header>")
    }

    private fun appendUpload(body: StringBuilder)
    {
        body.append("<section class=\"card upload\">")
        body.append("<input id=\"file-input\" type=\"file\" multiple accept=\"image/jpeg,image/png,image/webp\" hidden>")
        body.append("<button id=\"drop-zone\" class=\"drop-zone\" type=\"button\">").append(uploadIcon)
        body.append("<strong>Add photos</strong><span>Tap to choose, or drop them here</span>")
        body.append("<small>JPEG, PNG or WebP · up to 50 MB each</small></button>")
        body.append(
            "<div id=\"upload-status\" class=\"upload-status\" hidden>" +
                "<div class=\"upload-head\"><strong id=\"upload-title\"></strong><span id=\"upload-bytes\" class=\"muted\"></span></div>" +
                "<progress id=\"upload-progress\" max=\"100\" value=\"0\"></progress>" +
                "<div id=\"upload-detail\" class=\"muted\"></div>" +
                "<ul id=\"upload-errors\" class=\"upload-errors\"></ul></div></section>"
        )
    }

    private fun appendGallery(body: StringBuilder, model: GalleryModel)
    {
        if (model.items.isEmpty())
        {
            body.append("<section class=\"card empty\"><h2>No photos yet</h2>")
            body.append("<p class=\"muted\">Add photos above and they appear on the frame within seconds.</p></section>")
            return
        }
        body.append("<form id=\"delete-form\" method=\"post\" action=\"/delete\">")
        body.append(csrfField(model.csrfToken))
        body.append("<input type=\"hidden\" name=\"page\" value=\"").append(model.page).append("\">")
        body.append("<div class=\"section-head\"><h2>Photos</h2>")
        body.append("<label class=\"select-all\"><input type=\"checkbox\" id=\"select-all\"> Select all on this page</label></div>")
        body.append("<ul class=\"grid\">")
        for (item in model.items)
        {
            val encoded = encode(item.name)
            val escaped = escape(item.name)
            body.append("<li class=\"tile\">")
            body.append("<a class=\"photo-link\" href=\"/photo?name=").append(encoded).append("\" data-name=\"").append(escaped).append("\">")
            body.append("<img loading=\"lazy\" alt=\"").append(escaped).append("\" src=\"/thumb?name=").append(encoded)
                .append("&amp;v=").append(item.lastModified).append("\"></a>")
            body.append("<label class=\"pick\" title=\"Select\"><input type=\"checkbox\" name=\"name\" value=\"").append(escaped)
                .append("\"><span class=\"check\" aria-hidden=\"true\"></span><span class=\"sr-only\">Select ").append(escaped)
                .append("</span></label>")
            body.append("<span class=\"caption\">").append(escaped).append("</span></li>")
        }
        body.append("</ul>")
        body.append("<div id=\"action-bar\" class=\"action-bar\" hidden><span id=\"selected-count\">0 selected</span>")
        body.append("<button id=\"clear-selection\" class=\"btn ghost\" type=\"button\">Cancel</button>")
        body.append("<button class=\"btn danger\" type=\"submit\">Delete</button></div>")
        body.append("</form>")
    }

    private fun appendPager(body: StringBuilder, model: GalleryModel)
    {
        if (model.pageCount <= 1)
        {
            return
        }
        body.append("<nav class=\"pager\" aria-label=\"Pages\">")
        if (model.page > 0)
        {
            body.append("<a class=\"btn ghost\" href=\"/?page=").append(model.page - 1)
                .append("\">").append(previousIcon).append("Previous</a>")
        }
        body.append("<span class=\"muted\">Page ").append(model.page + 1).append(" of ").append(model.pageCount).append("</span>")
        if (model.page < model.pageCount - 1)
        {
            body.append("<a class=\"btn ghost\" href=\"/?page=").append(model.page + 1)
                .append("\">Next").append(nextIcon).append("</a>")
        }
        body.append("</nav>")
    }

    private fun appendLightbox(body: StringBuilder)
    {
        body.append(
            "<div id=\"lightbox\" class=\"lightbox\" hidden role=\"dialog\" aria-modal=\"true\" aria-label=\"Photo viewer\">" +
                "<button class=\"lb-btn lb-close\" type=\"button\" aria-label=\"Close\">$closeIcon</button>" +
                "<button class=\"lb-btn lb-prev\" type=\"button\" aria-label=\"Previous photo\">$previousIcon</button>" +
                "<img id=\"lightbox-image\" alt=\"\">" +
                "<button class=\"lb-btn lb-next\" type=\"button\" aria-label=\"Next photo\">$nextIcon</button>" +
                "<div id=\"lightbox-caption\" class=\"lb-caption\"></div></div>"
        )
    }

    private fun layout(title: String, csrfToken: String?, body: String): String
    {
        val html = StringBuilder()
        html.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">")
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        html.append("<meta name=\"theme-color\" content=\"#101316\">")
        if (csrfToken != null)
        {
            html.append("<meta name=\"csrf\" content=\"").append(escape(csrfToken)).append("\">")
        }
        html.append("<title>").append(escape(title)).append("</title>")
        html.append("<link rel=\"icon\" href=\"/static/icon.svg\" type=\"image/svg+xml\">")
        html.append("<link rel=\"stylesheet\" href=\"/static/style.css\">")
        html.append("<script src=\"/static/app.js\" defer></script></head><body>")
        html.append(body)
        html.append("</body></html>")
        return html.toString()
    }

    private fun photoWord(count: Int): String
    {
        if (count == 1)
        {
            return " photo"
        }
        return " photos"
    }

    private fun csrfField(token: String): String
    {
        return "<input type=\"hidden\" name=\"csrf\" value=\"" + escape(token) + "\">"
    }

    fun escape(text: String): String
    {
        val out = StringBuilder(text.length + 16)
        for (ch in text)
        {
            when (ch)
            {
                '&' -> out.append("&amp;")
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                '"' -> out.append("&quot;")
                '\'' -> out.append("&#39;")
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    private fun encode(text: String): String
    {
        return URLEncoder.encode(text, "UTF-8")
    }
}
