package com.deskling.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class AirQualityTest {
    // India is UTC+5:30, so local hours fall on UTC half hours: a good test of the day maths.
    private val offset = 19_800
    private fun at(h: Int, m: Int = 0, day: Int = 13) =
        LocalDateTime.of(2026, 12, day, h, m).toEpochSecond(ZoneOffset.ofTotalSeconds(offset))

    private fun sample(nowH: Int, nowM: Int): String {
        val hours = (0 until 48).map { at(0) + it * 3600L }
        // UV rises to 6 at 13:00 today and 7 at 12:00 tomorrow.
        val uv = (0 until 48).map { i ->
            val h = i % 24
            val peak = if (i < 24) 6.0 else 7.0
            if (h in 7..17) peak * (1 - kotlin.math.abs(h - 13) / 6.0) else 0.0
        }
        return """
            {"latitude":28.375,"longitude":75.625,"generationtime_ms":0.5,"utc_offset_seconds":$offset,
             "timezone":"Asia/Kolkata","timezone_abbreviation":"GMT+5:30",
             "current_units":{"time":"unixtime","interval":"seconds","us_aqi":"USAQI","european_aqi":"EAQI","pm2_5":"μg/m³","pm10":"μg/m³","uv_index":""},
             "current":{"time":${at(nowH, nowM)},"interval":900,"us_aqi":152,"european_aqi":61,"pm2_5":58.4,"pm10":91.0,"uv_index":2.35},
             "hourly_units":{"time":"unixtime","uv_index":""},
             "hourly":{"time":[${hours.joinToString(",")}],"uv_index":[${uv.joinToString(",")}]}}
        """.trimIndent()
    }

    @Test fun parsesCurrentReadingsAndTodaysPeak() {
        val a = OpenMeteoAir.parse(sample(10, 30), 1L)
        assertEquals(152, a.usAqi)
        assertEquals(61, a.europeanAqi)
        assertEquals(58.4, a.pm25!!, 0.001)
        assertEquals(2.35, a.uvNow!!, 0.001)
        assertEquals(6.0, a.uvPeak!!, 0.001)
        assertEquals(at(13), a.uvPeakAt)
    }

    @Test fun peakOnlyLooksAtTheRestOfToday() {
        // After the peak, the highest UV left today is the current hour's, never tomorrow's 7.
        val a = OpenMeteoAir.parse(sample(15, 45), 1L)
        assertEquals(at(15), a.uvPeakAt)
        assertEquals(4.0, a.uvPeak!!, 0.001)
        // Late evening: nothing left but zeros.
        assertEquals(0.0, OpenMeteoAir.parse(sample(22, 0), 1L).uvPeak!!, 0.001)
    }

    @Test fun missingValuesStayNull() {
        val a = OpenMeteoAir.parse("""{"utc_offset_seconds":0,"current":{"time":0,"us_aqi":null}}""", 5L)
        assertNull(a.usAqi); assertNull(a.uvNow); assertNull(a.uvPeak)
        assertNull(AirLevels.aqi(a, AqiScale.US))
    }

    @Test fun bandsFollowTheOfficialBreakpoints() {
        assertEquals("Good", AirLevels.us(50).label)
        assertEquals("Moderate", AirLevels.us(51).label)
        assertEquals("Unhealthy for sensitive groups", AirLevels.us(150).label)
        assertEquals("Unhealthy", AirLevels.us(151).label)
        assertEquals("Very unhealthy", AirLevels.us(300).label)
        assertEquals("Hazardous", AirLevels.us(301).label)
        assertEquals("Fair", AirLevels.european(40).label)
        assertEquals("Poor", AirLevels.european(61).label)
        assertEquals("Extremely poor", AirLevels.european(101).label)
        assertEquals("Low", AirLevels.uv(2.4).label)
        assertEquals("Moderate", AirLevels.uv(2.5).label) // rounds to 3
        assertEquals("High", AirLevels.uv(7.0).label)
        assertEquals("Very high", AirLevels.uv(10.4).label)
        assertEquals("Extreme", AirLevels.uv(11.0).label)
        assertEquals("3", AirLevels.uvText(2.5))
        val (value, band) = AirLevels.aqi(OpenMeteoAir.parse(sample(10, 30), 1L), AqiScale.US)!!
        assertEquals(152, value); assertEquals(3, band.level)
        assertEquals(3, AirLevels.aqi(OpenMeteoAir.parse(sample(10, 30), 1L), AqiScale.EUROPEAN)!!.second.level)
    }

    @Test fun urlAsksForTheRightFields() {
        val u = OpenMeteoAir.url(28.3667, 75.6)
        assertEquals(true, u.startsWith("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=28.3667&longitude=75.6000"))
        assertEquals(true, u.contains("current=us_aqi,european_aqi,pm2_5,pm10,uv_index"))
        assertEquals(true, u.contains("timeformat=unixtime"))
    }
}
