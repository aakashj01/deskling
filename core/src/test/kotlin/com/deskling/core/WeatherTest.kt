package com.deskling.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WeatherTest {
    private val base = 1_765_540_800L // a quarter-hour boundary
    private fun json(rain: List<Double>, hourlyChance: List<Int> = listOf(0, 0, 0, 0, 0, 0, 0), code: Int = 3) = """
        {"latitude":51.5,"longitude":-0.12,"utc_offset_seconds":0,
         "current":{"time":$base,"interval":900,"temperature_2m":7.4,"apparent_temperature":4.9,"relative_humidity_2m":81,"weather_code":$code,"is_day":1,"wind_speed_10m":14.2},
         "hourly":{"time":[${(0 until hourlyChance.size).joinToString { (base + it * 3600).toString() }}],
                   "temperature_2m":[${hourlyChance.joinToString { "7.0" }}],
                   "precipitation_probability":[${hourlyChance.joinToString()}],
                   "weather_code":[${hourlyChance.joinToString { "3" }}]},
         "minutely_15":{"time":[${rain.indices.joinToString { (base + it * 900).toString() }}],"precipitation":[${rain.joinToString()}]},
         "daily":{"time":[$base],"weather_code":[61],"temperature_2m_max":[9.1],"temperature_2m_min":[3.2],
                  "sunrise":[${base + 3600}],"sunset":[${base + 30000}],"precipitation_probability_max":[80],"uv_index_max":[1.2]}}
    """.trimIndent()

    @Test fun parsesForecast() {
        val w = OpenMeteo.parseForecast(json(listOf(0.0, 0.0)), false, 1L)
        assertEquals(7.4, w.current.temp, 0.001)
        assertEquals(81, w.current.humidity)
        assertTrue(w.current.isDay)
        assertEquals(Condition.CLOUDY, w.condition)
        assertEquals(1, w.daily.size)
        assertEquals(9.1, w.daily[0].max, 0.001)
        assertEquals(7, w.hourly.size)
    }

    @Test fun rainSoonFromMinutely() {
        val w = OpenMeteo.parseForecast(json(listOf(0.0, 0.0, 0.0, 0.4, 0.6)), false, 1L)
        val o = OpenMeteo.rainOutlook(w, Instant.ofEpochSecond(base + 300))
        assertEquals(RainOutlook.RainSoon(40, null), o)
        assertEquals("Rain in 40 min", OpenMeteo.describe(o))
    }

    @Test fun rainingNowAndStops() {
        val w = OpenMeteo.parseForecast(json(listOf(0.5, 0.3, 0.0)), false, 1L)
        val o = OpenMeteo.rainOutlook(w, Instant.ofEpochSecond(base))
        assertEquals(RainOutlook.RainingNow(30), o)
    }

    @Test fun hourlyFallbackAndDry() {
        val w = OpenMeteo.parseForecast(json(listOf(0.0, 0.0), listOf(10, 20, 70, 0, 0, 0, 0)), false, 1L)
        assertEquals(RainOutlook.RainSoon(120, 70), OpenMeteo.rainOutlook(w, Instant.ofEpochSecond(base)))
        val dry = OpenMeteo.parseForecast(json(listOf(0.0, 0.0)), false, 1L)
        assertEquals(RainOutlook.Dry, OpenMeteo.rainOutlook(dry, Instant.ofEpochSecond(base)))
    }

    @Test fun wmoCodes() {
        assertEquals(Condition.THUNDER, Condition.fromWmo(95))
        assertEquals(Condition.SNOW, Condition.fromWmo(73))
        assertTrue(Condition.fromWmo(81).isWet)
    }

    @Test fun geocode() {
        val places = OpenMeteo.parseGeocode("""{"results":[{"id":1,"name":"Pune","latitude":18.52,"longitude":73.85,"country":"India","admin1":"Maharashtra","timezone":"Asia/Kolkata"}]}""")
        assertEquals("Pune, Maharashtra, India", places.single().display)
        assertEquals(0, OpenMeteo.parseGeocode("""{"generationtime_ms":0.1}""").size)
        assertTrue(OpenMeteo.geocodeUrl("New York").contains("name=New+York"))
    }
}
