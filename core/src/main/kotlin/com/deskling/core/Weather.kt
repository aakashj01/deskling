package com.deskling.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.net.URLEncoder
import java.time.Instant
import java.util.Locale

enum class Condition(val label: String) {
    CLEAR("Clear"),
    MOSTLY_CLEAR("Mostly clear"),
    PARTLY_CLOUDY("Partly cloudy"),
    CLOUDY("Cloudy"),
    FOG("Fog"),
    DRIZZLE("Drizzle"),
    RAIN("Rain"),
    SNOW("Snow"),
    THUNDER("Thunderstorm");

    val isWet: Boolean get() = this == DRIZZLE || this == RAIN || this == THUNDER

    companion object {
        /** WMO weather interpretation codes, as used by Open-Meteo. */
        fun fromWmo(code: Int): Condition = when (code) {
            0 -> CLEAR
            1 -> MOSTLY_CLEAR
            2 -> PARTLY_CLOUDY
            3 -> CLOUDY
            45, 48 -> FOG
            51, 53, 55, 56, 57 -> DRIZZLE
            61, 63, 65, 66, 67, 80, 81, 82 -> RAIN
            71, 73, 75, 77, 85, 86 -> SNOW
            95, 96, 99 -> THUNDER
            else -> CLOUDY
        }
    }
}

