package com.example.domain.calculator

import com.example.domain.model.ClinicalDayOfWeek
import com.example.domain.model.FluidStatusZone
import com.example.domain.model.PatientRecord
import com.example.domain.model.ScheduleDayPair
import com.example.domain.model.ScheduleType
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Result snapshot of a hemodialysis patient's daily fluid restriction calculation.
 */
data class FluidLimitEvaluation(
    val intervalDays: Int,
    val maxInterdialyticGainMl: Int,
    val dailyAllowanceFromIdwgMl: Int,
    val residualUrineMl: Int,
    val clinicalAdjustmentMl: Int,
    val dailyLimitMl: Int,
    val consumedMl: Int,
    val remainingMl: Int,
    val excessMl: Int,
    val ratio: Double,
    val percentInt: Int,
    val zone: FluidStatusZone
)

/**
 * Pure clinical calculation engine for SAGITA fluid restriction therapy.
 *
 * Frozen classification & interval divider rules:
 * - REGULER_2X (Senin-Kamis, Selasa-Jumat, Rabu-Sabtu):
 *   - Short interdialytic interval (e.g., Senin->Kamis): divider = 3 days
 *   - Long weekend interdialytic interval (e.g., Kamis->Senin): divider = 4 days
 * - REGULER_1X (Senin-Senin s.d. Sabtu-Sabtu): divider = 7 days
 * - NON_REGULER (panggilan KARU): divider = 7 days
 *
 * Frozen indicator ring zone thresholds:
 * - GREEN (Hijau): ratio < 0.80 (< 80% daily limit)
 * - YELLOW (Kuning): 0.80 <= ratio <= 1.00 (80%-100% daily limit)
 * - RED (Merah): ratio > 1.00 (> 100% daily limit)
 */
object FluidLimitCalculator {

    const val YELLOW_THRESHOLD = 0.80
    const val RED_THRESHOLD = 1.00
    const val DEFAULT_IDWG_MAX_PERCENT = 0.05

    /**
     * Resolves the canonical interdialytic interval divider (3, 4, or 7 days)
     * based on schedule classification, day pair, and current WIB day of week.
     */
    fun resolveIntervalDays(
        scheduleType: ScheduleType,
        dayPair: ScheduleDayPair,
        dayOfWeek: ClinicalDayOfWeek
    ): Int {
        return when (scheduleType) {
            ScheduleType.REGULER_1X,
            ScheduleType.NON_REGULER -> 7

            ScheduleType.REGULER_2X -> when (dayPair) {
                ScheduleDayPair.MON_THU -> when (dayOfWeek) {
                    ClinicalDayOfWeek.MONDAY,
                    ClinicalDayOfWeek.TUESDAY,
                    ClinicalDayOfWeek.WEDNESDAY -> 3
                    ClinicalDayOfWeek.THURSDAY,
                    ClinicalDayOfWeek.FRIDAY,
                    ClinicalDayOfWeek.SATURDAY,
                    ClinicalDayOfWeek.SUNDAY -> 4
                }

                ScheduleDayPair.TUE_FRI -> when (dayOfWeek) {
                    ClinicalDayOfWeek.TUESDAY,
                    ClinicalDayOfWeek.WEDNESDAY,
                    ClinicalDayOfWeek.THURSDAY -> 3
                    ClinicalDayOfWeek.FRIDAY,
                    ClinicalDayOfWeek.SATURDAY,
                    ClinicalDayOfWeek.SUNDAY,
                    ClinicalDayOfWeek.MONDAY -> 4
                }

                ScheduleDayPair.WED_SAT -> when (dayOfWeek) {
                    ClinicalDayOfWeek.WEDNESDAY,
                    ClinicalDayOfWeek.THURSDAY,
                    ClinicalDayOfWeek.FRIDAY -> 3
                    ClinicalDayOfWeek.SATURDAY,
                    ClinicalDayOfWeek.SUNDAY,
                    ClinicalDayOfWeek.MONDAY,
                    ClinicalDayOfWeek.TUESDAY -> 4
                }

                else -> 7
            }
        }
    }

