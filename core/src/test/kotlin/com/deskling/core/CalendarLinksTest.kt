package com.deskling.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class CalendarLinksTest {
    private val id = "someone.example@gmail.com"
    private val ical = "https://calendar.google.com/calendar/ical/someone.example%40gmail.com/public/basic.ics"
    private fun b64(s: String, pad: Boolean = false) =
        Base64.getEncoder().encodeToString(s.toByteArray()).let { if (pad) it else it.trimEnd('=') }

    @Test fun googleShareLinkBecomesIcal() {
        assertEquals(ical, CalendarLinks.normalize("https://calendar.google.com/calendar/u/0?cid=${b64(id)}"))
        assertEquals(ical, CalendarLinks.normalize("https://calendar.google.com/calendar/u/0?cid=${b64(id, pad = true)}"))
        assertEquals(ical, CalendarLinks.normalize("https://calendar.google.com/calendar/r?cid=${b64(id)}&pli=1"))
    }

    @Test fun googleEmbedLinkBecomesIcal() {
        assertEquals(ical, CalendarLinks.normalize("https://calendar.google.com/calendar/embed?src=someone.example%40gmail.com&ctz=Europe%2FLondon"))
    }

    @Test fun webcalBecomesHttps() {
        assertEquals("https://p01-caldav.icloud.com/published/2/abc", CalendarLinks.normalize("webcal://p01-caldav.icloud.com/published/2/abc"))
    }

    @Test fun icalLinksPassThrough() {
        val secret = "https://calendar.google.com/calendar/ical/x%40gmail.com/private-abc123/basic.ics"
        assertEquals(secret, CalendarLinks.normalize("  $secret "))
    }

    @Test fun rejectsNonLinks() {
        assertNull(CalendarLinks.normalize("hello"))
        assertNull(CalendarLinks.normalize(""))
    }

    @Test fun recognisesPublicGoogleAddress() {
        assertEquals(true, CalendarLinks.isGooglePublic(ical))
        assertEquals(false, CalendarLinks.isGooglePublic("https://calendar.google.com/calendar/ical/x%40gmail.com/private-abc/basic.ics"))
    }
}
