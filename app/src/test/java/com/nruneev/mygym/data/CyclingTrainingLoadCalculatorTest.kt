package com.nruneev.mygym.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CyclingTrainingLoadCalculatorTest {
    private val zone = ZoneId.of("UTC")
    private val start = Instant.parse("2025-01-01T10:00:00Z").toEpochMilli()

    private fun ride(id: String = "ride", duration: Long = 3600, startTime: Long = start) =
        WorkoutEntity(
            id = id,
            startTime = startTime,
            sport = "Велосипед",
            durationSeconds = duration
        )

    private fun samples(id: String = "ride", count: Int = 3600, watts: (Int) -> Int = { 200 }) =
        (0 until count).map { second ->
            WorkoutSampleEntity(
                workoutId = id,
                timestamp = start + second * 1000L,
                power = watts(second)
            )
        }

    private fun ftp(value: Double = 200.0, at: Long = start - 1000L) =
        ProfileMetricEntity(
            metricKey = "FTP",
            value = value,
            unit = "Вт",
            effectiveAt = at
        )

    @Test
    fun oneHourAtFtpProducesNpIfAndTssOfOneHundred() {
        val result = CyclingTrainingLoadCalculator.calculate(
            listOf(ride()), samples(), listOf(ftp()), zone, LocalDate.parse("2025-01-01")
        )
        val load = result.workouts.single()
        assertEquals(CyclingLoadStatus.SCORED, load.status)
        assertEquals(200.0, load.normalizedPower!!, 0.0001)
        assertEquals(1.0, load.intensityFactor!!, 0.0001)
        assertEquals(100.0, load.tss!!, 0.0001)
    }

    @Test
    fun oneHourAtHalfFtpProducesTssOfTwentyFive() {
        val result = CyclingTrainingLoadCalculator.calculate(
            listOf(ride()), samples(watts = { 100 }), listOf(ftp()), zone, LocalDate.parse("2025-01-01")
        )
        assertEquals(25.0, result.workouts.single().tss!!, 0.0001)
    }

    @Test
    fun zeroPowerIsRetainedAsCoastingRatherThanDiscarded() {
        val result = CyclingTrainingLoadCalculator.calculate(
            listOf(ride()), samples(count = 120, watts = { if (it < 60) 200 else 0 }),
            listOf(ftp()), zone, LocalDate.parse("2025-01-01")
        )
        val np = result.workouts.single().normalizedPower!!
        assertTrue(np > 0.0)
        assertTrue(np < 200.0)
    }

    @Test
    fun duplicateSamplesInSameSecondDoNotDoubleThePowerOrDuration() {
        val original = samples(count = 120)
        val duplicated = original + original.map { it.copy(id = 0L) }
        val single = CyclingTrainingLoadCalculator.calculate(
            listOf(ride(duration = 120)), original, listOf(ftp()), zone, LocalDate.parse("2025-01-01")
        ).workouts.single()
        val double = CyclingTrainingLoadCalculator.calculate(
            listOf(ride(duration = 120)), duplicated, listOf(ftp()), zone, LocalDate.parse("2025-01-01")
        ).workouts.single()
        assertEquals(single.normalizedPower!!, double.normalizedPower!!, 0.0001)
        assertEquals(single.tss!!, double.tss!!, 0.0001)
    }

    @Test
    fun missingTimeGapIsNotInterpolatedIntoThirtySecondWindow() {
        val split = samples(count = 20) + (0 until 20).map {
            WorkoutSampleEntity(workoutId = "ride", timestamp = start + (100 + it) * 1000L, power = 200)
        }
        val result = CyclingTrainingLoadCalculator.calculate(
            listOf(ride(duration = 120)), split, listOf(ftp()), zone, LocalDate.parse("2025-01-01")
        )
        assertEquals(CyclingLoadStatus.INSUFFICIENT_POWER_DATA, result.workouts.single().status)
        assertNull(result.workouts.single().tss)
    }

    @Test
    fun ftpEffectiveAfterRideIsNotAppliedRetroactively() {
        val result = CyclingTrainingLoadCalculator.calculate(
            listOf(ride(startTime = start)),
            samples(count = 120),
            listOf(ftp(200.0, start - 1000L), ftp(250.0, start + 60_000L)),
            zone,
            LocalDate.parse("2025-01-01")
        )
        assertEquals(200.0, result.workouts.single().ftp!!, 0.0001)
    }

    @Test
    fun restDayDecaysCtlAndAtlAndTsbUsesPreviousDay() {
        val result = CyclingTrainingLoadCalculator.calculate(
            listOf(ride()), samples(), listOf(ftp()), zone, LocalDate.parse("2025-01-02")
        )
        assertEquals(2, result.days.size)
        val first = result.days[0]
        val rest = result.days[1]
        assertEquals(100.0 / 42.0, first.ctl, 0.0001)
        assertEquals(100.0 / 7.0, first.atl, 0.0001)
        assertEquals(first.ctl - first.atl, rest.tsb, 0.0001)
        assertEquals(first.ctl * (41.0 / 42.0), rest.ctl, 0.0001)
        assertEquals(first.atl * (6.0 / 7.0), rest.atl, 0.0001)
    }

    @Test
    fun unscoredRideMarksDayIncompleteAndDoesNotPretendItWasRest() {
        val noPowerRide = ride(id = "unknown", startTime = start + 24 * 60 * 60 * 1000L)
        val result = CyclingTrainingLoadCalculator.calculate(
            listOf(ride(), noPowerRide),
            samples(),
            listOf(ftp()),
            zone,
            LocalDate.parse("2025-01-02")
        )
        val unknownDay = result.days.last()
        assertTrue(!unknownDay.isComplete)
        assertEquals(result.days.first().ctl, unknownDay.ctl, 0.0001)
        assertEquals(result.days.first().atl, unknownDay.atl, 0.0001)
    }
}
