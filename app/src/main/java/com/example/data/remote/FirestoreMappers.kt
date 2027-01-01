package com.example.data.remote

import com.example.domain.model.AuditLog
import com.example.domain.model.BbkValidation
import com.example.domain.model.BbkValidationStatus
import com.example.domain.model.ClinicalOrder
import com.example.domain.model.ClinicalOrderCategory
import com.example.domain.model.ClinicalOrderStatus
import com.example.domain.model.DialysisSchedule
import com.example.domain.model.FloorCode
import com.example.domain.model.FluidIntakeType
import com.example.domain.model.FluidLog
import com.example.domain.model.PatientRecord
import com.example.domain.model.ScheduleDayPair
import com.example.domain.model.ScheduleStatus
import com.example.domain.model.ScheduleType
import com.example.domain.model.TeamCode
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

/**
 * Canonical 1:1 snake_case Firestore mappers aligned strictly with
 * firebase-blueprint.json and firestore.rules for all 7 collections.
 * Uses ServerTimestampBehavior.ESTIMATE so offline/pending local writes
 * never expose null timestamps.
 */
object FirestoreMappers {
    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun DocumentSnapshot.stringList(field: String): List<String> {
        val raw = get(field) as? List<*> ?: return emptyList()
        return raw.mapNotNull { it as? String }
    }

    fun toUserProfile(doc: DocumentSnapshot): UserProfile {
        val role = UserRole.fromRaw(doc.getString("role"))
        val floor = FloorCode.fromRaw(doc.getString("floor"))
        val team = TeamCode.fromRaw(doc.getString("team"))
        return UserProfile(
            uid = doc.getString("uid") ?: doc.id,
            email = doc.getString("email") ?: "",
            displayName = doc.getString("display_name") ?: "",
            role = role,
            floor = floor,
            team = team,
            active = doc.getBoolean("active") ?: true,
            managerUids = doc.stringList("manager_uids"),
            legacyPjFlag = doc.getBoolean("legacy_pj_flag"),
            nipOrMrn = doc.getString("nip_or_mrn"),
            createdByUid = doc.getString("created_by_uid"),
            createdAt = doc.getTimestamp("created_at", estimate),
            updatedAt = doc.getTimestamp("updated_at", estimate)
        )
    }

