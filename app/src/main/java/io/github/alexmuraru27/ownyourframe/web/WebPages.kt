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

    fun login(error: String?): String
    {
        val body = StringBuilder()
        body.append("<main class=\"login\"><h1>OwnYourFrame</h1>")
        if (error != null)
        {
            body.append("<p class=\"error\">").append(escape(error)).append("</p>")
        }
        body.append(
            "<form method=\"post\" action=\"/login\">" +
                "<label>Username<input name=\"username\" autocomplete=\"username\" required></label>" +
                "<label>Password<input name=\"password\" type=\"password\" autocomplete=\"current-password\" required></label>" +
                "<button type=\"submit\">Log in</button>" +
                "</form></main>"
        )
        return layout("OwnYourFrame — Log in", null, body.toString())
    }

    fun gallery(model: GalleryModel): String
    {
        val body = StringBuilder()
        body.append("<header><h1>OwnYourFrame</h1><form method=\"post\" action=\"/logout\">")
        body.append(csrfField(model.csrfToken))
        body.append("<span>").append(escape(model.username)).append("</span> <button type=\"submit\">Log out</button></form></header>")

        body.append("<main>")
        if (model.notice != null)
        {
            body.append("<p class=\"notice\">").append(escape(model.notice)).append("</p>")
        }
        if (model.cardProblem != null)
        {
            body.append("<p class=\"error\">").append(escape(model.cardProblem)).append("</p></main>")
            return layout("OwnYourFrame", model.csrfToken, body.toString())
        }

        appendUpload(body)
        body.append("<p class=\"summary\">").append(model.totalPhotos).append(" photos · ")
            .append(escape(Formats.bytes(model.freeBytes))).append(" free</p>")
        appendGallery(body, model)
        appendPager(body, model)
        body.append("</main>")
        return layout("OwnYourFrame", model.csrfToken, body.toString())
    }

    private fun appendUpload(body: StringBuilder)
    {
        body.append(
            "<section class=\"upload\">" +
                "<label id=\"drop-zone\" class=\"drop-zone\">" +
                "<input id=\"file-input\" type=\"file\" multiple accept=\"image/jpeg,image/png,image/webp\">" +
                "<span>Tap to choose photos, or drop them here</span></label>" +
                "<ul id=\"upload-list\" class=\"upload-list\"></ul></section>"
        )
    }

    private fun appendGallery(body: StringBuilder, model: GalleryModel)
    {
        if (model.items.isEmpty())
        {
            body.append("<p>No photos on the card yet.</p>")
            return
        }
        body.append("<form id=\"delete-form\" method=\"post\" action=\"/delete\">")
        body.append(csrfField(model.csrfToken))
        body.append("<input type=\"hidden\" name=\"page\" value=\"").append(model.page).append("\">")
        body.append("<div class=\"toolbar\"><label><input type=\"checkbox\" id=\"select-all\"> Select all on this page</label>")
        body.append("<button type=\"submit\" class=\"danger\">Delete selected</button></div>")
        body.append("<ul class=\"grid\">")
        for (item in model.items)
        {
            val encoded = encode(item.name)
            val escaped = escape(item.name)
            body.append("<li><a href=\"/photo?name=").append(encoded).append("\" target=\"_blank\" rel=\"noopener\">")
            body.append("<img loading=\"lazy\" alt=\"").append(escaped).append("\" src=\"/thumb?name=").append(encoded)
                .append("&amp;v=").append(item.lastModified).append("\"></a>")
            body.append("<label><input type=\"checkbox\" name=\"name\" value=\"").append(escaped).append("\"> ")
                .append(escaped).append("</label></li>")
        }
        body.append("</ul></form>")
    }

    private fun appendPager(body: StringBuilder, model: GalleryModel)
    {
        if (model.pageCount <= 1)
        {
            return
        }
        body.append("<nav class=\"pager\">")
        if (model.page > 0)
        {
            body.append("<a href=\"/?page=").append(model.page - 1).append("\">‹ Previous</a>")
        }
        body.append("<span>Page ").append(model.page + 1).append(" of ").append(model.pageCount).append("</span>")
        if (model.page < model.pageCount - 1)
        {
            body.append("<a href=\"/?page=").append(model.page + 1).append("\">Next ›</a>")
        }
        body.append("</nav>")
    }

    private fun layout(title: String, csrfToken: String?, body: String): String
    {
        val html = StringBuilder()
        html.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">")
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        if (csrfToken != null)
        {
            html.append("<meta name=\"csrf\" content=\"").append(escape(csrfToken)).append("\">")
        }
        html.append("<title>").append(escape(title)).append("</title>")
        html.append("<link rel=\"stylesheet\" href=\"/static/style.css\">")
        html.append("<script src=\"/static/app.js\" defer></script></head><body>")
        html.append(body)
        html.append("</body></html>")
        return html.toString()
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
