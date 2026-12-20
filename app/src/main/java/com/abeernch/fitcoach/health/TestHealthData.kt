package com.abeernch.fitcoach.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Percentage
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Emulator test build only: writes two weeks of watch-like data into Health Connect, so the import can be
 * checked end to end. The phone build never calls this and does not even hold write permission.
 */
object TestHealthData {
    suspend fun write(context: Context): Int {
        val c = HealthConnectClient.getOrCreate(context)
        val zone = ZoneId.systemDefault()
        val off = zone.rules.getOffset(java.time.Instant.now())
        val today = LocalDate.now()
        val out = ArrayList<Record>()
        for (d in 13 downTo 0) {
            val date = today.minusDays(d.toLong())
            val dayStart = date.atStartOfDay(zone)
            val now = ZonedDateTime.now(zone).minusMinutes(1)
            // Times on today never go past now: Health Connect does not take records from the future.
            fun at(h: Int, m: Int = 0): ZonedDateTime = dayStart.plusHours(h.toLong()).plusMinutes(m.toLong()).let { if (it.isAfter(now)) now else it }
            val stepsStart = if (d == 0) dayStart.plusMinutes(1) else at(7)
            val stepsEnd = if (d == 0) now.coerceAtLeast(stepsStart.plusMinutes(10)) else at(22)
            out += StepsRecord(startTime = stepsStart.toInstant(), startZoneOffset = off, endTime = stepsEnd.toInstant(), endZoneOffset = off,
                count = 6000L + (d * 431L) % 4000, metadata = Metadata.manualEntry())
            out += ActiveCaloriesBurnedRecord(startTime = stepsStart.toInstant(), startZoneOffset = off, endTime = stepsEnd.toInstant(), endZoneOffset = off,
                energy = Energy.kilocalories(420.0 + (d * 37) % 250), metadata = Metadata.manualEntry())
            out += DistanceRecord(startTime = stepsStart.toInstant(), startZoneOffset = off, endTime = stepsEnd.toInstant(), endZoneOffset = off,
                distance = Length.meters(4500.0 + (d * 300) % 3000), metadata = Metadata.manualEntry())
            // Resting heart rate: steady around 55, 9 higher today so the recovery advice reacts.
            out += RestingHeartRateRecord(time = at(6).toInstant(), zoneOffset = off, beatsPerMinute = if (d == 0) 64L else 54L + d % 3, metadata = Metadata.manualEntry())
            out += OxygenSaturationRecord(time = at(4).toInstant(), zoneOffset = off, percentage = Percentage(96.0 + d % 3), metadata = Metadata.manualEntry())
            // Sleep from 23:30 the evening before to about 06:30, with stages. Last night is short.
            val sleepStart = at(-1, 30)
            val hours = if (d == 0) 5.0 else 6.5 + (d % 3) * 0.4
            val sleepEnd = sleepStart.plusMinutes((hours * 60).toLong()).let { if (it.isAfter(now)) now else it }
            val stages = ArrayList<SleepSessionRecord.Stage>()
            var t = sleepStart
            var k = 0
            while (t.isBefore(sleepEnd)) {
                val len = listOf(40L, 25L, 30L, 5L)[k % 4]
                val e = minOf(t.plusMinutes(len), sleepEnd)
                val type = listOf(SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_DEEP, SleepSessionRecord.STAGE_TYPE_REM, SleepSessionRecord.STAGE_TYPE_AWAKE)[k % 4]
                stages += SleepSessionRecord.Stage(startTime = t.toInstant(), endTime = e.toInstant(), stage = type)
                t = e; k++
            }
            if (sleepEnd.isAfter(sleepStart)) out += SleepSessionRecord(startTime = sleepStart.toInstant(), startZoneOffset = off, endTime = sleepEnd.toInstant(), endZoneOffset = off,
                metadata = Metadata.manualEntry(), stages = stages)
            // Workouts: gym Mon/Wed/Fri-like days and runs in between, with heart-rate samples every 30 s.
            if (d % 2 == 0 && d > 0) {
                val run = d % 4 == 0
                val ws = at(18); val we = ws.plusMinutes(if (run) 35 else 70)
                out += ExerciseSessionRecord(startTime = ws.toInstant(), startZoneOffset = off, endTime = we.toInstant(), endZoneOffset = off,
                    metadata = Metadata.manualEntry(),
                    exerciseType = if (run) ExerciseSessionRecord.EXERCISE_TYPE_RUNNING else ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING)
                val samples = ArrayList<HeartRateRecord.Sample>()
                var s = ws
                var i = 0
                while (s.isBefore(we)) {
                    val bpm = if (run) 140L + (i % 20) else 105L + (i % 30)
                    samples += HeartRateRecord.Sample(time = s.toInstant(), beatsPerMinute = bpm)
                    s = s.plusSeconds(30); i++
                }
                out += HeartRateRecord(startTime = ws.toInstant(), startZoneOffset = off, endTime = we.toInstant(), endZoneOffset = off,
                    samples = samples, metadata = Metadata.manualEntry())
            }
        }
        out.chunked(200).forEach { c.insertRecords(it) }
        return out.size
    }

    /** Test build only: logs, per day, raw step records against Health Connect's daily totals. */
    suspend fun diagnose(context: Context) {
        val c = HealthConnectClient.getOrCreate(context)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val from = today.minusDays(14)
        val raw = c.readRecords(
            androidx.health.connect.client.request.ReadRecordsRequest(
                StepsRecord::class,
                androidx.health.connect.client.time.TimeRangeFilter.between(from.atStartOfDay(zone).toInstant(), java.time.Instant.now()),
            )
        ).records
        val rawByDay = raw.groupBy { it.startTime.atZone(zone).toLocalDate() }.mapValues { (_, v) -> v.sumOf { it.count } }
        val groups = c.aggregateGroupByPeriod(
            androidx.health.connect.client.request.AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = androidx.health.connect.client.time.TimeRangeFilter.between(from.atStartOfDay(), today.plusDays(1).atStartOfDay()),
                timeRangeSlicer = java.time.Period.ofDays(1),
            )
        )
        val grouped = groups.associate { it.startTime.toLocalDate() to it.result[StepsRecord.COUNT_TOTAL] }
        for (k in 0..14) {
            val d = from.plusDays(k.toLong())
            val single = c.aggregate(
                androidx.health.connect.client.request.AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = androidx.health.connect.client.time.TimeRangeFilter.between(d.atStartOfDay(), d.plusDays(1).atStartOfDay()),
                )
            )[StepsRecord.COUNT_TOTAL]
            android.util.Log.w("FitCoachDiag", "$d raw=${rawByDay[d]} grouped=${grouped[d]} single=$single")
        }
        android.util.Log.w("FitCoachDiag", "groups=${groups.size} raw records=${raw.size}")
    }

    private fun ZonedDateTime.coerceAtLeast(o: ZonedDateTime) = if (isBefore(o)) o else this
}
