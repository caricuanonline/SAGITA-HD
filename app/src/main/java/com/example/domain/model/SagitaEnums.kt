package com.example.domain.model

import java.util.Calendar

enum class UserRole(val labelId: String, val shortCode: String) {
    SUPER_ADMIN("Super Admin", "SADM"),
    KARU("Kepala Ruangan", "KARU"),
    PP("Perawat Primer", "PP"),
    PA("Perawat Asosiasi", "PA"),
    DOKTER("Dokter DPJP", "DR"),
    FARMASI("Farmasi Klinis", "FARM"),
    PASIEN("Pasien HD", "PSN");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: PASIEN
    }
}

enum class FloorCode(val labelId: String, val shortCode: String) {
    FLOOR_1("Lantai 1", "LT-1"),
    FLOOR_2("Lantai 2", "LT-2"),
    ALL("Seluruh Unit", "UNIT");

    companion object {
        fun fromRaw(raw: String?): FloorCode =
            entries.firstOrNull { it.name == raw } ?: FLOOR_1

        fun patientFloors(): List<FloorCode> = listOf(FLOOR_1, FLOOR_2)
    }
}

enum class TeamCode(val labelId: String, val floor: FloorCode) {
    TIM_A("Tim A", FloorCode.FLOOR_1),
    TIM_B("Tim B", FloorCode.FLOOR_1),
    TIM_C("Tim C", FloorCode.FLOOR_2),
    TIM_D("Tim D", FloorCode.FLOOR_2),
    NONE("Lintas Tim", FloorCode.ALL);

    companion object {
        fun fromRaw(raw: String?): TeamCode =
            entries.firstOrNull { it.name == raw } ?: NONE

        fun teamsForFloor(floor: FloorCode): List<TeamCode> = when (floor) {
            FloorCode.FLOOR_1 -> listOf(TIM_A, TIM_B)
            FloorCode.FLOOR_2 -> listOf(TIM_C, TIM_D)
            FloorCode.ALL -> listOf(TIM_A, TIM_B, TIM_C, TIM_D)
        }
    }
}

enum class ScheduleType(val labelId: String, val description: String) {
    REGULER_2X("Reguler 2x/Minggu", "Interval 3 hari & 4 hari"),
    REGULER_1X("Reguler 1x/Minggu", "Interval 7 hari (Senin–Sabtu)"),
    NON_REGULER("Non-Reguler", "Panggilan KARU (pembagi 7 hari)");

    companion object {
        fun fromRaw(raw: String?): ScheduleType =
            entries.firstOrNull { it.name == raw } ?: REGULER_2X
    }
}

enum class ScheduleDayPair(
    val labelId: String,
    val scheduleType: ScheduleType
) {
    MON_THU("Senin – Kamis", ScheduleType.REGULER_2X),
    TUE_FRI("Selasa – Jumat", ScheduleType.REGULER_2X),
    WED_SAT("Rabu – Sabtu", ScheduleType.REGULER_2X),
    MON_ONLY("Senin – Senin", ScheduleType.REGULER_1X),
    TUE_ONLY("Selasa – Selasa", ScheduleType.REGULER_1X),
    WED_ONLY("Rabu – Rabu", ScheduleType.REGULER_1X),
    THU_ONLY("Kamis – Kamis", ScheduleType.REGULER_1X),
    FRI_ONLY("Jumat – Jumat", ScheduleType.REGULER_1X),
    SAT_ONLY("Sabtu – Sabtu", ScheduleType.REGULER_1X),
    ON_CALL("Panggilan KARU", ScheduleType.NON_REGULER);

    companion object {
        fun fromRaw(raw: String?): ScheduleDayPair =
            entries.firstOrNull { it.name == raw } ?: MON_THU

        fun optionsFor(type: ScheduleType): List<ScheduleDayPair> =
            entries.filter { it.scheduleType == type }
    }
}

enum class ClinicalDayOfWeek(val calendarDay: Int, val labelId: String) {
    MONDAY(Calendar.MONDAY, "Senin"),
    TUESDAY(Calendar.TUESDAY, "Selasa"),
    WEDNESDAY(Calendar.WEDNESDAY, "Rabu"),
    THURSDAY(Calendar.THURSDAY, "Kamis"),
    FRIDAY(Calendar.FRIDAY, "Jumat"),
    SATURDAY(Calendar.SATURDAY, "Sabtu"),
    SUNDAY(Calendar.SUNDAY, "Minggu");

    companion object {
        fun fromCalendarDay(calendarDay: Int): ClinicalDayOfWeek =
            entries.firstOrNull { it.calendarDay == calendarDay } ?: MONDAY
    }
}

enum class FluidStatusZone(val labelId: String, val guidanceId: String) {
    GREEN("Aman (< 80%)", "Asupan cairan berada dalam batas aman harian."),
    YELLOW("Waspada (80%–100%)", "Mendekati batas harian, kendalikan asupan berikutnya."),
    RED("Melebihi Batas (> 100%)", "Melebihi kuota harian! Segera laporkan ke perawat tim.");

    companion object {
        fun fromRaw(raw: String?): FluidStatusZone =
            entries.firstOrNull { it.name == raw } ?: GREEN
    }
}

enum class FluidIntakeType(val labelId: String, val defaultPresetMl: Int) {
    WATER("Air Putih", 200),
    SOUP("Kuah / Sup", 150),
    TEA_COFFEE("Teh / Kopi", 150),
    FRUIT_JUICE("Jus / Buah Berair", 120),
    IV_MED("Obat Cair / Infus", 50),
    OTHER("Cairan Lain", 100);

    companion object {
        fun fromRaw(raw: String?): FluidIntakeType =
            entries.firstOrNull { it.name == raw } ?: WATER
    }
}

enum class ScheduleStatus(val labelId: String) {
    ACTIVE("Aktif"),
    CALLED_BY_KARU("Panggilan KARU"),
    COMPLETED("Selesai"),
    CANCELLED("Dibatalkan");

    companion object {
        fun fromRaw(raw: String?): ScheduleStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class BbkValidationStatus(val labelId: String) {
    PENDING("Menunggu Validasi"),
    VALIDATED("Tervalidasi"),
    REJECTED("Ditolak");

    companion object {
        fun fromRaw(raw: String?): BbkValidationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class ClinicalOrderCategory(val labelId: String) {
    FLUID_TARGET("Target Cairan / IDWG"),
    MEDICATION("Terapi Obat"),
    DIALYSIS_RX("Resep Dialisis"),
    NUTRITION("Diet & Nutrisi");

    companion object {
        fun fromRaw(raw: String?): ClinicalOrderCategory =
            entries.firstOrNull { it.name == raw } ?: FLUID_TARGET
    }
}

enum class ClinicalOrderStatus(val labelId: String) {
    ACTIVE("Aktif"),
    PHARMACY_VERIFIED("Terverifikasi Farmasi"),
    COMPLETED("Selesai"),
    CANCELLED("Dibatalkan");

    companion object {
        fun fromRaw(raw: String?): ClinicalOrderStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}
