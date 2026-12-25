// AutoEq (c) 2018-2022 Jaakko Pasanen, MIT.
// Kotlin adaptation of frequency_response.py interpolate and eqapo_graphic_eq.
// See THIRD_PARTY_NOTICES.md; Android fixed-band approximation, not parametric EQ.
package com.flex.music.upstream

import kotlin.math.log10

internal data class EqPoint(val frequency: Double, val gain: Double)
internal data class GraphicEqProfile(val points: List<EqPoint>) {
    // AutoEq uses first-order interpolation on the logarithmic frequency axis.
    fun gainAt(frequency: Double): Double {
        val f = frequency.coerceIn(points.first().frequency, points.last().frequency)
        val next = points.indexOfFirst { it.frequency >= f }
        if (next <= 0) return points.first().gain
        val a = points[next - 1]
        val b = points[next]
        val ratio = (log10(f) - log10(a.frequency)) / (log10(b.frequency) - log10(a.frequency))
        return a.gain + (b.gain - a.gain) * ratio
    }

    // Adapt AutoEq's max-gain normalization. Never boost above the original level.
    fun normalizedGains(frequencies: List<Double>): List<Double> {
        val gains = frequencies.map(::gainAt)
        val peak = maxOf(0.0, points.maxOf { it.gain })
        return gains.map { (it - peak).coerceIn(-30.0, 0.0) }
    }

    fun serialize(): String = "GraphicEQ: " + points.joinToString("; ") { "${it.frequency} ${it.gain}" }
}

internal fun parseGraphicEq(text: String): GraphicEqProfile {
    require(text.length <= 32_768) { "Profile too large" }
    val line = LocalText.removeUTF8BOM(text).lineSequence().map(String::trim)
        .firstOrNull { it.startsWith("GraphicEQ:", ignoreCase = true) }
        ?: throw IllegalArgumentException("Choose an AutoEq GraphicEQ file")
    val points = line.substringAfter(':').split(';').filter { it.isNotBlank() }.map {
        val parts = it.trim().split(Regex("\\s+"))
        require(parts.size == 2)
        val f = parts[0].toDouble()
        val g = parts[1].toDouble()
        require(f.isFinite() && g.isFinite() && f in 1.0..100_000.0 && g in -60.0..60.0)
        EqPoint(f, g)
    }.sortedBy { it.frequency }
    require(points.size in 2..512 && points.distinctBy { it.frequency }.size == points.size)
    return GraphicEqProfile(points)
}
