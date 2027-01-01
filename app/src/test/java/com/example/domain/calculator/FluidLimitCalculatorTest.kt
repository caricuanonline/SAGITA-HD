package com.example.domain.calculator

import com.example.domain.model.ClinicalDayOfWeek
import com.example.domain.model.FluidStatusZone
import com.example.domain.model.ScheduleDayPair
import com.example.domain.model.ScheduleType
import org.junit.Assert.assertEquals
import org.junit.Test

class FluidLimitCalculatorTest {

    // -------------------------------------------------------------------------
    // 1. Interval Divider Tests (3, 4, and 7 Days)
    // -------------------------------------------------------------------------

    @Test
    fun reguler2x_monThu_returns3ForMonToWed_and4ForThuToSun() {
        val threeDayWindow = listOf(
            ClinicalDayOfWeek.MONDAY,
            ClinicalDayOfWeek.TUESDAY,
            ClinicalDayOfWeek.WEDNESDAY
        )
        val fourDayWindow = listOf(
            ClinicalDayOfWeek.THURSDAY,
            ClinicalDayOfWeek.FRIDAY,
            ClinicalDayOfWeek.SATURDAY,
            ClinicalDayOfWeek.SUNDAY
        )

        threeDayWindow.forEach { day ->
            assertEquals(
                "MON_THU on $day must divide by 3",
                3,
                FluidLimitCalculator.resolveIntervalDays(ScheduleType.REGULER_2X, ScheduleDayPair.MON_THU, day)
            )
        }
        fourDayWindow.forEach { day ->
            assertEquals(
                "MON_THU on $day must divide by 4",
                4,
                FluidLimitCalculator.resolveIntervalDays(ScheduleType.REGULER_2X, ScheduleDayPair.MON_THU, day)
            )
        }
    }

    @Test
    fun reguler2x_tueFri_returns3ForTueToThu_and4ForFriToMon() {
        listOf(ClinicalDayOfWeek.TUESDAY, ClinicalDayOfWeek.WEDNESDAY, ClinicalDayOfWeek.THURSDAY).forEach { day ->
            assertEquals(
                3,
                FluidLimitCalculator.resolveIntervalDays(ScheduleType.REGULER_2X, ScheduleDayPair.TUE_FRI, day)
            )
        }
        listOf(
            ClinicalDayOfWeek.FRIDAY,
            ClinicalDayOfWeek.SATURDAY,
            ClinicalDayOfWeek.SUNDAY,
            ClinicalDayOfWeek.MONDAY
        ).forEach { day ->
            assertEquals(
                4,
                FluidLimitCalculator.resolveIntervalDays(ScheduleType.REGULER_2X, ScheduleDayPair.TUE_FRI, day)
            )
        }
    }

    @Test
    fun reguler2x_wedSat_returns3ForWedToFri_and4ForSatToTue() {
        listOf(ClinicalDayOfWeek.WEDNESDAY, ClinicalDayOfWeek.THURSDAY, ClinicalDayOfWeek.FRIDAY).forEach { day ->
            assertEquals(
                3,
                FluidLimitCalculator.resolveIntervalDays(ScheduleType.REGULER_2X, ScheduleDayPair.WED_SAT, day)
            )
        }
        listOf(
            ClinicalDayOfWeek.SATURDAY,
            ClinicalDayOfWeek.SUNDAY,
            ClinicalDayOfWeek.MONDAY,
            ClinicalDayOfWeek.TUESDAY
        ).forEach { day ->
            assertEquals(
                4,
                FluidLimitCalculator.resolveIntervalDays(ScheduleType.REGULER_2X, ScheduleDayPair.WED_SAT, day)
            )
        }
    }

    @Test
    fun reguler1x_and_nonReguler_alwaysDivideBy7() {
        val reguler1xPairs = listOf(
            ScheduleDayPair.MON_ONLY,
            ScheduleDayPair.TUE_ONLY,
            ScheduleDayPair.WED_ONLY,
            ScheduleDayPair.THU_ONLY,
            ScheduleDayPair.FRI_ONLY,
            ScheduleDayPair.SAT_ONLY
        )
        reguler1xPairs.forEach { pair ->
            ClinicalDayOfWeek.entries.forEach { day ->
                assertEquals(
                    "REGULER_1X ($pair on $day) must divide by 7",
                    7,
                    FluidLimitCalculator.resolveIntervalDays(ScheduleType.REGULER_1X, pair, day)
                )
            }
        }
        ClinicalDayOfWeek.entries.forEach { day ->
            assertEquals(
                "NON_REGULER on $day must divide by 7",
                7,
                FluidLimitCalculator.resolveIntervalDays(ScheduleType.NON_REGULER, ScheduleDayPair.ON_CALL, day)
            )
        }
    }

    // -------------------------------------------------------------------------
    // 2. Daily Limit Computation Tests (3, 4, 7 Day Dividers)
    // -------------------------------------------------------------------------

