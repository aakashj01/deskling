package com.deskling.core

import java.time.Instant
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Sunrise / sunset from the standard sunrise equation (accurate to a minute or two). */
object SunCalc {
    data class SunTimes(
        val sunrise: Instant?,
        val sunset: Instant?,
        val solarNoon: Instant,
        /** true when the sun never rises that day, false when it never sets, null otherwise. */
        val polarNight: Boolean?,
    )

    private fun rad(d: Double) = d * PI / 180.0
    private fun deg(r: Double) = r * 180.0 / PI
    private fun julianToInstant(j: Double): Instant =
        Instant.ofEpochMilli(((j - 2440587.5) * 86_400_000.0).toLong())

    fun sunTimes(date: LocalDate, latitude: Double, longitude: Double): SunTimes {
        val n = (date.toEpochDay() - 10957).toDouble() // days since 2000-01-01
        val jStar = n - longitude / 360.0
        val m = (357.5291 + 0.98560028 * jStar).mod(360.0)
        val mr = rad(m)
        val c = 1.9148 * sin(mr) + 0.0200 * sin(2 * mr) + 0.0003 * sin(3 * mr)
        val lambda = (m + c + 180.0 + 102.9372).mod(360.0)
        val lr = rad(lambda)
        val jTransit = 2451545.0 + jStar + 0.0053 * sin(mr) - 0.0069 * sin(2 * lr)
        val decl = asin(sin(lr) * sin(rad(23.4397)))
        val phi = rad(latitude)
        val cosW = (sin(rad(-0.833)) - sin(phi) * sin(decl)) / (cos(phi) * cos(decl))
        val noon = julianToInstant(jTransit)
        return when {
            cosW > 1.0 -> SunTimes(null, null, noon, polarNight = true)
            cosW < -1.0 -> SunTimes(null, null, noon, polarNight = false)
            else -> {
                val w = deg(acos(cosW))
                SunTimes(
                    sunrise = julianToInstant(jTransit - w / 360.0),
                    sunset = julianToInstant(jTransit + w / 360.0),
                    solarNoon = noon,
                    polarNight = null,
                )
            }
        }
    }
}

enum class MoonPhaseName(val label: String) {
    NEW("New moon"),
    WAXING_CRESCENT("Waxing crescent"),
    FIRST_QUARTER("First quarter"),
    WAXING_GIBBOUS("Waxing gibbous"),
    FULL("Full moon"),
    WANING_GIBBOUS("Waning gibbous"),
    LAST_QUARTER("Last quarter"),
    WANING_CRESCENT("Waning crescent"),
}

data class MoonPhase(
    /** 0 = new, 0.5 = full, approaching 1 = new again. */
    val phase: Double,
    /** Lit fraction of the disc, 0..1. */
    val illumination: Double,
    val ageDays: Double,
    val name: MoonPhaseName,
)

object MoonCalc {
    private const val SYNODIC = 29.530588853
    private const val REFERENCE_NEW_MOON_JD = 2451550.1

    fun phase(at: Instant): MoonPhase {
        val jd = at.toEpochMilli() / 86_400_000.0 + 2440587.5
        val age = (jd - REFERENCE_NEW_MOON_JD).mod(SYNODIC)
        val p = age / SYNODIC
        val illum = (1 - cos(2 * PI * p)) / 2
        val idx = (floor(p * 8 + 0.5).toInt()) % 8
        return MoonPhase(p, illum, age, MoonPhaseName.entries[idx])
    }
}
