package com.oilfield.fibertrace.domain

import java.util.Locale
import kotlin.math.*

data class LatLng(
    val latitude: Double,
    val longitude: Double
) {
    fun isValid(): Boolean =
        latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            !latitude.isNaN() && !longitude.isNaN()
}

data class DmsCoordinate(
    val degrees: Int,
    val minutes: Int,
    val seconds: Double,
    val hemisphere: Char
) {
    fun format(): String =
        String.format(Locale.US, "%d° %02d' %05.2f\" %c", degrees, minutes, seconds, hemisphere)
}

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_008.8

    /**
     * Computes great-circle distance in meters using the Haversine formula.
     */
    fun haversineMeters(a: LatLng, b: LatLng): Double {
        if (a.latitude == b.latitude && a.longitude == b.longitude) return 0.0
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)

        val sinLat = sin(dLat / 2.0)
        val sinLng = sin(dLng / 2.0)
        val h = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLng * sinLng
        val c = 2.0 * atan2(sqrt(h.coerceIn(0.0, 1.0)), sqrt((1.0 - h).coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Computes initial bearing (azimuth) from [from] to [to] in degrees [0, 360).
     */
    fun bearingDegrees(from: LatLng, to: LatLng): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLng = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    /**
     * Spherical linear interpolation between two coordinates for [fraction] in [0, 1].
     */
    fun interpolate(a: LatLng, b: LatLng, fraction: Double): LatLng {
        val f = fraction.coerceIn(0.0, 1.0)
        if (f == 0.0) return a
        if (f == 1.0) return b

        val dist = haversineMeters(a, b)
        val angularDist = dist / EARTH_RADIUS_METERS
        if (angularDist < 1e-10) return a

        val lat1 = Math.toRadians(a.latitude)
        val lng1 = Math.toRadians(a.longitude)
        val lat2 = Math.toRadians(b.latitude)
        val lng2 = Math.toRadians(b.longitude)

        val sinDelta = sin(angularDist)
        val weightA = sin((1.0 - f) * angularDist) / sinDelta
        val weightB = sin(f * angularDist) / sinDelta

        val x = weightA * cos(lat1) * cos(lng1) + weightB * cos(lat2) * cos(lng2)
        val y = weightA * cos(lat1) * sin(lng1) + weightB * cos(lat2) * sin(lng2)
        val z = weightA * sin(lat1) + weightB * sin(lat2)

        val lat = atan2(z, sqrt(x * x + y * y))
        val lng = atan2(y, x)
        return LatLng(Math.toDegrees(lat), Math.toDegrees(lng))
    }

    fun cardinalDirectionAr(bearingDeg: Double): String {
        val normalized = ((bearingDeg % 360.0) + 360.0) % 360.0
        val directions = arrayOf(
            "شمال (N)",
            "شمال شرق (NE)",
            "شرق (E)",
            "جنوب شرق (SE)",
            "جنوب (S)",
            "جنوب غرب (SW)",
            "غرب (W)",
            "شمال غرب (NW)"
        )
        val index = (((normalized + 22.5) / 45.0).toInt()) % 8
        return directions[index]
    }

    fun toDms(decimal: Double, isLatitude: Boolean): DmsCoordinate {
        val hemisphere = if (isLatitude) {
            if (decimal >= 0) 'N' else 'S'
        } else {
            if (decimal >= 0) 'E' else 'W'
        }
        val absVal = abs(decimal)
        var degrees = floor(absVal).toInt()
        val minutesFull = (absVal - degrees) * 60.0
        var minutes = floor(minutesFull).toInt()
        var seconds = (minutesFull - minutes) * 60.0
        if (seconds >= 59.995) {
            seconds = 0.0
            minutes += 1
        }
        if (minutes >= 60) {
            minutes = 0
            degrees += 1
        }
        return DmsCoordinate(degrees, minutes, seconds, hemisphere)
    }

    fun fromDms(degrees: Int, minutes: Int, seconds: Double, hemisphere: Char): Double {
        val absDeg = abs(degrees).toDouble() + (minutes.coerceIn(0, 59) / 60.0) + (seconds.coerceIn(0.0, 59.9999) / 3600.0)
        return if (hemisphere.uppercaseChar() == 'S' || hemisphere.uppercaseChar() == 'W') -absDeg else absDeg
    }

    fun formatLatLng(point: LatLng, decimals: Int = 6): String {
        val fmt = "%.${decimals}f, %.${decimals}f"
        return String.format(Locale.US, fmt, point.latitude, point.longitude)
    }

    fun formatDistanceAr(meters: Double): String {
        return if (abs(meters) >= 1000.0) {
            String.format(Locale.US, "%.3f كم", meters / 1000.0)
        } else {
            String.format(Locale.US, "%.1f م", meters)
        }
    }

    fun parseDoubleFlexible(raw: String): Double? {
        val normalized = raw.trim()
            .replace('٫', '.')
            .replace(',', '.')
            .replace('٠', '0').replace('١', '1').replace('٢', '2').replace('٣', '3').replace('٤', '4')
            .replace('٥', '5').replace('٦', '6').replace('٧', '7').replace('٨', '8').replace('٩', '9')
        return normalized.toDoubleOrNull()
    }
}