    /**
     * Calculates daily fluid limit in mL:
     * dailyLimitMl = round((bbkKg * idwgMaxPercent * 1000) / intervalDays) + residualUrineMl + clinicalAdjustmentMl
     */
    fun calculateDailyLimitMl(
        bbkKg: Double,
        intervalDays: Int,
        idwgMaxPercent: Double = DEFAULT_IDWG_MAX_PERCENT,
        residualUrineMl: Int = 0,
        clinicalAdjustmentMl: Int = 0
    ): Int {
        require(intervalDays in listOf(3, 4, 7)) {
            "Interval divider must be 3, 4, or 7 days, got $intervalDays"
        }
        val safeBbk = bbkKg.coerceAtLeast(0.0)
        val safeIdwgPercent = idwgMaxPercent.coerceIn(0.01, 0.10)
        val safeUrine = residualUrineMl.coerceAtLeast(0)
        val maxGainMl = safeBbk * safeIdwgPercent * 1000.0
        val dailyIdwgPortion = (maxGainMl / intervalDays.toDouble()).roundToInt()
        return max(0, dailyIdwgPortion + safeUrine + clinicalAdjustmentMl)
    }

    /**
     * Evaluates the indicator ring status zone strictly against the frozen 0.80 and 1.00 thresholds:
     * - ratio < 0.80 -> GREEN
     * - 0.80 <= ratio <= 1.00 -> YELLOW
     * - ratio > 1.00 -> RED
     */
    fun classifyZone(consumedMl: Int, dailyLimitMl: Int): FluidStatusZone {
        val safeConsumed = consumedMl.coerceAtLeast(0)
        if (dailyLimitMl <= 0) {
            return if (safeConsumed > 0) FluidStatusZone.RED else FluidStatusZone.GREEN
        }
        val ratio = safeConsumed.toDouble() / dailyLimitMl.toDouble()
        return classifyRatio(ratio)
    }

    fun classifyRatio(ratio: Double): FluidStatusZone = when {
        ratio < YELLOW_THRESHOLD -> FluidStatusZone.GREEN
        ratio <= RED_THRESHOLD -> FluidStatusZone.YELLOW
        else -> FluidStatusZone.RED
    }

    fun evaluate(
        bbkKg: Double,
        scheduleType: ScheduleType,
        dayPair: ScheduleDayPair,
        dayOfWeek: ClinicalDayOfWeek,
        consumedMl: Int,
        idwgMaxPercent: Double = DEFAULT_IDWG_MAX_PERCENT,
        residualUrineMl: Int = 0,
        clinicalAdjustmentMl: Int = 0
    ): FluidLimitEvaluation {
        val intervalDays = resolveIntervalDays(scheduleType, dayPair, dayOfWeek)
        val safeBbk = bbkKg.coerceAtLeast(0.0)
        val safeIdwgPercent = idwgMaxPercent.coerceIn(0.01, 0.10)
        val safeUrine = residualUrineMl.coerceAtLeast(0)
        val safeConsumed = consumedMl.coerceAtLeast(0)

        val maxGainMl = (safeBbk * safeIdwgPercent * 1000.0).roundToInt()
        val dailyFromIdwg = ((safeBbk * safeIdwgPercent * 1000.0) / intervalDays.toDouble()).roundToInt()
        val dailyLimit = max(0, dailyFromIdwg + safeUrine + clinicalAdjustmentMl)

        val ratio = if (dailyLimit > 0) safeConsumed.toDouble() / dailyLimit.toDouble() else {
            if (safeConsumed > 0) 2.0 else 0.0
        }
        val zone = classifyZone(safeConsumed, dailyLimit)
        val remaining = max(0, dailyLimit - safeConsumed)
        val excess = max(0, safeConsumed - dailyLimit)
        val percentInt = (ratio * 100.0).roundToInt()

        return FluidLimitEvaluation(
            intervalDays = intervalDays,
            maxInterdialyticGainMl = maxGainMl,
            dailyAllowanceFromIdwgMl = dailyFromIdwg,
            residualUrineMl = safeUrine,
            clinicalAdjustmentMl = clinicalAdjustmentMl,
            dailyLimitMl = dailyLimit,
            consumedMl = safeConsumed,
            remainingMl = remaining,
            excessMl = excess,
            ratio = ratio,
            percentInt = percentInt,
            zone = zone
        )
    }

    fun evaluatePatient(
        patient: PatientRecord,
        consumedTodayMl: Int,
        dayOfWeek: ClinicalDayOfWeek = WibTimeUtils.currentDayOfWeekWib()
    ): FluidLimitEvaluation = evaluate(
        bbkKg = patient.bbkKg,
        scheduleType = patient.scheduleType,
        dayPair = patient.dayPair,
        dayOfWeek = dayOfWeek,
        consumedMl = consumedTodayMl,
        idwgMaxPercent = patient.idwgMaxPercent,
        residualUrineMl = patient.residualUrineMl,
        clinicalAdjustmentMl = patient.clinicalAdjustmentMl
    )
}
