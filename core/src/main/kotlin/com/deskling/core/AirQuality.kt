package com.deskling.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.util.Locale
import kotlin.math.roundToInt

/** Air quality and UV for the chosen city, from the Open-Meteo air quality service (CAMS data). */
@Serializable
data class AirQuality(
    val fetchedAt: Long,
    val usAqi: Int? = null,
    val europeanAqi: Int? = null,
    /** Fine particles, µg/m³. */
    val pm25: Double? = null,
    val pm10: Double? = null,
    val uvNow: Double? = null,
    /** Highest UV index between now and the end of the local day, and when it happens (epoch s). */
    val uvPeak: Double? = null,
    val uvPeakAt: Long? = null,
)

enum class AqiScale(val label: String) { US("US AQI"), EUROPEAN("European AQI") }

/** One step on a scale: [level] runs 0 (best) to 5 (worst) so colours can be shared. */
data class Band(val level: Int, val label: String, val advice: String)

object AirLevels {
    private val advice = listOf(
        "Good day to open a window",
        "Fine for most people",
        "Sensitive people: go easy outdoors",
        "Keep windows shut; limit time outside",
        "Stay indoors if you can",
        "Avoid going outside",
    )

    /** US EPA breakpoints. */
    fun us(aqi: Int): Band = when {
        aqi <= 50 -> Band(0, "Good", advice[0])
        aqi <= 100 -> Band(1, "Moderate", advice[1])
        aqi <= 150 -> Band(2, "Unhealthy for sensitive groups", advice[2])
        aqi <= 200 -> Band(3, "Unhealthy", advice[3])
        aqi <= 300 -> Band(4, "Very unhealthy", advice[4])
        else -> Band(5, "Hazardous", advice[5])
    }

    /** European Environment Agency bands. */
    fun european(aqi: Int): Band = when {
        aqi <= 20 -> Band(0, "Good", advice[0])
        aqi <= 40 -> Band(1, "Fair", advice[1])
        aqi <= 60 -> Band(2, "Moderate", advice[2])
        aqi <= 80 -> Band(3, "Poor", advice[3])
        aqi <= 100 -> Band(4, "Very poor", advice[4])
        else -> Band(5, "Extremely poor", advice[5])
    }

    /** The reading and its band on [scale], or null when the service sent none. */
    fun aqi(air: AirQuality, scale: AqiScale): Pair<Int, Band>? = when (scale) {
        AqiScale.US -> air.usAqi?.let { it to us(it) }
        AqiScale.EUROPEAN -> air.europeanAqi?.let { it to european(it) }
    }

    /** WHO UV index categories. Levels 0, 1, 2, 3, 5 so "extreme" shares the worst colour. */
    fun uv(index: Double): Band {
        val i = index.roundToInt()
        return when {
            i <= 2 -> Band(0, "Low", "No sun protection needed")
            i <= 5 -> Band(1, "Moderate", "Sunscreen if you're out at midday")
            i <= 7 -> Band(2, "High", "Sunscreen, hat and shade at midday")
            i <= 10 -> Band(3, "Very high", "Avoid the midday sun")
            else -> Band(5, "Extreme", "Stay in the shade")
        }
    }

    /** UV index as people expect to see it: a whole number. */
    fun uvText(index: Double): String = index.roundToInt().coerceAtLeast(0).toString()
}

object OpenMeteoAir {
    fun url(lat: Double, lon: Double): String =
        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${fmt(lat)}&longitude=${fmt(lon)}" +
            "&current=us_aqi,european_aqi,pm2_5,pm10,uv_index" +
            "&hourly=uv_index&timezone=auto&forecast_days=2&timeformat=unixtime"

    private fun fmt(d: Double) = String.format(Locale.US, "%.4f", d)
    private fun JsonElement?.dOrNull(): Double? = (this as? JsonPrimitive)?.doubleOrNull
    private fun JsonElement?.iOrNull(): Int? = (this as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.roundToInt() }

    /**
     * Reads the service's answer. The UV peak looks from the current hour to local midnight,
     * using the offset the service reports for the city.
     */
    fun parse(json: String, fetchedAt: Long): AirQuality {
        val root = DeskJson.parseToJsonElement(json).jsonObject
        val cur = root["current"]?.jsonObject
        val offset = (root["utc_offset_seconds"] as? JsonPrimitive)?.longOrNull ?: 0L
        val nowS = (cur?.get("time") as? JsonPrimitive)?.longOrNull ?: (fetchedAt / 1000)
        var peak: Double? = null
        var peakAt: Long? = null
        root["hourly"]?.jsonObject?.let { h ->
            val times = h["time"] as? JsonArray ?: return@let
            val uv = h["uv_index"] as? JsonArray ?: return@let
            val dayEnd = Math.floorDiv(nowS + offset, 86_400L) * 86_400L + 86_400L - offset
            val hourStart = nowS - Math.floorMod(nowS + offset, 3600L)
            for (i in times.indices) {
                val t = (times[i] as? JsonPrimitive)?.longOrNull ?: continue
                if (t < hourStart || t >= dayEnd) continue
                val v = uv.getOrNull(i).dOrNull() ?: continue
                if (peak == null || v > peak!!) { peak = v; peakAt = t }
            }
        }
        return AirQuality(
            fetchedAt = fetchedAt,
            usAqi = cur?.get("us_aqi").iOrNull(),
            europeanAqi = cur?.get("european_aqi").iOrNull(),
            pm25 = cur?.get("pm2_5").dOrNull(),
            pm10 = cur?.get("pm10").dOrNull(),
            uvNow = cur?.get("uv_index").dOrNull(),
            uvPeak = peak,
            uvPeakAt = peakAt,
        )
    }
}
