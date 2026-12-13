package com.deskling.core

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64

/** Turns the calendar links people paste into addresses that serve iCal data. */
object CalendarLinks {
    /** An https iCal address for [raw], or null if it isn't a web link at all. */
    fun normalize(raw: String): String? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        if (s.startsWith("webcal://", ignoreCase = true)) s = "https://" + s.substring(9)
        if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) return null
        val uri = runCatching { URI(s) }.getOrNull() ?: return null
        if (uri.host?.lowercase() == "calendar.google.com" && uri.path?.contains("/ical/") != true) {
            val q = query(uri.rawQuery)
            val id = q["cid"]?.let(::decodeCid) ?: q["src"]
            if (!id.isNullOrBlank()) return googleIcal(id)
        }
        return s
    }

    /** Google's address for a calendar that has been made public. */
    fun googleIcal(calendarId: String) =
        "https://calendar.google.com/calendar/ical/" + URLEncoder.encode(calendarId, "UTF-8") + "/public/basic.ics"

    fun isGooglePublic(url: String) = url.startsWith("https://calendar.google.com/calendar/ical/") && url.contains("/public/")

    private fun decodeCid(cid: String): String? {
        val clean = cid.trim().replace(' ', '+').replace('-', '+').replace('_', '/')
        val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
        return runCatching { String(Base64.getDecoder().decode(padded), Charsets.UTF_8) }.getOrNull()
            ?.takeIf { it.isNotBlank() && it.all { c -> c.code in 0x21..0x7e } }
    }

    private fun query(raw: String?): Map<String, String> =
        raw.orEmpty().split('&').mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i) to URLDecoder.decode(part.substring(i + 1), "UTF-8")
        }.toMap()
}
