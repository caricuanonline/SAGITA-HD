package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: UserRole = UserRole.PASIEN,
    val floor: FloorCode = FloorCode.FLOOR_1,
    val team: TeamCode = TeamCode.TIM_A,
    val active: Boolean = true,
    val managerUids: List<String> = emptyList(),
    val legacyPjFlag: Boolean? = null,
    val nipOrMrn: String? = null,
    val createdByUid: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PatientRecord(
    val patientUid: String = "",
    val mrn: String = "",
    val fullName: String = "",
    val floor: FloorCode = FloorCode.FLOOR_1,
    val team: TeamCode = TeamCode.TIM_A,
    val scheduleType: ScheduleType = ScheduleType.REGULER_2X,
    val dayPair: ScheduleDayPair = ScheduleDayPair.MON_THU,
    val bbkKg: Double = 60.0,
    val idwgMaxPercent: Double = 0.05,
    val residualUrineMl: Int = 200,
    val clinicalAdjustmentMl: Int = 0,
    val ownerUid: String = "",
    val careTeamUids: List<String> = emptyList(),
    val active: Boolean = true,
    val linkedUserUid: String? = null,
    val primaryPpUid: String? = null,
    val notes: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DialysisSchedule(
    val scheduleId: String = "",
    val patientUid: String = "",
    val scheduleType: ScheduleType = ScheduleType.REGULER_2X,
    val dayPair: ScheduleDayPair = ScheduleDayPair.MON_THU,
    val floor: FloorCode = FloorCode.FLOOR_1,
    val team: TeamCode = TeamCode.TIM_A,
    val shiftLabel: String = "Shift Pagi",
    val status: ScheduleStatus = ScheduleStatus.ACTIVE,
    val idempotencyKey: String = "",
    val createdByUid: String = "",
    val careTeamUids: List<String> = emptyList(),
    val karuCallNote: String? = null,
    val scheduledDateWib: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FluidLog(
    val logId: String = "",
    val patientUid: String = "",
    val volumeMl: Int = 0,
    val intakeType: FluidIntakeType = FluidIntakeType.WATER,
    val logDateWib: String = "",
    val recordedAtWib: String = "",
    val idempotencyKey: String = "",
    val createdByUid: String = "",
    val createdByRole: UserRole = UserRole.PASIEN,
    val careTeamUids: List<String> = emptyList(),
    val note: String? = null,
    val verifiedByUid: String? = null,
    val hasPendingLocalWrite: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BbkValidation(
    val validationId: String = "",
    val patientUid: String = "",
    val proposedBbkKg: Double = 60.0,
    val preHdWeightKg: Double = 62.5,
    val postHdWeightKg: Double = 60.0,
    val status: BbkValidationStatus = BbkValidationStatus.PENDING,
    val recordedAtWib: String = "",
    val idempotencyKey: String = "",
    val createdByUid: String = "",
    val careTeamUids: List<String> = emptyList(),
    val validatedByUid: String? = null,
    val validatedByRole: String? = null,
    val clinicalNote: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClinicalOrder(
    val orderId: String = "",
    val patientUid: String = "",
    val category: ClinicalOrderCategory = ClinicalOrderCategory.FLUID_TARGET,
    val title: String = "",
    val instruction: String = "",
    val status: ClinicalOrderStatus = ClinicalOrderStatus.ACTIVE,
    val recordedAtWib: String = "",
    val idempotencyKey: String = "",
    val createdByUid: String = "",
    val createdByRole: UserRole = UserRole.DOKTER,
    val careTeamUids: List<String> = emptyList(),
    val targetIdwgPercent: Double? = null,
    val pharmacyVerifiedByUid: String? = null,
    val pharmacyNote: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    val auditId: String = "",
    val actorUid: String = "",
    val actorRole: UserRole = UserRole.SUPER_ADMIN,
    val action: String = "",
    val targetCollection: String = "",
    val targetDocId: String = "",
    val summary: String = "",
    val timestampWib: String = "",
    val idempotencyKey: String = "",
    val createdAt: Timestamp? = null
)