@Serializable
data class Place(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val region: String = "",
    val country: String = "",
    val timezone: String = "",
) {
    val display: String get() = listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

@Serializable
data class CurrentWeather(
    val temp: Double,
    val feelsLike: Double,
    val humidity: Int,
    val code: Int,
    val isDay: Boolean,
    val wind: Double,
)

@Serializable
data class HourPoint(val time: Long, val temp: Double, val precipChance: Int, val code: Int)

@Serializable
data class DayPoint(
    val time: Long,
    val code: Int,
    val max: Double,
    val min: Double,
    val sunrise: Long,
    val sunset: Long,
    val precipChance: Int,
    val uvMax: Double,
)

@Serializable
data class RainPoint(val time: Long, val mm: Double)

@Serializable
data class WeatherSnapshot(
    val fetchedAt: Long,
    val fahrenheit: Boolean,
    val current: CurrentWeather,
    val hourly: List<HourPoint>,
    val daily: List<DayPoint>,
    val minutely: List<RainPoint>,
    val air: AirQuality? = null,
) {
    val condition: Condition get() = Condition.fromWmo(current.code)
}

sealed interface RainOutlook {
    /** Raining now; [stopsInMinutes] null if it won't stop within the forecast window. */
    data class RainingNow(val stopsInMinutes: Int?) : RainOutlook
    data class RainSoon(val inMinutes: Int, val chance: Int?) : RainOutlook
    data object Dry : RainOutlook
}

object OpenMeteo {
    fun forecastUrl(lat: Double, lon: Double, fahrenheit: Boolean): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${fmt(lat)}&longitude=${fmt(lon)}" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,wind_speed_10m" +
            "&hourly=temperature_2m,precipitation_probability,weather_code" +
            "&minutely_15=precipitation" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max,uv_index_max" +
            "&timezone=auto&forecast_days=5&forecast_minutely_15=24&timeformat=unixtime" +
            (if (fahrenheit) "&temperature_unit=fahrenheit&wind_speed_unit=mph" else "")

    fun geocodeUrl(query: String): String =
        "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(query.trim(), "UTF-8")}&count=8&language=en&format=json"

    private fun fmt(d: Double) = String.format(Locale.US, "%.4f", d)

    private fun JsonObject.arr(name: String): JsonArray? = this[name] as? JsonArray
    private fun JsonElement?.d(): Double = (this as? JsonPrimitive)?.doubleOrNull ?: 0.0
    private fun JsonElement?.i(): Int = (this as? JsonPrimitive)?.intOrNull ?: (this as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0
    private fun JsonElement?.l(): Long = (this as? JsonPrimitive)?.longOrNull ?: 0L

    fun parseForecast(json: String, fahrenheit: Boolean, fetchedAt: Long): WeatherSnapshot {
        val root = DeskJson.parseToJsonElement(json).jsonObject
        val cur = root["current"]!!.jsonObject
        val current = CurrentWeather(
            temp = cur["temperature_2m"].d(),
            feelsLike = cur["apparent_temperature"].d(),
            humidity = cur["relative_humidity_2m"].i(),
            code = cur["weather_code"].i(),
            isDay = (cur["is_day"] as? JsonPrimitive)?.let { it.intOrNull?.let { v -> v == 1 } ?: it.booleanOrNull } ?: true,
            wind = cur["wind_speed_10m"].d(),
        )
        val hourly = root["hourly"]?.jsonObject?.let { h ->
            val t = h.arr("time") ?: JsonArray(emptyList())
            t.indices.map { i ->
                HourPoint(t[i].l(), h.arr("temperature_2m")?.getOrNull(i).d(), h.arr("precipitation_probability")?.getOrNull(i).i(), h.arr("weather_code")?.getOrNull(i).i())
            }
        } ?: emptyList()
        val daily = root["daily"]?.jsonObject?.let { d ->
            val t = d.arr("time") ?: JsonArray(emptyList())
            t.indices.map { i ->
                DayPoint(
                    time = t[i].l(),
                    code = d.arr("weather_code")?.getOrNull(i).i(),
                    max = d.arr("temperature_2m_max")?.getOrNull(i).d(),
                    min = d.arr("temperature_2m_min")?.getOrNull(i).d(),
                    sunrise = d.arr("sunrise")?.getOrNull(i).l(),
                    sunset = d.arr("sunset")?.getOrNull(i).l(),
                    precipChance = d.arr("precipitation_probability_max")?.getOrNull(i).i(),
                    uvMax = d.arr("uv_index_max")?.getOrNull(i).d(),
                )
            }
        } ?: emptyList()
        val minutely = root["minutely_15"]?.jsonObject?.let { m ->
            val t = m.arr("time") ?: JsonArray(emptyList())
            t.indices.map { i -> RainPoint(t[i].l(), m.arr("precipitation")?.getOrNull(i).d()) }
        } ?: emptyList()
        return WeatherSnapshot(fetchedAt, fahrenheit, current, hourly, daily, minutely)
    }

    fun parseGeocode(json: String): List<Place> {
        val root = DeskJson.parseToJsonElement(json).jsonObject
        val results = root["results"]?.jsonArray ?: return emptyList()
        return results.mapNotNull { el ->
            val o = el.jsonObject
            val name = (o["name"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            Place(
                name = name,
                latitude = o["latitude"].d(),
                longitude = o["longitude"].d(),
                region = (o["admin1"] as? JsonPrimitive)?.content ?: "",
                country = (o["country"] as? JsonPrimitive)?.content ?: "",
                timezone = (o["timezone"] as? JsonPrimitive)?.content ?: "",
            )
        }
    }

    const val RAIN_MM_PER_15 = 0.1
    const val LIKELY_CHANCE = 60

    fun rainOutlook(w: WeatherSnapshot, now: Instant): RainOutlook {
        val nowS = now.epochSecond
        val slots = w.minutely.filter { it.time + 15 * 60 > nowS }
        if (slots.isNotEmpty()) {
            val first = slots.first()
            if (first.mm >= RAIN_MM_PER_15) {
                val dry = slots.firstOrNull { it.mm < RAIN_MM_PER_15 }
                return RainOutlook.RainingNow(dry?.let { ((it.time - nowS) / 60).toInt().coerceAtLeast(1) })
            }
            val wet = slots.firstOrNull { it.mm >= RAIN_MM_PER_15 }
            if (wet != null) return RainOutlook.RainSoon(((wet.time - nowS) / 60).toInt().coerceAtLeast(1), null)
        } else if (Condition.fromWmo(w.current.code).isWet) {
            return RainOutlook.RainingNow(null)
        }
        // Fall back to hourly chance within the next 6 hours.
        val soon = w.hourly.firstOrNull { it.time > nowS && it.time - nowS <= 6 * 3600 && it.precipChance >= LIKELY_CHANCE }
        if (soon != null) return RainOutlook.RainSoon(((soon.time - nowS) / 60).toInt().coerceAtLeast(1), soon.precipChance)
        return RainOutlook.Dry
    }

    fun describe(o: RainOutlook): String? = when (o) {
        is RainOutlook.RainingNow -> o.stopsInMinutes?.let { "Rain stops in ${minutes(it)}" } ?: "Raining"
        is RainOutlook.RainSoon -> "Rain in ${minutes(o.inMinutes)}" + (o.chance?.let { " ($it%)" } ?: "")
        RainOutlook.Dry -> null
    }

    fun minutes(m: Int): String = when {
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60} min"
    }
}
