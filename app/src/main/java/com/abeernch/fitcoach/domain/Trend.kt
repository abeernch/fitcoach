package com.abeernch.fitcoach.domain

import kotlin.math.pow

/** One weigh-in, by day number (days since 1970-01-01). */
data class DayWeight(val day: Long, val kg: Double)

/** A point on the smoothed weight line. */
data class TrendPoint(val day: Long, val raw: Double?, val trend: Double)

object Trend {
    /** Smoothing per day: 0.1 lets about two weeks of weigh-ins shape the line. */
    const val ALPHA = 0.1

    /**
     * Exponentially smoothed weight. Daily water swings average out, so the line shows the real
     * direction. Several weigh-ins on one day are averaged first. A gap of n days counts as n steps,
     * so a weigh-in after a break moves the line as much as n daily ones would.
     */
    fun smooth(entries: List<DayWeight>): List<TrendPoint> {
        if (entries.isEmpty()) return emptyList()
        val byDay = entries.groupBy { it.day }.mapValues { (_, v) -> v.map { it.kg }.average() }.toSortedMap()
        val out = ArrayList<TrendPoint>(byDay.size)
        var trend = byDay.values.first()
        var lastDay = byDay.keys.first()
        for ((day, kg) in byDay) {
            if (out.isEmpty()) {
                out += TrendPoint(day, kg, trend)
                continue
            }
            val gap = (day - lastDay).coerceAtLeast(1)
            val a = 1.0 - (1.0 - ALPHA).pow(gap.toDouble())
            trend += a * (kg - trend)
            out += TrendPoint(day, kg, trend)
            lastDay = day
        }
        return out
    }

    /**
     * Change in kg per week of the smoothed line over the last [days] days, by least squares.
     * Negative means losing. Null until there are at least 7 days between the first and last point.
     */
    fun weeklyRate(points: List<TrendPoint>, days: Int = 21): Double? {
        if (points.size < 3) return null
        val end = points.last().day
        val window = points.filter { it.day > end - days }
        if (window.size < 3 || window.last().day - window.first().day < 7) return null
        val xs = window.map { it.day.toDouble() }
        val ys = window.map { it.trend }
        val mx = xs.average()
        val my = ys.average()
        var num = 0.0
        var den = 0.0
        for (i in xs.indices) {
            num += (xs[i] - mx) * (ys[i] - my)
            den += (xs[i] - mx) * (xs[i] - mx)
        }
        if (den == 0.0) return null
        return num / den * 7.0
    }
}
