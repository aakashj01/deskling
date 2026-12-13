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
    /** India's National AQI (CPCB), worked out on the phone from the pollutant averages. */
    val indiaAqi: Int? = null,
)

enum class AqiScale(val label: String) { US("US AQI"), INDIA("India AQI"), EUROPEAN("European AQI") }

/**
 * One step on a scale: [level] runs 0 (best) to 5 (worst) so colours can be shared.
 * [short] is the name used where room is tight.
 */
data class Band(val level: Int, val label: String, val advice: String, val short: String = label)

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
        aqi <= 150 -> Band(2, "Unhealthy for sensitive groups", advice[2], short = "Unhealthy for some")
        aqi <= 200 -> Band(3, "Unhealthy", advice[3])
        aqi <= 300 -> Band(4, "Very unhealthy", advice[4])
        else -> Band(5, "Hazardous", advice[5])
    }

    /** India's National Air Quality Index categories (CPCB). */
    fun india(aqi: Int): Band = when {
        aqi <= 50 -> Band(0, "Good", advice[0])
        aqi <= 100 -> Band(1, "Satisfactory", advice[1])
        aqi <= 200 -> Band(2, "Moderate", advice[2])
        aqi <= 300 -> Band(3, "Poor", advice[3])
        aqi <= 400 -> Band(4, "Very poor", advice[4])
        else -> Band(5, "Severe", advice[5])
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
        AqiScale.INDIA -> air.indiaAqi?.let { it to india(it) }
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

/**
 * India's National AQI, as CPCB defines it: each pollutant's average (24 hours for particles,
 * NO2 and SO2; 8 hours for ozone and CO) is placed on its own scale, and the worst one is the
 * index. It needs at least three pollutants, one of them PM2.5 or PM10.
 */
object IndiaAqi {
    /** Upper concentration of each category, Good to Severe; the last is where the scale tops out. */
    private val pm25 = doubleArrayOf(30.0, 60.0, 90.0, 120.0, 250.0, 380.0)
    private val pm10 = doubleArrayOf(50.0, 100.0, 250.0, 350.0, 430.0, 510.0)
    private val no2 = doubleArrayOf(40.0, 80.0, 180.0, 280.0, 400.0, 520.0)
    private val so2 = doubleArrayOf(40.0, 80.0, 380.0, 800.0, 1600.0, 2100.0)
    private val o3 = doubleArrayOf(50.0, 100.0, 168.0, 208.0, 748.0, 1000.0)
    /** mg/m³ */
    private val co = doubleArrayOf(1.0, 2.0, 10.0, 17.0, 34.0, 50.0)
    private val index = intArrayOf(0, 50, 100, 200, 300, 400, 500)

    /** Where [c] falls on a pollutant's scale, 0..500. */
    fun subIndex(c: Double, breaks: DoubleArray): Int {
        var lo = 0.0
        for (i in breaks.indices) {
            val hi = breaks[i]
            if (c <= hi) return (index[i] + (c - lo) / (hi - lo) * (index[i + 1] - index[i])).roundToInt()
            lo = hi
        }
        return 500
    }

    /** Averages in µg/m³, except [co8h] in mg/m³. Null where a pollutant has too few hours. */
    fun compute(pm25_24h: Double?, pm10_24h: Double?, no2_24h: Double?, so2_24h: Double?, o3_8h: Double?, co8h: Double?): Int? {
        if (pm25_24h == null && pm10_24h == null) return null
        val subs = listOfNotNull(
            pm25_24h?.let { subIndex(it, pm25) }, pm10_24h?.let { subIndex(it, pm10) },
            no2_24h?.let { subIndex(it, no2) }, so2_24h?.let { subIndex(it, so2) },
            o3_8h?.let { subIndex(it, o3) }, co8h?.let { subIndex(it, co) },
        )
        return if (subs.size >= 3) subs.max() else null
    }
}

object OpenMeteoAir {
    fun url(lat: Double, lon: Double): String =
        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${fmt(lat)}&longitude=${fmt(lon)}" +
            "&current=us_aqi,european_aqi,pm2_5,pm10,uv_index" +
            "&hourly=uv_index,pm2_5,pm10,nitrogen_dioxide,sulphur_dioxide,ozone,carbon_monoxide" +
            "&timezone=auto&past_days=1&forecast_days=2&timeformat=unixtime"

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
        val hourStart = nowS - Math.floorMod(nowS + offset, 3600L)
        val hourly = root["hourly"]?.jsonObject
        // Mean of the last [hours] hourly values up to this hour; CPCB wants at least two thirds of them.
        fun mean(key: String, hours: Int): Double? {
            val times = hourly?.get("time") as? JsonArray ?: return null
            val vals = hourly[key] as? JsonArray ?: return null
            val from = hourStart - (hours - 1) * 3600L
            val got = times.indices.mapNotNull { i ->
                val t = (times[i] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
                if (t < from || t > hourStart) null else vals.getOrNull(i).dOrNull()
            }
            return if (got.size * 3 >= hours * 2) got.average() else null
        }
        val india = IndiaAqi.compute(
            mean("pm2_5", 24), mean("pm10", 24), mean("nitrogen_dioxide", 24), mean("sulphur_dioxide", 24),
            mean("ozone", 8), mean("carbon_monoxide", 8)?.div(1000.0),
        )
        hourly?.let { h ->
            val times = h["time"] as? JsonArray ?: return@let
            val uv = h["uv_index"] as? JsonArray ?: return@let
            val dayEnd = Math.floorDiv(nowS + offset, 86_400L) * 86_400L + 86_400L - offset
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
            indiaAqi = india,
        )
    }
}