    fun userCreateMap(profile: UserProfile): Map<String, Any> {
        val raw = linkedMapOf<String, Any?>(
            "uid" to profile.uid,
            "email" to profile.email,
            "display_name" to profile.displayName,
            "role" to profile.role.name,
            "floor" to profile.floor.name,
            "team" to profile.team.name,
            "active" to profile.active,
            "manager_uids" to profile.managerUids.distinct().take(10),
            "legacy_pj_flag" to profile.legacyPjFlag,
            "nip_or_mrn" to profile.nipOrMrn?.takeIf { it.isNotBlank() },
            "created_by_uid" to profile.createdByUid?.takeIf { it.isNotBlank() },
            "created_at" to FieldValue.serverTimestamp(),
            "updated_at" to FieldValue.serverTimestamp()
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toPatientRecord(doc: DocumentSnapshot): PatientRecord {
        return PatientRecord(
            patientUid = doc.getString("patient_uid") ?: doc.id,
            mrn = doc.getString("mrn") ?: "",
            fullName = doc.getString("full_name") ?: "",
            floor = FloorCode.fromRaw(doc.getString("floor")),
            team = TeamCode.fromRaw(doc.getString("team")),
            scheduleType = ScheduleType.fromRaw(doc.getString("schedule_type")),
            dayPair = ScheduleDayPair.fromRaw(doc.getString("day_pair")),
            bbkKg = (doc.get("bbk_kg") as? Number)?.toDouble() ?: 60.0,
            idwgMaxPercent = (doc.get("idwg_max_percent") as? Number)?.toDouble() ?: 0.05,
            residualUrineMl = (doc.get("residual_urine_ml") as? Number)?.toInt() ?: 0,
            clinicalAdjustmentMl = (doc.get("clinical_adjustment_ml") as? Number)?.toInt() ?: 0,
            ownerUid = doc.getString("owner_uid") ?: "",
            careTeamUids = doc.stringList("care_team_uids"),
            active = doc.getBoolean("active") ?: true,
            linkedUserUid = doc.getString("linked_user_uid"),
            primaryPpUid = doc.getString("primary_pp_uid"),
            notes = doc.getString("notes"),
            createdAt = doc.getTimestamp("created_at", estimate),
            updatedAt = doc.getTimestamp("updated_at", estimate)
        )
    }

    fun patientCreateMap(patient: PatientRecord): Map<String, Any> {
        val raw = linkedMapOf<String, Any?>(
            "patient_uid" to patient.patientUid,
            "mrn" to patient.mrn,
            "full_name" to patient.fullName,
            "floor" to patient.floor.name,
            "team" to patient.team.name,
            "schedule_type" to patient.scheduleType.name,
            "day_pair" to patient.dayPair.name,
            "bbk_kg" to patient.bbkKg,
            "idwg_max_percent" to patient.idwgMaxPercent,
            "residual_urine_ml" to patient.residualUrineMl.toLong(),
            "clinical_adjustment_ml" to patient.clinicalAdjustmentMl.toLong(),
            "owner_uid" to patient.ownerUid,
            "care_team_uids" to patient.careTeamUids.distinct().take(25),
            "active" to patient.active,
            "linked_user_uid" to patient.linkedUserUid?.takeIf { it.isNotBlank() },
            "primary_pp_uid" to patient.primaryPpUid?.takeIf { it.isNotBlank() },
            "notes" to patient.notes?.takeIf { it.isNotBlank() },
            "created_at" to FieldValue.serverTimestamp(),
            "updated_at" to FieldValue.serverTimestamp()
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toDialysisSchedule(doc: DocumentSnapshot): DialysisSchedule {
        return DialysisSchedule(
            scheduleId = doc.id,
            patientUid = doc.getString("patient_uid") ?: "",
            scheduleType = ScheduleType.fromRaw(doc.getString("schedule_type")),
            dayPair = ScheduleDayPair.fromRaw(doc.getString("day_pair")),
            floor = FloorCode.fromRaw(doc.getString("floor")),
            team = TeamCode.fromRaw(doc.getString("team")),
            shiftLabel = doc.getString("shift_label") ?: "Shift Pagi",
            status = ScheduleStatus.fromRaw(doc.getString("status")),
            idempotencyKey = doc.getString("idempotency_key") ?: "",
            createdByUid = doc.getString("created_by_uid") ?: "",
            careTeamUids = doc.stringList("care_team_uids"),
            karuCallNote = doc.getString("karu_call_note"),
            scheduledDateWib = doc.getString("scheduled_date_wib"),
            createdAt = doc.getTimestamp("created_at", estimate),
            updatedAt = doc.getTimestamp("updated_at", estimate)
        )
    }

    fun scheduleCreateMap(schedule: DialysisSchedule): Map<String, Any> {
        val raw = linkedMapOf<String, Any?>(
            "patient_uid" to schedule.patientUid,
            "schedule_type" to schedule.scheduleType.name,
            "day_pair" to schedule.dayPair.name,
            "floor" to schedule.floor.name,
            "team" to schedule.team.name,
            "shift_label" to schedule.shiftLabel,
            "status" to schedule.status.name,
            "idempotency_key" to schedule.idempotencyKey,
            "created_by_uid" to schedule.createdByUid,
            "care_team_uids" to schedule.careTeamUids.distinct().take(25),
            "karu_call_note" to schedule.karuCallNote?.takeIf { it.isNotBlank() },
            "scheduled_date_wib" to schedule.scheduledDateWib?.takeIf { it.isNotBlank() },
            "created_at" to FieldValue.serverTimestamp(),
            "updated_at" to FieldValue.serverTimestamp()
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toFluidLog(doc: DocumentSnapshot): FluidLog {
        return FluidLog(
            logId = doc.id,
            patientUid = doc.getString("patient_uid") ?: "",
            volumeMl = (doc.get("volume_ml") as? Number)?.toInt() ?: 0,
            intakeType = FluidIntakeType.fromRaw(doc.getString("intake_type")),
            logDateWib = doc.getString("log_date_wib") ?: "",
            recordedAtWib = doc.getString("recorded_at_wib") ?: "",
            idempotencyKey = doc.getString("idempotency_key") ?: "",
            createdByUid = doc.getString("created_by_uid") ?: "",
            createdByRole = UserRole.fromRaw(doc.getString("created_by_role")),
            careTeamUids = doc.stringList("care_team_uids"),
            note = doc.getString("note"),
            verifiedByUid = doc.getString("verified_by_uid"),
            hasPendingLocalWrite = doc.metadata.hasPendingWrites(),
            createdAt = doc.getTimestamp("created_at", estimate),
            updatedAt = doc.getTimestamp("updated_at", estimate)
        )
    }

    fun fluidLogCreateMap(log: FluidLog): Map<String, Any> {
        val raw = linkedMapOf<String, Any?>(
            "patient_uid" to log.patientUid,
            "volume_ml" to log.volumeMl.toLong(),
            "intake_type" to log.intakeType.name,
            "log_date_wib" to log.logDateWib,
            "recorded_at_wib" to log.recordedAtWib,
            "idempotency_key" to log.idempotencyKey,
            "created_by_uid" to log.createdByUid,
            "created_by_role" to log.createdByRole.name,
            "care_team_uids" to log.careTeamUids.distinct().take(25),
            "note" to log.note?.takeIf { it.isNotBlank() },
            "verified_by_uid" to log.verifiedByUid?.takeIf { it.isNotBlank() },
            "created_at" to FieldValue.serverTimestamp(),
            "updated_at" to FieldValue.serverTimestamp()
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toBbkValidation(doc: DocumentSnapshot): BbkValidation {
        return BbkValidation(
            validationId = doc.id,
            patientUid = doc.getString("patient_uid") ?: "",
            proposedBbkKg = (doc.get("proposed_bbk_kg") as? Number)?.toDouble() ?: 60.0,
            preHdWeightKg = (doc.get("pre_hd_weight_kg") as? Number)?.toDouble() ?: 62.0,
            postHdWeightKg = (doc.get("post_hd_weight_kg") as? Number)?.toDouble() ?: 60.0,
            status = BbkValidationStatus.fromRaw(doc.getString("status")),
            recordedAtWib = doc.getString("recorded_at_wib") ?: "",
            idempotencyKey = doc.getString("idempotency_key") ?: "",
            createdByUid = doc.getString("created_by_uid") ?: "",
            careTeamUids = doc.stringList("care_team_uids"),
            validatedByUid = doc.getString("validated_by_uid"),
            validatedByRole = doc.getString("validated_by_role"),
            clinicalNote = doc.getString("clinical_note"),
            createdAt = doc.getTimestamp("created_at", estimate),
            updatedAt = doc.getTimestamp("updated_at", estimate)
        )
    }

    fun bbkValidationCreateMap(item: BbkValidation): Map<String, Any> {
        val raw = linkedMapOf<String, Any?>(
            "patient_uid" to item.patientUid,
            "proposed_bbk_kg" to item.proposedBbkKg,
            "pre_hd_weight_kg" to item.preHdWeightKg,
            "post_hd_weight_kg" to item.postHdWeightKg,
            "status" to item.status.name,
            "recorded_at_wib" to item.recordedAtWib,
            "idempotency_key" to item.idempotencyKey,
            "created_by_uid" to item.createdByUid,
            "care_team_uids" to item.careTeamUids.distinct().take(25),
            "validated_by_uid" to item.validatedByUid?.takeIf { it.isNotBlank() },
            "validated_by_role" to item.validatedByRole?.takeIf { it.isNotBlank() },
            "clinical_note" to item.clinicalNote?.takeIf { it.isNotBlank() },
            "created_at" to FieldValue.serverTimestamp(),
            "updated_at" to FieldValue.serverTimestamp()
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toClinicalOrder(doc: DocumentSnapshot): ClinicalOrder {
        return ClinicalOrder(
            orderId = doc.id,
            patientUid = doc.getString("patient_uid") ?: "",
            category = ClinicalOrderCategory.fromRaw(doc.getString("category")),
            title = doc.getString("title") ?: "",
            instruction = doc.getString("instruction") ?: "",
            status = ClinicalOrderStatus.fromRaw(doc.getString("status")),
            recordedAtWib = doc.getString("recorded_at_wib") ?: "",
            idempotencyKey = doc.getString("idempotency_key") ?: "",
            createdByUid = doc.getString("created_by_uid") ?: "",
            createdByRole = UserRole.fromRaw(doc.getString("created_by_role")),
            careTeamUids = doc.stringList("care_team_uids"),
            targetIdwgPercent = (doc.get("target_idwg_percent") as? Number)?.toDouble(),
            pharmacyVerifiedByUid = doc.getString("pharmacy_verified_by_uid"),
            pharmacyNote = doc.getString("pharmacy_note"),
            createdAt = doc.getTimestamp("created_at", estimate),
            updatedAt = doc.getTimestamp("updated_at", estimate)
        )
    }

    fun clinicalOrderCreateMap(order: ClinicalOrder): Map<String, Any> {
        val raw = linkedMapOf<String, Any?>(
            "patient_uid" to order.patientUid,
            "category" to order.category.name,
            "title" to order.title,
            "instruction" to order.instruction,
            "status" to order.status.name,
            "recorded_at_wib" to order.recordedAtWib,
            "idempotency_key" to order.idempotencyKey,
            "created_by_uid" to order.createdByUid,
            "created_by_role" to order.createdByRole.name,
            "care_team_uids" to order.careTeamUids.distinct().take(25),
            "target_idwg_percent" to order.targetIdwgPercent,
            "pharmacy_verified_by_uid" to order.pharmacyVerifiedByUid?.takeIf { it.isNotBlank() },
            "pharmacy_note" to order.pharmacyNote?.takeIf { it.isNotBlank() },
            "created_at" to FieldValue.serverTimestamp(),
            "updated_at" to FieldValue.serverTimestamp()
        )
        return raw.filterValues { it != null }.mapValues { it.value!! }
    }

    fun toAuditLog(doc: DocumentSnapshot): AuditLog {
        return AuditLog(
            auditId = doc.id,
            actorUid = doc.getString("actor_uid") ?: "",
            actorRole = UserRole.fromRaw(doc.getString("actor_role")),
            action = doc.getString("action") ?: "",
            targetCollection = doc.getString("target_collection") ?: "",
            targetDocId = doc.getString("target_doc_id") ?: "",
            summary = doc.getString("summary") ?: "",
            timestampWib = doc.getString("timestamp_wib") ?: "",
            idempotencyKey = doc.getString("idempotency_key") ?: "",
            createdAt = doc.getTimestamp("created_at", estimate)
        )
    }

    fun auditLogCreateMap(audit: AuditLog): Map<String, Any> {
        return linkedMapOf(
            "actor_uid" to audit.actorUid,
            "actor_role" to audit.actorRole.name,
            "action" to audit.action,
            "target_collection" to audit.targetCollection,
            "target_doc_id" to audit.targetDocId,
            "summary" to audit.summary,
            "timestamp_wib" to audit.timestampWib,
            "idempotency_key" to audit.idempotencyKey,
            "created_at" to FieldValue.serverTimestamp()
        )
    }
}
