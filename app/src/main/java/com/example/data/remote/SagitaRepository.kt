package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.PendingWriteDao
import com.example.data.local.PendingWriteEntity
import com.example.data.local.SagitaLocalDatabase
import com.example.domain.calculator.WibTimeUtils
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
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Offline-first repository for SAGITA's 7 canonical Firestore collections:
 * users, patients, schedules, fluid_logs, bbk_validations, clinical_orders, audit_logs.
 *
 * Uses Firestore PersistentCacheSettings + Room PendingWriteDao with idempotency_key
 * deduplication and WIB timestamps.
 */
class SagitaRepository(
    private val db: FirebaseFirestore,
    private val pendingWriteDao: PendingWriteDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    constructor(context: Context) : this(
        db = createConfiguredFirestore(context.applicationContext),
        pendingWriteDao = SagitaLocalDatabase.getInstance(context.applicationContext).pendingWriteDao()
    )

    companion object {
        const val COL_USERS = "users"
        const val COL_PATIENTS = "patients"
        const val COL_SCHEDULES = "schedules"
        const val COL_FLUID_LOGS = "fluid_logs"
        const val COL_BBK_VALIDATIONS = "bbk_validations"
        const val COL_CLINICAL_ORDERS = "clinical_orders"
        const val COL_AUDIT_LOGS = "audit_logs"

        const val BOOTSTRAP_SUPER_ADMIN_EMAIL = "eric.rahman80@gmail.com"
        private const val ONLINE_ACK_TIMEOUT_MS = 4500L

        fun createConfiguredFirestore(appContext: Context): FirebaseFirestore {
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(databaseId)
            try {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                            .build()
                    )
                    .build()
                firestore.firestoreSettings = settings
            } catch (_: IllegalStateException) {
                // Settings already configured for this process instance
            }
            return firestore
        }
    }

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "User must be signed in with Google before accessing Firestore."
        }
        return uid
    }

    private fun isBootstrapSuperAdminSession(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(BOOTSTRAP_SUPER_ADMIN_EMAIL, ignoreCase = true)
    }

    // -------------------------------------------------------------------------
    // Offline Write Queue Observation
    // -------------------------------------------------------------------------

    fun observePendingWriteCount(): Flow<Int> = pendingWriteDao.observePendingCount()

    fun observeRecentOfflineQueue(): Flow<List<PendingWriteEntity>> = pendingWriteDao.observeRecentWrites()

    // -------------------------------------------------------------------------
    // User Session Bootstrap & Real-Time Observation (7 Canonical Collections)
    // -------------------------------------------------------------------------

    suspend fun ensureCurrentUserProfile(): Result<UserProfile> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val uid = user.uid
        val docPath = "$COL_USERS/$uid"
        return try {
            val docRef = db.collection(COL_USERS).document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                Result.success(FirestoreMappers.toUserProfile(snap))
            } else {
                val isBootstrap = isBootstrapSuperAdminSession()
                val newProfile = UserProfile(
                    uid = uid,
                    email = user.email ?: "user@sagita.local",
                    displayName = user.displayName?.takeIf { it.isNotBlank() }
                        ?: if (isBootstrap) "Eric Rahman Januar, S.Kep., Ners" else "Pengguna SAGITA",
                    role = if (isBootstrap) UserRole.SUPER_ADMIN else UserRole.PASIEN,
                    floor = if (isBootstrap) FloorCode.ALL else FloorCode.FLOOR_1,
                    team = if (isBootstrap) TeamCode.NONE else TeamCode.TIM_A,
                    active = true,
                    managerUids = if (isBootstrap) listOf(uid) else emptyList(),
                    legacyPjFlag = false,
                    nipOrMrn = if (isBootstrap) "SADM-001" else "MRN-${uid.take(6).uppercase()}",
                    createdByUid = uid
                )
                docRef.set(FirestoreMappers.userCreateMap(newProfile)).await()
                Result.success(newProfile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeCurrentUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "$COL_USERS/$uid"
        emitAll(
            db.collection(COL_USERS).document(uid)
                .snapshots()
                .map { snap -> if (snap.exists()) FirestoreMappers.toUserProfile(snap) else null }
                .catch { error ->
                    logFlowErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeUsers(uid: String): Flow<List<UserProfile>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = if (isBootstrapSuperAdminSession()) {
            db.collection(COL_USERS)
        } else {
            db.collection(COL_USERS).whereEqualTo("uid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.map(FirestoreMappers::toUserProfile)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    logFlowErrorIfActive(error, OperationType.LIST, COL_USERS, uid)
                    throw error
                }
        )
    }

    fun observePatients(uid: String): Flow<List<PatientRecord>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = if (isBootstrapSuperAdminSession()) {
            db.collection(COL_PATIENTS)
        } else {
            db.collection(COL_PATIENTS).whereArrayContains("care_team_uids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.map(FirestoreMappers::toPatientRecord)
                        .sortedBy { it.fullName.lowercase() }
                }
                .catch { error ->
                    logFlowErrorIfActive(error, OperationType.LIST, COL_PATIENTS, uid)
                    throw error
                }
        )
    }

    fun observeSchedules(uid: String): Flow<List<DialysisSchedule>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = if (isBootstrapSuperAdminSession()) {
            db.collection(COL_SCHEDULES)
        } else {
            db.collection(COL_SCHEDULES).whereArrayContains("care_team_uids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.map(FirestoreMappers::toDialysisSchedule)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logFlowErrorIfActive(error, OperationType.LIST, COL_SCHEDULES, uid)
                    throw error
                }
        )
    }

    fun observeFluidLogs(uid: String): Flow<List<FluidLog>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = if (isBootstrapSuperAdminSession()) {
            db.collection(COL_FLUID_LOGS)
        } else {
            db.collection(COL_FLUID_LOGS).whereArrayContains("care_team_uids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.map(FirestoreMappers::toFluidLog)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logFlowErrorIfActive(error, OperationType.LIST, COL_FLUID_LOGS, uid)
                    throw error
                }
        )
    }

    fun observeBbkValidations(uid: String): Flow<List<BbkValidation>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = if (isBootstrapSuperAdminSession()) {
            db.collection(COL_BBK_VALIDATIONS)
        } else {
            db.collection(COL_BBK_VALIDATIONS).whereArrayContains("care_team_uids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.map(FirestoreMappers::toBbkValidation)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logFlowErrorIfActive(error, OperationType.LIST, COL_BBK_VALIDATIONS, uid)
                    throw error
                }
        )
    }

    fun observeClinicalOrders(uid: String): Flow<List<ClinicalOrder>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = if (isBootstrapSuperAdminSession()) {
            db.collection(COL_CLINICAL_ORDERS)
        } else {
            db.collection(COL_CLINICAL_ORDERS).whereArrayContains("care_team_uids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.map(FirestoreMappers::toClinicalOrder)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logFlowErrorIfActive(error, OperationType.LIST, COL_CLINICAL_ORDERS, uid)
                    throw error
                }
        )
    }

    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val query = if (isBootstrapSuperAdminSession()) {
            db.collection(COL_AUDIT_LOGS)
        } else {
            db.collection(COL_AUDIT_LOGS).whereEqualTo("actor_uid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.documents.map(FirestoreMappers::toAuditLog)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logFlowErrorIfActive(error, OperationType.LIST, COL_AUDIT_LOGS, uid)
                    throw error
                }
        )
    }

    // -------------------------------------------------------------------------
    // Offline-First Mutations (with idempotency_key + Room Queue + Audit Logs)
    // -------------------------------------------------------------------------

    suspend fun logFluidIntake(
        patient: PatientRecord,
        volumeMl: Int,
        intakeType: FluidIntakeType,
        note: String?,
        actorRole: UserRole
    ): Result<Unit> {
        val idempotencyKey = WibTimeUtils.generateIdempotencyKey("fl")
        val docId = idempotencyKey
        val path = "$COL_FLUID_LOGS/$docId"
        return try {
            val uid = requireUserId()
            require(volumeMl in 1..3000) { "Volume cairan harus antara 1 - 3000 mL" }
            val nowWib = WibTimeUtils.formatTimestampWib()
            val dateWib = WibTimeUtils.currentDateKeyWib()
            val careTeam = (patient.careTeamUids + listOf(uid, patient.patientUid)).distinct().take(25)

            val log = FluidLog(
                logId = docId,
                patientUid = patient.patientUid,
                volumeMl = volumeMl,
                intakeType = intakeType,
                logDateWib = dateWib,
                recordedAtWib = nowWib,
                idempotencyKey = idempotencyKey,
                createdByUid = uid,
                createdByRole = actorRole,
                careTeamUids = careTeam,
                note = note?.trim()?.take(240)?.takeIf { it.isNotBlank() }
            )

            enqueueOfflineAwareWrite(
                idempotencyKey = idempotencyKey,
                collectionName = COL_FLUID_LOGS,
                documentId = docId,
                operationType = OperationType.CREATE,
                summaryLabel = "${patient.fullName} +${volumeMl} mL (${intakeType.labelId})",
                payload = FirestoreMappers.fluidLogCreateMap(log)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFluidLog(
        log: FluidLog,
        actorRole: UserRole
    ): Result<Unit> {
        val path = "$COL_FLUID_LOGS/${log.logId}"
        return try {
            val uid = requireUserId()
            require(log.logId.isNotBlank()) { "Log ID tidak valid" }
            db.collection(COL_FLUID_LOGS).document(log.logId).delete().await()
            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = "DELETE_FLUID_LOG",
                targetCollection = COL_FLUID_LOGS,
                targetDocId = log.logId,
                summary = "Menghapus log cairan ${log.volumeMl} mL (${log.intakeType.labelId}) pasien ${log.patientUid}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun submitBbkValidation(
        patient: PatientRecord,
        proposedBbkKg: Double,
        preHdWeightKg: Double,
        postHdWeightKg: Double,
        clinicalNote: String?,
        actorRole: UserRole,
        autoValidateIfAuthorized: Boolean = false
    ): Result<Unit> {
        val idempotencyKey = WibTimeUtils.generateIdempotencyKey("bbk")
        val docId = idempotencyKey
        val path = "$COL_BBK_VALIDATIONS/$docId"
        return try {
            val uid = requireUserId()
            require(proposedBbkKg in 15.0..250.0) { "BBK harus 15 - 250 kg" }
            require(preHdWeightKg in 15.0..260.0) { "BB Pre-HD harus 15 - 260 kg" }
            require(postHdWeightKg in 15.0..260.0) { "BB Post-HD harus 15 - 260 kg" }
            val nowWib = WibTimeUtils.formatTimestampWib()
            val canValidate = actorRole in listOf(UserRole.SUPER_ADMIN, UserRole.KARU, UserRole.PP, UserRole.DOKTER)
            val status = if (autoValidateIfAuthorized && canValidate) {
                BbkValidationStatus.VALIDATED
            } else {
                BbkValidationStatus.PENDING
            }
            val careTeam = (patient.careTeamUids + listOf(uid, patient.patientUid)).distinct().take(25)

            val item = BbkValidation(
                validationId = docId,
                patientUid = patient.patientUid,
                proposedBbkKg = proposedBbkKg,
                preHdWeightKg = preHdWeightKg,
                postHdWeightKg = postHdWeightKg,
                status = status,
                recordedAtWib = nowWib,
                idempotencyKey = idempotencyKey,
                createdByUid = uid,
                careTeamUids = careTeam,
                validatedByUid = if (status == BbkValidationStatus.VALIDATED) uid else null,
                validatedByRole = if (status == BbkValidationStatus.VALIDATED) actorRole.name else null,
                clinicalNote = clinicalNote?.trim()?.take(300)?.takeIf { it.isNotBlank() }
            )

            enqueueOfflineAwareWrite(
                idempotencyKey = idempotencyKey,
                collectionName = COL_BBK_VALIDATIONS,
                documentId = docId,
                operationType = OperationType.CREATE,
                summaryLabel = "BBK ${patient.fullName}: ${proposedBbkKg} kg (${status.labelId})",
                payload = FirestoreMappers.bbkValidationCreateMap(item)
            )

            if (status == BbkValidationStatus.VALIDATED) {
                db.collection(COL_PATIENTS).document(patient.patientUid).update(
                    mapOf(
                        "bbk_kg" to proposedBbkKg,
                        "updated_at" to FieldValue.serverTimestamp()
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun decideBbkValidation(
        validation: BbkValidation,
        approve: Boolean,
        note: String?,
        actorRole: UserRole
    ): Result<Unit> {
        val path = "$COL_BBK_VALIDATIONS/${validation.validationId}"
        return try {
            val uid = requireUserId()
            val newStatus = if (approve) BbkValidationStatus.VALIDATED else BbkValidationStatus.REJECTED
            val updates = linkedMapOf<String, Any>(
                "status" to newStatus.name,
                "validated_by_uid" to uid,
                "validated_by_role" to actorRole.name,
                "updated_at" to FieldValue.serverTimestamp()
            )
            note?.trim()?.take(300)?.takeIf { it.isNotBlank() }?.let { updates["clinical_note"] = it }

            db.collection(COL_BBK_VALIDATIONS).document(validation.validationId).update(updates).await()

            if (approve) {
                db.collection(COL_PATIENTS).document(validation.patientUid).update(
                    mapOf(
                        "bbk_kg" to validation.proposedBbkKg,
                        "updated_at" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = if (approve) "VALIDATE_BBK" else "REJECT_BBK",
                targetCollection = COL_BBK_VALIDATIONS,
                targetDocId = validation.validationId,
                summary = "${newStatus.labelId} BBK ${validation.proposedBbkKg} kg untuk pasien ${validation.patientUid}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createClinicalOrder(
        patient: PatientRecord,
        category: ClinicalOrderCategory,
        title: String,
        instruction: String,
        targetIdwgPercent: Double?,
        actorRole: UserRole
    ): Result<Unit> {
        val idempotencyKey = WibTimeUtils.generateIdempotencyKey("ord")
        val docId = idempotencyKey
        val path = "$COL_CLINICAL_ORDERS/$docId"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanInstruction = instruction.trim().take(600)
            require(cleanTitle.length >= 2) { "Judul instruksi minimal 2 karakter" }
            require(cleanInstruction.length >= 2) { "Detail instruksi minimal 2 karakter" }
            val safeIdwg = targetIdwgPercent?.coerceIn(0.01, 0.10)
            val careTeam = (patient.careTeamUids + listOf(uid, patient.patientUid)).distinct().take(25)

            val order = ClinicalOrder(
                orderId = docId,
                patientUid = patient.patientUid,
                category = category,
                title = cleanTitle,
                instruction = cleanInstruction,
                status = ClinicalOrderStatus.ACTIVE,
                recordedAtWib = WibTimeUtils.formatTimestampWib(),
                idempotencyKey = idempotencyKey,
                createdByUid = uid,
                createdByRole = actorRole,
                careTeamUids = careTeam,
                targetIdwgPercent = safeIdwg
            )

            enqueueOfflineAwareWrite(
                idempotencyKey = idempotencyKey,
                collectionName = COL_CLINICAL_ORDERS,
                documentId = docId,
                operationType = OperationType.CREATE,
                summaryLabel = "Order ${category.labelId}: $cleanTitle",
                payload = FirestoreMappers.clinicalOrderCreateMap(order)
            )

            if (safeIdwg != null && category == ClinicalOrderCategory.FLUID_TARGET) {
                db.collection(COL_PATIENTS).document(patient.patientUid).update(
                    mapOf(
                        "idwg_max_percent" to safeIdwg,
                        "updated_at" to FieldValue.serverTimestamp()
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyClinicalOrderPharmacy(
        order: ClinicalOrder,
        pharmacyNote: String,
        actorRole: UserRole
    ): Result<Unit> {
        val path = "$COL_CLINICAL_ORDERS/${order.orderId}"
        return try {
            val uid = requireUserId()
            val updates = linkedMapOf<String, Any>(
                "status" to ClinicalOrderStatus.PHARMACY_VERIFIED.name,
                "pharmacy_verified_by_uid" to uid,
                "pharmacy_note" to pharmacyNote.trim().ifBlank { "Diverifikasi Farmasi Klinis" }.take(300),
                "updated_at" to FieldValue.serverTimestamp()
            )
            db.collection(COL_CLINICAL_ORDERS).document(order.orderId).update(updates).await()
            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = "PHARMACY_VERIFY_ORDER",
                targetCollection = COL_CLINICAL_ORDERS,
                targetDocId = order.orderId,
                summary = "Verifikasi farmasi untuk instruksi ${order.title}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createPatient(
        fullName: String,
        mrn: String,
        floor: FloorCode,
        team: TeamCode,
        scheduleType: ScheduleType,
        dayPair: ScheduleDayPair,
        bbkKg: Double,
        residualUrineMl: Int,
        actorRole: UserRole
    ): Result<Unit> {
        val idempotencyKey = WibTimeUtils.generateIdempotencyKey("pt")
        val patientUid = idempotencyKey
        val path = "$COL_PATIENTS/$patientUid"
        return try {
            val uid = requireUserId()
            val safeFloor = if (floor == FloorCode.ALL) FloorCode.FLOOR_1 else floor
            val safeTeam = if (team.floor != safeFloor) TeamCode.teamsForFloor(safeFloor).first() else team
            val cleanName = fullName.trim().take(120)
            val cleanMrn = mrn.trim().take(40)
            require(cleanName.length >= 2) { "Nama pasien minimal 2 karakter" }
            require(cleanMrn.length >= 2) { "Nomor RM minimal 2 karakter" }
            require(bbkKg in 15.0..250.0) { "BBK harus antara 15 - 250 kg" }

            val patient = PatientRecord(
                patientUid = patientUid,
                mrn = cleanMrn,
                fullName = cleanName,
                floor = safeFloor,
                team = safeTeam,
                scheduleType = scheduleType,
                dayPair = dayPair,
                bbkKg = bbkKg,
                idwgMaxPercent = 0.05,
                residualUrineMl = residualUrineMl.coerceIn(0, 5000),
                clinicalAdjustmentMl = 0,
                ownerUid = uid,
                careTeamUids = listOf(uid, patientUid).distinct(),
                active = true
            )

            enqueueOfflineAwareWrite(
                idempotencyKey = idempotencyKey,
                collectionName = COL_PATIENTS,
                documentId = patientUid,
                operationType = OperationType.CREATE,
                summaryLabel = "Pasien baru: $cleanName (${safeFloor.shortCode} ${safeTeam.labelId})",
                payload = FirestoreMappers.patientCreateMap(patient)
            )

            val schedKey = WibTimeUtils.generateIdempotencyKey("sch")
            val schedule = DialysisSchedule(
                scheduleId = schedKey,
                patientUid = patientUid,
                scheduleType = scheduleType,
                dayPair = dayPair,
                floor = safeFloor,
                team = safeTeam,
                shiftLabel = if (scheduleType == ScheduleType.NON_REGULER) "Panggilan KARU" else "Shift Pagi (07:00 WIB)",
                status = if (scheduleType == ScheduleType.NON_REGULER) ScheduleStatus.CALLED_BY_KARU else ScheduleStatus.ACTIVE,
                idempotencyKey = schedKey,
                createdByUid = uid,
                careTeamUids = patient.careTeamUids,
                scheduledDateWib = WibTimeUtils.currentDateKeyWib()
            )
            db.collection(COL_SCHEDULES).document(schedKey).set(FirestoreMappers.scheduleCreateMap(schedule))

            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = "CREATE_PATIENT",
                targetCollection = COL_PATIENTS,
                targetDocId = patientUid,
                summary = "Menambahkan pasien $cleanName ($cleanMrn) di ${safeFloor.labelId} / ${safeTeam.labelId}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePatient(patient: PatientRecord, actorRole: UserRole): Result<Unit> {
        val path = "$COL_PATIENTS/${patient.patientUid}"
        return try {
            val uid = requireUserId()
            db.collection(COL_PATIENTS).document(patient.patientUid).delete().await()
            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = "DELETE_PATIENT",
                targetCollection = COL_PATIENTS,
                targetDocId = patient.patientUid,
                summary = "Menghapus data pasien ${patient.fullName} (${patient.mrn})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createStaffAccount(
        displayName: String,
        email: String,
        role: UserRole,
        floor: FloorCode,
        team: TeamCode,
        nipOrMrn: String,
        legacyPjFlag: Boolean,
        actorRole: UserRole
    ): Result<Unit> {
        val idempotencyKey = WibTimeUtils.generateIdempotencyKey("usr")
        val targetUid = idempotencyKey
        val path = "$COL_USERS/$targetUid"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(120)
            val cleanEmail = email.trim().take(160)
            require(cleanName.length >= 2) { "Nama petugas minimal 2 karakter" }
            require(cleanEmail.contains("@")) { "Email petugas tidak valid" }

            val profile = UserProfile(
                uid = targetUid,
                email = cleanEmail,
                displayName = cleanName,
                role = role,
                floor = floor,
                team = team,
                active = true,
                managerUids = listOf(uid),
                legacyPjFlag = legacyPjFlag,
                nipOrMrn = nipOrMrn.trim().take(64).ifBlank { null },
                createdByUid = uid
            )

            enqueueOfflineAwareWrite(
                idempotencyKey = idempotencyKey,
                collectionName = COL_USERS,
                documentId = targetUid,
                operationType = OperationType.CREATE,
                summaryLabel = "Akun baru: $cleanName (${role.labelId})",
                payload = FirestoreMappers.userCreateMap(profile)
            )
            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = "CREATE_USER_ACCOUNT",
                targetCollection = COL_USERS,
                targetDocId = targetUid,
                summary = "Membuat akun $cleanName peran ${role.name} (${floor.name}/${team.name}, legacy_pj=$legacyPjFlag)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserAccount(target: UserProfile, actorRole: UserRole): Result<Unit> {
        val path = "$COL_USERS/${target.uid}"
        return try {
            val uid = requireUserId()
            require(target.uid != uid) { "Tidak dapat menghapus akun yang sedang aktif." }
            db.collection(COL_USERS).document(target.uid).delete().await()
            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = "DELETE_USER_ACCOUNT",
                targetCollection = COL_USERS,
                targetDocId = target.uid,
                summary = "Menghapus akun ${target.displayName} (${target.role.name})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createKaruNonRegulerCall(
        patient: PatientRecord,
        note: String,
        actorRole: UserRole
    ): Result<Unit> {
        val key = WibTimeUtils.generateIdempotencyKey("karucall")
        val path = "$COL_SCHEDULES/$key"
        return try {
            val uid = requireUserId()
            val schedule = DialysisSchedule(
                scheduleId = key,
                patientUid = patient.patientUid,
                scheduleType = ScheduleType.NON_REGULER,
                dayPair = ScheduleDayPair.ON_CALL,
                floor = patient.floor,
                team = patient.team,
                shiftLabel = "Panggilan Cito KARU",
                status = ScheduleStatus.CALLED_BY_KARU,
                idempotencyKey = key,
                createdByUid = uid,
                careTeamUids = (patient.careTeamUids + uid).distinct().take(25),
                karuCallNote = note.trim().ifBlank { "Panggilan HD Non-Reguler oleh KARU" }.take(300),
                scheduledDateWib = WibTimeUtils.currentDateKeyWib()
            )
            enqueueOfflineAwareWrite(
                idempotencyKey = key,
                collectionName = COL_SCHEDULES,
                documentId = key,
                operationType = OperationType.CREATE,
                summaryLabel = "Panggilan KARU: ${patient.fullName}",
                payload = FirestoreMappers.scheduleCreateMap(schedule)
            )
            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = "KARU_NON_REGULER_CALL",
                targetCollection = COL_SCHEDULES,
                targetDocId = key,
                summary = "Jadwal Non-Reguler panggilan KARU untuk ${patient.fullName}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * SUPER_ADMIN-only initial clinical unit provisioning helper that creates real
     * Floor 1 (Tim A/B) and Floor 2 (Tim C/D) HD patients, schedules, fluid logs,
     * BBK validations, and clinical orders directly in Firestore.
     */
    suspend fun seedInitialUnitData(actorRole: UserRole): Result<Unit> {
        return try {
            val uid = requireUserId()
            val todayWib = WibTimeUtils.currentDateKeyWib()
            val nowWib = WibTimeUtils.formatTimestampWib()

            val seedPatients = listOf(
                PatientRecord(
                    patientUid = "pt_floor1_tima_01",
                    mrn = "RM-HD-1001",
                    fullName = "Tn. Hendra Wijaya",
                    floor = FloorCode.FLOOR_1,
                    team = TeamCode.TIM_A,
                    scheduleType = ScheduleType.REGULER_2X,
                    dayPair = ScheduleDayPair.MON_THU,
                    bbkKg = 62.0,
                    idwgMaxPercent = 0.05,
                    residualUrineMl = 200,
                    ownerUid = uid,
                    careTeamUids = listOf(uid, "pt_floor1_tima_01")
                ),
                PatientRecord(
                    patientUid = "pt_floor1_timb_02",
                    mrn = "RM-HD-1002",
                    fullName = "Ny. Siti Rahmawati",
                    floor = FloorCode.FLOOR_1,
                    team = TeamCode.TIM_B,
                    scheduleType = ScheduleType.REGULER_2X,
                    dayPair = ScheduleDayPair.TUE_FRI,
                    bbkKg = 54.0,
                    idwgMaxPercent = 0.05,
                    residualUrineMl = 150,
                    ownerUid = uid,
                    careTeamUids = listOf(uid, "pt_floor1_timb_02")
                ),
                PatientRecord(
                    patientUid = "pt_floor2_timc_03",
                    mrn = "RM-HD-2001",
                    fullName = "Tn. Bambang Sutrisno",
                    floor = FloorCode.FLOOR_2,
                    team = TeamCode.TIM_C,
                    scheduleType = ScheduleType.REGULER_1X,
                    dayPair = ScheduleDayPair.WED_ONLY,
                    bbkKg = 68.0,
                    idwgMaxPercent = 0.05,
                    residualUrineMl = 350,
                    ownerUid = uid,
                    careTeamUids = listOf(uid, "pt_floor2_timc_03")
                ),
                PatientRecord(
                    patientUid = "pt_floor2_timd_04",
                    mrn = "RM-HD-2002",
                    fullName = "Ny. Dewi Kartika",
                    floor = FloorCode.FLOOR_2,
                    team = TeamCode.TIM_D,
                    scheduleType = ScheduleType.NON_REGULER,
                    dayPair = ScheduleDayPair.ON_CALL,
                    bbkKg = 58.0,
                    idwgMaxPercent = 0.04,
                    residualUrineMl = 250,
                    ownerUid = uid,
                    careTeamUids = listOf(uid, "pt_floor2_timd_04")
                )
            )

            for (patient in seedPatients) {
                db.collection(COL_PATIENTS)
                    .document(patient.patientUid)
                    .set(FirestoreMappers.patientCreateMap(patient))
                    .await()

                val schedId = "sch_init_${patient.patientUid}"
                val sched = DialysisSchedule(
                    scheduleId = schedId,
                    patientUid = patient.patientUid,
                    scheduleType = patient.scheduleType,
                    dayPair = patient.dayPair,
                    floor = patient.floor,
                    team = patient.team,
                    shiftLabel = if (patient.floor == FloorCode.FLOOR_1) "Shift Pagi (07:00 WIB)" else "Shift Siang (13:00 WIB)",
                    status = if (patient.scheduleType == ScheduleType.NON_REGULER) ScheduleStatus.CALLED_BY_KARU else ScheduleStatus.ACTIVE,
                    idempotencyKey = schedId,
                    createdByUid = uid,
                    careTeamUids = patient.careTeamUids,
                    scheduledDateWib = todayWib
                )
                db.collection(COL_SCHEDULES).document(schedId).set(FirestoreMappers.scheduleCreateMap(sched)).await()
            }

            // Seed realistic initial fluid logs showing Green, Yellow, and Red zones
            val seedLogs = listOf(
                Triple(seedPatients[0], 450, FluidIntakeType.WATER),
                Triple(seedPatients[1], 780, FluidIntakeType.SOUP),
                Triple(seedPatients[2], 920, FluidIntakeType.TEA_COFFEE),
                Triple(seedPatients[3], 300, FluidIntakeType.WATER)
            )
            seedLogs.forEachIndexed { idx, (patient, ml, type) ->
                val logId = "fl_init_${idx}_${patient.patientUid}"
                val log = FluidLog(
                    logId = logId,
                    patientUid = patient.patientUid,
                    volumeMl = ml,
                    intakeType = type,
                    logDateWib = todayWib,
                    recordedAtWib = nowWib,
                    idempotencyKey = logId,
                    createdByUid = uid,
                    createdByRole = actorRole,
                    careTeamUids = patient.careTeamUids,
                    note = "Pencatatan asupan awal shift WIB"
                )
                db.collection(COL_FLUID_LOGS).document(logId).set(FirestoreMappers.fluidLogCreateMap(log)).await()
            }

            // Seed pending BBK validation & clinical order
            val bbkId = "bbk_init_01"
            val bbk = BbkValidation(
                validationId = bbkId,
                patientUid = seedPatients[0].patientUid,
                proposedBbkKg = 61.5,
                preHdWeightKg = 64.2,
                postHdWeightKg = 61.6,
                status = BbkValidationStatus.PENDING,
                recordedAtWib = nowWib,
                idempotencyKey = bbkId,
                createdByUid = uid,
                careTeamUids = seedPatients[0].careTeamUids,
                clinicalNote = "Evaluasi kering pasca ultrafiltrasi stabil tanpa kram"
            )
            db.collection(COL_BBK_VALIDATIONS).document(bbkId).set(FirestoreMappers.bbkValidationCreateMap(bbk)).await()

            val orderId = "ord_init_01"
            val order = ClinicalOrder(
                orderId = orderId,
                patientUid = seedPatients[1].patientUid,
                category = ClinicalOrderCategory.FLUID_TARGET,
                title = "Penyesuaian Target IDWG <= 4.5%",
                instruction = "Batasi asupan kuah tinggi natrium pada interval akhir pekan 4 hari; evaluasi edema tungkai pre-HD.",
                status = ClinicalOrderStatus.ACTIVE,
                recordedAtWib = nowWib,
                idempotencyKey = orderId,
                createdByUid = uid,
                createdByRole = UserRole.DOKTER,
                careTeamUids = seedPatients[1].careTeamUids,
                targetIdwgPercent = 0.045
            )
            db.collection(COL_CLINICAL_ORDERS).document(orderId).set(FirestoreMappers.clinicalOrderCreateMap(order)).await()

            writeImmutableAuditLog(
                actorUid = uid,
                actorRole = actorRole,
                action = "INITIALIZE_HD_UNIT_TOPOLOGY",
                targetCollection = COL_PATIENTS,
                targetDocId = "pt_floor1_tima_01",
                summary = "Inisialisasi data operasional 2 lantai (Tim A/B & Tim C/D) ke 7 koleksi kanonis SAGITA"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COL_PATIENTS)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Internal Offline-Aware Write Engine & Immutable Audit Trail
    // -------------------------------------------------------------------------

    private suspend fun enqueueOfflineAwareWrite(
        idempotencyKey: String,
        collectionName: String,
        documentId: String,
        operationType: OperationType,
        summaryLabel: String,
        payload: Map<String, Any>
    ) {
        val nowMs = System.currentTimeMillis()
        pendingWriteDao.upsert(
            PendingWriteEntity(
                idempotencyKey = idempotencyKey,
                collectionName = collectionName,
                documentId = documentId,
                operationType = operationType.value,
                summaryLabel = summaryLabel,
                status = "QUEUED",
                createdAtWib = WibTimeUtils.formatTimestampWib(nowMs),
                createdAtEpochMs = nowMs
            )
        )

        val task = db.collection(collectionName).document(documentId).set(payload)
        task.addOnSuccessListener {
            syncScope.launch { pendingWriteDao.markSynced(idempotencyKey) }
        }.addOnFailureListener { error ->
            handleFirestoreError(error, operationType, "$collectionName/$documentId")
            syncScope.launch {
                pendingWriteDao.markFailed(idempotencyKey, error.localizedMessage ?: "Sync error")
            }
        }

        // Wait briefly for server ACK when online; if offline, return cleanly while
        // Firestore PersistentCache + Room queue retain the idempotent write.
        withTimeoutOrNull(ONLINE_ACK_TIMEOUT_MS) {
            task.await()
        }
    }

    private suspend fun writeImmutableAuditLog(
        actorUid: String,
        actorRole: UserRole,
        action: String,
        targetCollection: String,
        targetDocId: String,
        summary: String
    ) {
        val key = WibTimeUtils.generateIdempotencyKey("aud")
        val audit = AuditLog(
            auditId = key,
            actorUid = actorUid,
            actorRole = actorRole,
            action = action.take(80),
            targetCollection = targetCollection,
            targetDocId = targetDocId.take(128),
            summary = summary.take(400),
            timestampWib = WibTimeUtils.formatTimestampWib(),
            idempotencyKey = key
        )
        try {
            db.collection(COL_AUDIT_LOGS)
                .document(key)
                .set(FirestoreMappers.auditLogCreateMap(audit))
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$COL_AUDIT_LOGS/$key")
        }
    }

    private fun logFlowErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
