package com.deskling.data

import com.deskling.core.OpenMeteoAir
import com.deskling.core.CalendarLinks
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.deskling.core.CalEvent
import com.deskling.core.IcsParser
import com.deskling.core.OpenMeteo
import com.deskling.core.Place
import com.deskling.core.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

object Http {
    suspend fun get(url: String, timeoutMs: Int = 15_000): String = withContext(Dispatchers.IO) {
        var u = url.trim()
        if (u.startsWith("webcal://", ignoreCase = true)) u = "https://" + u.substring(9)
        var conn = URL(u).openConnection() as HttpURLConnection
        var redirects = 0
        while (true) {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Deskling/1.0 (Android desk display)")
            val code = conn.responseCode
            if (code in 300..399 && redirects < 5) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                conn = URL(URL(u), loc).openConnection() as HttpURLConnection
                redirects++
                continue
            }
            if (code !in 200..299) { conn.disconnect(); throw IOException("HTTP $code") }
            break
        }
        conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
    }
}

class WeatherRepo(private val stores: Stores) {
    suspend fun refresh(place: Place, fahrenheit: Boolean): Result<WeatherSnapshot> = runCatching {
        val json = Http.get(OpenMeteo.forecastUrl(place.latitude, place.longitude, fahrenheit))
        val now = System.currentTimeMillis()
        // Air quality comes from a separate service; if it fails, the weather still updates and
        // the last reading is kept for up to three hours.
        val air = runCatching { OpenMeteoAir.parse(Http.get(OpenMeteoAir.url(place.latitude, place.longitude)), now) }.getOrNull()
            ?: stores.weather.value?.air?.takeIf { now - it.fetchedAt < 3 * 3_600_000L }
        val snap = OpenMeteo.parseForecast(json, fahrenheit, now).copy(air = air)
        stores.weather.update { snap }
        snap
    }

    suspend fun search(query: String): Result<List<Place>> = runCatching {
        if (query.isBlank()) emptyList() else OpenMeteo.parseGeocode(Http.get(OpenMeteo.geocodeUrl(query)))
    }
}

data class DeviceCalendar(val id: Long, val name: String, val account: String, val color: Int)

class CalendarRepo(private val context: Context, private val stores: Stores) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun deviceCalendars(): List<DeviceCalendar> {
        if (!hasPermission()) return emptyList()
        val out = ArrayList<DeviceCalendar>()
        val proj = arrayOf(
            CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.CALENDAR_COLOR,
        )
        runCatching {
            context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) out += DeviceCalendar(c.getLong(0), c.getString(1) ?: "Calendar", c.getString(2) ?: "", c.getInt(3))
            }
        }
        return out
    }

    private fun deviceEvents(from: Instant, to: Instant, hidden: Set<Long>, zone: ZoneId): List<CalEvent> {
        if (!hasPermission()) return emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from.toEpochMilli()); ContentUris.appendId(it, to.toEpochMilli())
        }.build()
        val proj = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME, CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CALENDAR_ID, CalendarContract.Instances.STATUS,
        )
        val out = ArrayList<CalEvent>()
        runCatching {
            context.contentResolver.query(uri, proj, null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
                while (c.moveToNext()) {
                    if (c.getLong(7) in hidden) continue
                    if (c.getInt(8) == CalendarContract.Instances.STATUS_CANCELED) continue
                    val allDay = c.getInt(3) == 1
                    var begin = c.getLong(1)
                    var end = c.getLong(2)
                    if (allDay) {
                        // All-day instances are stored at UTC midnight; move them to local midnight.
                        val d0 = Instant.ofEpochMilli(begin).atOffset(ZoneOffset.UTC).toLocalDate()
                        val d1 = Instant.ofEpochMilli(end).atOffset(ZoneOffset.UTC).toLocalDate()
                        begin = d0.atStartOfDay(zone).toInstant().toEpochMilli()
                        end = maxOf(d1, d0.plusDays(1)).atStartOfDay(zone).toInstant().toEpochMilli()
                    }
                    out += CalEvent(c.getString(0) ?: "(No title)", begin, end, allDay, c.getString(4)?.ifBlank { null }, c.getString(5) ?: "", c.getInt(6))
                }
            }
        }
        return out
    }

    /** Why one calendar link couldn't be read, in words for the settings screen. */
    class LinkProblem(val index: Int, val message: String)

    var problems: List<LinkProblem> = emptyList()
        private set

    private suspend fun fetchLink(link: String): String {
        val url = CalendarLinks.normalize(link) ?: throw IOException("Not a web link")
        val body = try {
            Http.get(url, 25_000)
        } catch (e: IOException) {
            if (CalendarLinks.isGooglePublic(url) && e.message?.startsWith("HTTP 4") == true) throw PrivateCalendar()
            throw e
        }
        if (!body.contains("BEGIN:VCALENDAR")) {
            if (CalendarLinks.isGooglePublic(url)) throw PrivateCalendar()
            throw IOException("That link opens a web page, not a calendar feed")
        }
        return body
    }

    private class PrivateCalendar : IOException("private")

    /** Reloads every source; keeps cached events for any source that fails (e.g. offline). */
    suspend fun refresh(settings: Settings): Result<Int> = runCatching {
        val zone = ZoneId.systemDefault()
        val from = LocalDate.now(zone).minusDays(1).atStartOfDay(zone).toInstant()
        val to = LocalDate.now(zone).plusDays(60).atStartOfDay(zone).toInstant()
        val cached = stores.events.value
        val all = ArrayList<CalEvent>()
        if (settings.useDeviceCalendar) all += withContext(Dispatchers.IO) { deviceEvents(from, to, settings.hiddenCalendarIds, zone) }
        val found = ArrayList<LinkProblem>()
        for ((i, link) in settings.icsLinks.withIndex()) {
            val src = "link$i"
            val parsed = runCatching { IcsParser.parse(fetchLink(link), from, to, zone, src) }
            parsed.exceptionOrNull()?.let { e ->
                found += LinkProblem(i, when {
                    e is PrivateCalendar -> "This Google calendar is private, so its share link can't be read. In Google Calendar on a computer, open Settings › your calendar › \"Secret address in iCal format\" and add that link instead. Or turn on phone calendars above."
                    e is java.net.UnknownHostException || e is java.net.SocketTimeoutException -> "Couldn't reach it. Check the internet connection."
                    else -> e.message ?: "Couldn't read it"
                })
            }
            all += parsed.getOrElse { cached.filter { it.source == src } }
        }
        problems = found
        val sorted = all.sortedBy { it.startMs }
        stores.events.update { sorted }
        sorted.size
    }
}