    @Test
    fun calculateDailyLimit_60kgBbk5Percent_matches3_4_7DayDividers() {
        // 60 kg * 5% * 1000 = 3000 mL max interdialytic gain
        // + 200 mL residual urine
        val limit3Days = FluidLimitCalculator.calculateDailyLimitMl(
            bbkKg = 60.0,
            intervalDays = 3,
            idwgMaxPercent = 0.05,
            residualUrineMl = 200
        )
        val limit4Days = FluidLimitCalculator.calculateDailyLimitMl(
            bbkKg = 60.0,
            intervalDays = 4,
            idwgMaxPercent = 0.05,
            residualUrineMl = 200
        )
        val limit7Days = FluidLimitCalculator.calculateDailyLimitMl(
            bbkKg = 60.0,
            intervalDays = 7,
            idwgMaxPercent = 0.05,
            residualUrineMl = 200
        )

        assertEquals(1200, limit3Days) // 3000 / 3 + 200
        assertEquals(950, limit4Days)  // 3000 / 4 + 200
        assertEquals(629, limit7Days)  // round(3000 / 7 = 428.57) + 200 = 429 + 200
    }

    @Test
    fun evaluate_fullPipeline_returnsExpectedIntervalAndRemaining() {
        val mondayEval = FluidLimitCalculator.evaluate(
            bbkKg = 60.0,
            scheduleType = ScheduleType.REGULER_2X,
            dayPair = ScheduleDayPair.MON_THU,
            dayOfWeek = ClinicalDayOfWeek.MONDAY,
            consumedMl = 600,
            idwgMaxPercent = 0.05,
            residualUrineMl = 0
        )
        assertEquals(3, mondayEval.intervalDays)
        assertEquals(1000, mondayEval.dailyLimitMl)
        assertEquals(400, mondayEval.remainingMl)
        assertEquals(0, mondayEval.excessMl)
        assertEquals(60, mondayEval.percentInt)
        assertEquals(FluidStatusZone.GREEN, mondayEval.zone)

        val fridayEval = FluidLimitCalculator.evaluate(
            bbkKg = 60.0,
            scheduleType = ScheduleType.REGULER_2X,
            dayPair = ScheduleDayPair.MON_THU,
            dayOfWeek = ClinicalDayOfWeek.FRIDAY,
            consumedMl = 750,
            idwgMaxPercent = 0.05,
            residualUrineMl = 0
        )
        assertEquals(4, fridayEval.intervalDays)
        assertEquals(750, fridayEval.dailyLimitMl)
        assertEquals(0, fridayEval.remainingMl)
        assertEquals(0, fridayEval.excessMl)
        assertEquals(100, fridayEval.percentInt)
        assertEquals(FluidStatusZone.YELLOW, fridayEval.zone)
    }

    // -------------------------------------------------------------------------
    // 3. Threshold Boundary Tests (0.80 & 1.00)
    // -------------------------------------------------------------------------

    @Test
    fun classifyZone_strictlyRespects080And100Thresholds() {
        // Daily limit = 1000 mL for crisp exact-boundary verification
        assertEquals(FluidStatusZone.GREEN, FluidLimitCalculator.classifyZone(0, 1000))
        assertEquals(FluidStatusZone.GREEN, FluidLimitCalculator.classifyZone(799, 1000))

        // Exact 0.80 (80%) must be YELLOW
        assertEquals(FluidStatusZone.YELLOW, FluidLimitCalculator.classifyZone(800, 1000))
        assertEquals(FluidStatusZone.YELLOW, FluidLimitCalculator.classifyZone(900, 1000))

        // Exact 1.00 (100%) must still be YELLOW (80% - 100% inclusive)
        assertEquals(FluidStatusZone.YELLOW, FluidLimitCalculator.classifyZone(1000, 1000))

        // Strictly > 1.00 (> 100%) must be RED
        assertEquals(FluidStatusZone.RED, FluidLimitCalculator.classifyZone(1001, 1000))
        assertEquals(FluidStatusZone.RED, FluidLimitCalculator.classifyZone(1350, 1000))
    }

    @Test
    fun classifyRatio_handlesFloatingPointBoundariesAccurately() {
        assertEquals(FluidStatusZone.GREEN, FluidLimitCalculator.classifyRatio(0.7999))
        assertEquals(FluidStatusZone.YELLOW, FluidLimitCalculator.classifyRatio(0.80))
        assertEquals(FluidStatusZone.YELLOW, FluidLimitCalculator.classifyRatio(0.9999))
        assertEquals(FluidStatusZone.YELLOW, FluidLimitCalculator.classifyRatio(1.00))
        assertEquals(FluidStatusZone.RED, FluidLimitCalculator.classifyRatio(1.0001))
    }

    @Test
    fun classifyZone_handlesZeroDailyLimitSafely() {
        assertEquals(FluidStatusZone.GREEN, FluidLimitCalculator.classifyZone(0, 0))
        assertEquals(FluidStatusZone.RED, FluidLimitCalculator.classifyZone(50, 0))
    }
}
