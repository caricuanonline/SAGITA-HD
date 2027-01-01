package com.example.data.local

import com.example.auth.UatTestAccount
import com.example.auth.UatTestAccounts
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
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Shared local UAT clinical store for the 7 UAT test accounts.
 * Persists offline write telemetry into Room (pending_writes) while keeping
 * UAT simulations completely isolated from unauthenticated Cloud Firestore calls.
 * Mutations made by one UAT account (e.g. SAGITAHD-PASIEN logging +200 mL or
 * SAGITA-PA proposing BBK) immediately appear when signing into another UAT role
 * (e.g. SAGITA-PP, SAGITA-DOKTER, SAGITA-FARMASI, SAGITA-KARU, SAGITA-SA).
 */
class SagitaUatSessionStore(
    private val pendingWriteDao: PendingWriteDao? = null
) {
    data class Snapshot(
        val users: List<UserProfile>,
        val patients: List<PatientRecord>,
        val schedules: List<DialysisSchedule>,
        val fluidLogs: List<FluidLog>,
        val bbkValidations: List<BbkValidation>,
        val clinicalOrders: List<ClinicalOrder>,
        val auditLogs: List<AuditLog>
    )

    companion object {
        @Volatile
        private var sharedInstance: SagitaUatSessionStore? = null

        fun getShared(pendingWriteDao: PendingWriteDao? = null): SagitaUatSessionStore {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: SagitaUatSessionStore(pendingWriteDao).also { sharedInstance = it }
            }
        }

        internal fun createFreshForTest(pendingWriteDao: PendingWriteDao? = null): SagitaUatSessionStore {
            return SagitaUatSessionStore(pendingWriteDao)
        }
    }

    private val state = MutableStateFlow(buildInitialSeedSnapshot())

    fun observeUsersFor(account: UatTestAccount): Flow<List<UserProfile>> = state.map { snap ->
        when (account.profile.role) {
            UserRole.SUPER_ADMIN, UserRole.KARU -> snap.users
            else -> snap.users.filter { it.uid == account.profile.uid }
        }
    }

    fun observePatientsFor(account: UatTestAccount): Flow<List<PatientRecord>> = state.map { snap ->
        filterPatientsByRbac(snap.patients, account)
    }

    fun observeSchedulesFor(account: UatTestAccount): Flow<List<DialysisSchedule>> = state.map { snap ->
        val allowedIds = filterPatientsByRbac(snap.patients, account).map { it.patientUid }.toSet()
        snap.schedules.filter { it.patientUid in allowedIds }
    }

    fun observeFluidLogsFor(account: UatTestAccount): Flow<List<FluidLog>> = state.map { snap ->
        val allowedIds = filterPatientsByRbac(snap.patients, account).map { it.patientUid }.toSet()
        snap.fluidLogs.filter { it.patientUid in allowedIds }
    }

    fun observeBbkFor(account: UatTestAccount): Flow<List<BbkValidation>> = state.map { snap ->
        val allowedIds = filterPatientsByRbac(snap.patients, account).map { it.patientUid }.toSet()
        snap.bbkValidations.filter { it.patientUid in allowedIds }
    }

    fun observeOrdersFor(account: UatTestAccount): Flow<List<ClinicalOrder>> = state.map { snap ->
        val allowedIds = filterPatientsByRbac(snap.patients, account).map { it.patientUid }.toSet()
        snap.clinicalOrders.filter { it.patientUid in allowedIds }
    }

    fun observeAuditLogsFor(account: UatTestAccount): Flow<List<AuditLog>> = state.map { snap ->
        when (account.profile.role) {
            UserRole.SUPER_ADMIN, UserRole.KARU -> snap.auditLogs
            else -> snap.auditLogs.filter { it.actorUid == account.profile.uid }
        }
    }

    fun observePendingWriteCount(): Flow<Int> =
        pendingWriteDao?.observePendingCount() ?: MutableStateFlow(0)

    fun observeRecentOfflineQueue(): Flow<List<PendingWriteEntity>> =
        pendingWriteDao?.observeRecentWrites() ?: MutableStateFlow(emptyList())

    suspend fun logFluidIntake(
        account: UatTestAccount,
        patient: PatientRecord,
        volumeMl: Int,
        intakeType: FluidIntakeType,
        note: String?,
        effectiveRole: UserRole
    ): Result<Unit> {
        if (volumeMl !in 1..3000) return Result.failure(IllegalArgumentException("Volume harus 1 - 3000 mL"))
        val key = WibTimeUtils.generateIdempotencyKey("fl_uat")
        val nowWib = WibTimeUtils.formatTimestampWib()
        val entry = FluidLog(
            logId = key,
            patientUid = patient.patientUid,
            volumeMl = volumeMl,
            intakeType = intakeType,
            logDateWib = WibTimeUtils.currentDateKeyWib(),
            recordedAtWib = nowWib,
            idempotencyKey = key,
            createdByUid = account.profile.uid,
            createdByRole = effectiveRole,
            careTeamUids = patient.careTeamUids,
            note = note?.trim()?.take(240)?.takeIf { it.isNotBlank() },
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now(),
            hasPendingLocalWrite = false
        )
        recordLocalWrite(key, "fluid_logs", key, "create", "${patient.fullName} +${volumeMl} mL (${intakeType.labelId})")
        state.update { it.copy(fluidLogs = listOf(entry) + it.fluidLogs) }
        return Result.success(Unit)
    }

    suspend fun deleteFluidLog(account: UatTestAccount, log: FluidLog): Result<Unit> {
        val allowed = account.profile.role == UserRole.SUPER_ADMIN || log.createdByUid == account.profile.uid
        if (!allowed) return Result.failure(SecurityException("Hanya Super Admin atau pembuat log yang boleh menghapus."))
        state.update { current ->
            current.copy(
                fluidLogs = current.fluidLogs.filterNot { it.logId == log.logId },
                auditLogs = listOf(
                    buildAudit(account, "DELETE_FLUID_LOG", "fluid_logs", log.logId, "Menghapus log cairan ${log.volumeMl} mL pasien ${log.patientUid}")
                ) + current.auditLogs
            )
        }
        return Result.success(Unit)
    }

    suspend fun submitBbkValidation(
        account: UatTestAccount,
        patient: PatientRecord,
        proposedBbkKg: Double,
        preHdWeightKg: Double,
        postHdWeightKg: Double,
        clinicalNote: String?,
        autoValidate: Boolean
    ): Result<Unit> {
        val role = account.profile.role
        if (role == UserRole.PASIEN || role == UserRole.FARMASI) {
            return Result.failure(SecurityException("Peran ${role.labelId} tidak berwenang mengajukan BBK."))
        }
        if (proposedBbkKg !in 15.0..250.0 || preHdWeightKg !in 15.0..260.0 || postHdWeightKg !in 15.0..260.0) {
            return Result.failure(IllegalArgumentException("Rentang berat badan di luar batas klinis (15 - 250 kg)."))
        }
        val canValidate = role in listOf(UserRole.SUPER_ADMIN, UserRole.KARU, UserRole.PP, UserRole.DOKTER)
        val status = if (autoValidate && canValidate) BbkValidationStatus.VALIDATED else BbkValidationStatus.PENDING
        val key = WibTimeUtils.generateIdempotencyKey("bbk_uat")
        val item = BbkValidation(
            validationId = key,
            patientUid = patient.patientUid,
            proposedBbkKg = proposedBbkKg,
            preHdWeightKg = preHdWeightKg,
            postHdWeightKg = postHdWeightKg,
            status = status,
            recordedAtWib = WibTimeUtils.formatTimestampWib(),
            idempotencyKey = key,
            createdByUid = account.profile.uid,
            careTeamUids = patient.careTeamUids,
            validatedByUid = if (status == BbkValidationStatus.VALIDATED) account.profile.uid else null,
            validatedByRole = if (status == BbkValidationStatus.VALIDATED) role.name else null,
            clinicalNote = clinicalNote?.trim()?.take(300)?.takeIf { it.isNotBlank() },
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        recordLocalWrite(key, "bbk_validations", key, "create", "BBK ${patient.fullName}: $proposedBbkKg kg (${status.labelId})")
        state.update { current ->
            val updatedPatients = if (status == BbkValidationStatus.VALIDATED) {
                current.patients.map { if (it.patientUid == patient.patientUid) it.copy(bbkKg = proposedBbkKg) else it }
            } else current.patients
            current.copy(
                patients = updatedPatients,
                bbkValidations = listOf(item) + current.bbkValidations
            )
        }
        return Result.success(Unit)
    }

    suspend fun decideBbkValidation(
        account: UatTestAccount,
        validation: BbkValidation,
        approve: Boolean,
        note: String?
    ): Result<Unit> {
        val role = account.profile.role
        if (role !in listOf(UserRole.SUPER_ADMIN, UserRole.KARU, UserRole.PP, UserRole.DOKTER)) {
            return Result.failure(SecurityException("Hanya Super Admin, KARU, PP, atau Dokter yang berwenang memvalidasi BBK."))
        }
        if (validation.status != BbkValidationStatus.PENDING && role != UserRole.SUPER_ADMIN) {
            return Result.failure(IllegalStateException("BBK sudah berstatus final (${validation.status.labelId}) dan terkunci."))
        }
        val newStatus = if (approve) BbkValidationStatus.VALIDATED else BbkValidationStatus.REJECTED
        state.update { current ->
            val updatedBbk = current.bbkValidations.map {
                if (it.validationId == validation.validationId) {
                    it.copy(
                        status = newStatus,
                        validatedByUid = account.profile.uid,
                        validatedByRole = role.name,
                        clinicalNote = note?.trim()?.take(300)?.takeIf { s -> s.isNotBlank() } ?: it.clinicalNote,
                        updatedAt = Timestamp.now()
                    )
                } else it
            }
            val updatedPatients = if (approve) {
                current.patients.map {
                    if (it.patientUid == validation.patientUid) it.copy(bbkKg = validation.proposedBbkKg) else it
                }
            } else current.patients
            current.copy(
                patients = updatedPatients,
                bbkValidations = updatedBbk,
                auditLogs = listOf(
                    buildAudit(
                        account,
                        if (approve) "VALIDATE_BBK" else "REJECT_BBK",
                        "bbk_validations",
                        validation.validationId,
                        "${newStatus.labelId} BBK ${validation.proposedBbkKg} kg pasien ${validation.patientUid}"
                    )
                ) + current.auditLogs
            )
        }
        return Result.success(Unit)
    }

    suspend fun createClinicalOrder(
        account: UatTestAccount,
        patient: PatientRecord,
        category: ClinicalOrderCategory,
        title: String,
        instruction: String,
        targetIdwgPercent: Double?
    ): Result<Unit> {
        val role = account.profile.role
        if (role !in listOf(UserRole.SUPER_ADMIN, UserRole.DOKTER, UserRole.KARU, UserRole.PP)) {
            return Result.failure(SecurityException("Peran ${role.labelId} tidak berwenang menerbitkan clinical order."))
        }
        val cleanTitle = title.trim().take(120)
        val cleanInst = instruction.trim().take(600)
        if (cleanTitle.length < 2 || cleanInst.length < 2) {
            return Result.failure(IllegalArgumentException("Judul dan detail instruksi minimal 2 karakter."))
        }
        val safeIdwg = targetIdwgPercent?.coerceIn(0.01, 0.10)
        val key = WibTimeUtils.generateIdempotencyKey("ord_uat")
        val order = ClinicalOrder(
            orderId = key,
            patientUid = patient.patientUid,
            category = category,
            title = cleanTitle,
            instruction = cleanInst,
            status = ClinicalOrderStatus.ACTIVE,
            recordedAtWib = WibTimeUtils.formatTimestampWib(),
            idempotencyKey = key,
            createdByUid = account.profile.uid,
            createdByRole = role,
            careTeamUids = patient.careTeamUids,
            targetIdwgPercent = safeIdwg,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        recordLocalWrite(key, "clinical_orders", key, "create", "Order ${category.labelId}: $cleanTitle")
        state.update { current ->
            val updatedPatients = if (safeIdwg != null && category == ClinicalOrderCategory.FLUID_TARGET) {
                current.patients.map { if (it.patientUid == patient.patientUid) it.copy(idwgMaxPercent = safeIdwg) else it }
            } else current.patients
            current.copy(
                patients = updatedPatients,
                clinicalOrders = listOf(order) + current.clinicalOrders
            )
        }
        return Result.success(Unit)
    }

    suspend fun verifyClinicalOrderPharmacy(
        account: UatTestAccount,
        order: ClinicalOrder,
        pharmacyNote: String
    ): Result<Unit> {
        val role = account.profile.role
        if (role !in listOf(UserRole.SUPER_ADMIN, UserRole.FARMASI, UserRole.DOKTER, UserRole.KARU)) {
            return Result.failure(SecurityException("Hanya Farmasi Klinis, Dokter, KARU, atau Super Admin yang berwenang memverifikasi order."))
        }
        state.update { current ->
            current.copy(
                clinicalOrders = current.clinicalOrders.map {
                    if (it.orderId == order.orderId) {
                        it.copy(
                            status = ClinicalOrderStatus.PHARMACY_VERIFIED,
                            pharmacyVerifiedByUid = account.profile.uid,
                            pharmacyNote = pharmacyNote.trim().ifBlank { "Diverifikasi Farmasi Klinis" }.take(300),
                            updatedAt = Timestamp.now()
                        )
                    } else it
                },
                auditLogs = listOf(
                    buildAudit(account, "PHARMACY_VERIFY_ORDER", "clinical_orders", order.orderId, "Verifikasi farmasi untuk ${order.title}")
                ) + current.auditLogs
            )
        }
        return Result.success(Unit)
    }

    suspend fun createPatient(
        account: UatTestAccount,
        fullName: String,
        mrn: String,
        floor: FloorCode,
        team: TeamCode,
        scheduleType: ScheduleType,
        dayPair: ScheduleDayPair,
        bbkKg: Double,
        residualUrineMl: Int
    ): Result<Unit> {
        if (account.profile.role !in listOf(UserRole.SUPER_ADMIN, UserRole.KARU)) {
            return Result.failure(SecurityException("Hanya Super Admin atau KARU yang dapat menambah pasien."))
        }
        val safeFloor = if (floor == FloorCode.ALL) FloorCode.FLOOR_1 else floor
        val safeTeam = if (team.floor != safeFloor) TeamCode.teamsForFloor(safeFloor).first() else team
        val key = WibTimeUtils.generateIdempotencyKey("pt_uat")
        val patient = PatientRecord(
            patientUid = key,
            mrn = mrn.trim().take(40),
            fullName = fullName.trim().take(120),
            floor = safeFloor,
            team = safeTeam,
            scheduleType = scheduleType,
            dayPair = dayPair,
            bbkKg = bbkKg.coerceIn(15.0, 250.0),
            idwgMaxPercent = 0.05,
            residualUrineMl = residualUrineMl.coerceIn(0, 5000),
            ownerUid = account.profile.uid,
            careTeamUids = defaultCareTeamFor(safeFloor, safeTeam, key),
            active = true,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        val schedKey = WibTimeUtils.generateIdempotencyKey("sch_uat")
        val schedule = DialysisSchedule(
            scheduleId = schedKey,
            patientUid = key,
            scheduleType = scheduleType,
            dayPair = dayPair,
            floor = safeFloor,
            team = safeTeam,
            shiftLabel = if (scheduleType == ScheduleType.NON_REGULER) "Panggilan KARU" else "Shift Pagi (07:00 WIB)",
            status = if (scheduleType == ScheduleType.NON_REGULER) ScheduleStatus.CALLED_BY_KARU else ScheduleStatus.ACTIVE,
            idempotencyKey = schedKey,
            createdByUid = account.profile.uid,
            careTeamUids = patient.careTeamUids,
            scheduledDateWib = WibTimeUtils.currentDateKeyWib(),
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        recordLocalWrite(key, "patients", key, "create", "Pasien baru: ${patient.fullName} (${safeFloor.shortCode} ${safeTeam.labelId})")
        state.update { current ->
            current.copy(
                patients = current.patients + patient,
                schedules = listOf(schedule) + current.schedules,
                auditLogs = listOf(
                    buildAudit(account, "CREATE_PATIENT", "patients", key, "Menambahkan pasien ${patient.fullName} (${patient.mrn})")
                ) + current.auditLogs
            )
        }
        return Result.success(Unit)
    }

    suspend fun deletePatient(account: UatTestAccount, patient: PatientRecord): Result<Unit> {
        if (account.profile.role != UserRole.SUPER_ADMIN) {
            return Result.failure(SecurityException("Hanya Super Admin yang dapat menghapus pasien."))
        }
        state.update { current ->
            current.copy(
                patients = current.patients.filterNot { it.patientUid == patient.patientUid },
                auditLogs = listOf(
                    buildAudit(account, "DELETE_PATIENT", "patients", patient.patientUid, "Menghapus pasien ${patient.fullName} (${patient.mrn})")
                ) + current.auditLogs
            )
        }
        return Result.success(Unit)
    }

    suspend fun createStaffAccount(
        account: UatTestAccount,
        displayName: String,
        email: String,
        role: UserRole,
        floor: FloorCode,
        team: TeamCode,
        nipOrMrn: String,
        legacyPjFlag: Boolean
    ): Result<Unit> {
        if (account.profile.role != UserRole.SUPER_ADMIN) {
            return Result.failure(SecurityException("Hanya Super Admin yang dapat membuat akun petugas."))
        }
        val key = WibTimeUtils.generateIdempotencyKey("usr_uat")
        val newUser = UserProfile(
            uid = key,
            email = email.trim().take(160),
            displayName = displayName.trim().take(120),
            role = role,
            floor = floor,
            team = team,
            active = true,
            managerUids = listOf(account.profile.uid),
            legacyPjFlag = legacyPjFlag,
            nipOrMrn = nipOrMrn.trim().take(64).ifBlank { null },
            createdByUid = account.profile.uid,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        recordLocalWrite(key, "users", key, "create", "Akun baru: ${newUser.displayName} (${role.labelId})")
        state.update { current ->
            current.copy(
                users = current.users + newUser,
                auditLogs = listOf(
                    buildAudit(account, "CREATE_USER_ACCOUNT", "users", key, "Membuat akun ${newUser.displayName} peran ${role.name}")
                ) + current.auditLogs
            )
        }
        return Result.success(Unit)
    }

    suspend fun deleteUserAccount(account: UatTestAccount, target: UserProfile): Result<Unit> {
        if (account.profile.role != UserRole.SUPER_ADMIN) {
            return Result.failure(SecurityException("Hanya Super Admin yang dapat menghapus akun."))
        }
        if (target.uid == account.profile.uid) {
            return Result.failure(IllegalArgumentException("Tidak dapat menghapus akun aktif."))
        }
        state.update { current ->
            current.copy(
                users = current.users.filterNot { it.uid == target.uid },
                auditLogs = listOf(
                    buildAudit(account, "DELETE_USER_ACCOUNT", "users", target.uid, "Menghapus akun ${target.displayName} (${target.role.name})")
                ) + current.auditLogs
            )
        }
        return Result.success(Unit)
    }

    suspend fun createKaruNonRegulerCall(
        account: UatTestAccount,
        patient: PatientRecord,
        note: String
    ): Result<Unit> {
        if (account.profile.role !in listOf(UserRole.SUPER_ADMIN, UserRole.KARU)) {
            return Result.failure(SecurityException("Panggilan HD Non-Reguler khusus KARU atau Super Admin."))
        }
        val key = WibTimeUtils.generateIdempotencyKey("karucall_uat")
        val sched = DialysisSchedule(
            scheduleId = key,
            patientUid = patient.patientUid,
            scheduleType = ScheduleType.NON_REGULER,
            dayPair = ScheduleDayPair.ON_CALL,
            floor = patient.floor,
            team = patient.team,
            shiftLabel = "Panggilan Cito KARU",
            status = ScheduleStatus.CALLED_BY_KARU,
            idempotencyKey = key,
            createdByUid = account.profile.uid,
            careTeamUids = patient.careTeamUids,
            karuCallNote = note.trim().ifBlank { "Panggilan HD Non-Reguler oleh KARU" }.take(300),
            scheduledDateWib = WibTimeUtils.currentDateKeyWib(),
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        recordLocalWrite(key, "schedules", key, "create", "Panggilan KARU: ${patient.fullName}")
        state.update { current ->
            current.copy(
                schedules = listOf(sched) + current.schedules,
                auditLogs = listOf(
                    buildAudit(account, "KARU_NON_REGULER_CALL", "schedules", key, "Jadwal Non-Reguler panggilan KARU untuk ${patient.fullName}")
                ) + current.auditLogs
            )
        }
        return Result.success(Unit)
    }

    private suspend fun recordLocalWrite(
        key: String,
        collection: String,
        docId: String,
        op: String,
        summary: String
    ) {
        val dao = pendingWriteDao ?: return
        val nowMs = System.currentTimeMillis()
        dao.upsert(
            PendingWriteEntity(
                idempotencyKey = key,
                collectionName = collection,
                documentId = docId,
                operationType = op,
                summaryLabel = summary,
                status = "SYNCED",
                createdAtWib = WibTimeUtils.formatTimestampWib(nowMs),
                createdAtEpochMs = nowMs
            )
        )
    }

    private fun filterPatientsByRbac(
        patients: List<PatientRecord>,
        account: UatTestAccount
    ): List<PatientRecord> {
        return when (account.profile.role) {
            UserRole.SUPER_ADMIN, UserRole.KARU, UserRole.DOKTER, UserRole.FARMASI -> patients
            UserRole.PP -> patients.filter { it.floor == account.profile.floor }
            UserRole.PA -> patients.filter { it.floor == account.profile.floor && it.team == account.profile.team }
            UserRole.PASIEN -> patients.filter {
                it.patientUid == account.linkedPatientUid || it.linkedUserUid == account.profile.uid
            }
        }
    }

    private fun buildAudit(
        account: UatTestAccount,
        action: String,
        collection: String,
        docId: String,
        summary: String
    ): AuditLog {
        val key = WibTimeUtils.generateIdempotencyKey("aud_uat")
        return AuditLog(
            auditId = key,
            actorUid = account.profile.uid,
            actorRole = account.profile.role,
            action = action,
            targetCollection = collection,
            targetDocId = docId,
            summary = summary,
            timestampWib = WibTimeUtils.formatTimestampWib(),
            idempotencyKey = key,
            createdAt = Timestamp.now()
        )
    }

    private fun defaultCareTeamFor(floor: FloorCode, team: TeamCode, patientUid: String): List<String> {
        val base = mutableListOf("uat_sa_01", "uat_karu_01", "uat_dokter_01", "uat_farmasi_01", patientUid)
        if (floor == FloorCode.FLOOR_1) base.add("uat_pp_f1_01")
        if (team == TeamCode.TIM_A) base.add("uat_pa_tima_01")
        return base.distinct()
    }

    private fun buildInitialSeedSnapshot(): Snapshot {
        val todayWib = WibTimeUtils.currentDateKeyWib()
        val nowWib = WibTimeUtils.formatTimestampWib()
        val nowTs = Timestamp.now()

        val patients = listOf(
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
                ownerUid = "uat_sa_01",
                careTeamUids = defaultCareTeamFor(FloorCode.FLOOR_1, TeamCode.TIM_A, "pt_floor1_tima_01") + "uat_pasien_01",
                linkedUserUid = "uat_pasien_01",
                primaryPpUid = "uat_pp_f1_01",
                createdAt = nowTs,
                updatedAt = nowTs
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
                ownerUid = "uat_sa_01",
                careTeamUids = defaultCareTeamFor(FloorCode.FLOOR_1, TeamCode.TIM_B, "pt_floor1_timb_02"),
                primaryPpUid = "uat_pp_f1_01",
                createdAt = nowTs,
                updatedAt = nowTs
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
                ownerUid = "uat_sa_01",
                careTeamUids = defaultCareTeamFor(FloorCode.FLOOR_2, TeamCode.TIM_C, "pt_floor2_timc_03"),
                createdAt = nowTs,
                updatedAt = nowTs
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
                ownerUid = "uat_sa_01",
                careTeamUids = defaultCareTeamFor(FloorCode.FLOOR_2, TeamCode.TIM_D, "pt_floor2_timd_04"),
                createdAt = nowTs,
                updatedAt = nowTs
            )
        )

        val schedules = patients.map { pt ->
            DialysisSchedule(
                scheduleId = "sch_uat_${pt.patientUid}",
                patientUid = pt.patientUid,
                scheduleType = pt.scheduleType,
                dayPair = pt.dayPair,
                floor = pt.floor,
                team = pt.team,
                shiftLabel = if (pt.floor == FloorCode.FLOOR_1) "Shift Pagi (07:00 WIB)" else "Shift Siang (13:00 WIB)",
                status = if (pt.scheduleType == ScheduleType.NON_REGULER) ScheduleStatus.CALLED_BY_KARU else ScheduleStatus.ACTIVE,
                idempotencyKey = "sch_uat_${pt.patientUid}",
                createdByUid = "uat_karu_01",
                careTeamUids = pt.careTeamUids,
                karuCallNote = if (pt.scheduleType == ScheduleType.NON_REGULER) "Panggilan cito pemantauan overload" else null,
                scheduledDateWib = todayWib,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }

        val fluidLogs = listOf(
            FluidLog(
                logId = "fl_uat_init_01",
                patientUid = "pt_floor1_tima_01",
                volumeMl = 450,
                intakeType = FluidIntakeType.WATER,
                logDateWib = todayWib,
                recordedAtWib = nowWib,
                idempotencyKey = "fl_uat_init_01",
                createdByUid = "uat_pasien_01",
                createdByRole = UserRole.PASIEN,
                careTeamUids = patients[0].careTeamUids,
                note = "Minum pagi + obat rutin",
                createdAt = nowTs,
                updatedAt = nowTs
            ),
            FluidLog(
                logId = "fl_uat_init_02",
                patientUid = "pt_floor1_timb_02",
                volumeMl = 790,
                intakeType = FluidIntakeType.SOUP,
                logDateWib = todayWib,
                recordedAtWib = nowWib,
                idempotencyKey = "fl_uat_init_02",
                createdByUid = "uat_pp_f1_01",
                createdByRole = UserRole.PP,
                careTeamUids = patients[1].careTeamUids,
                note = "Asupan mendekati ambang kuning (80%-100%)",
                createdAt = nowTs,
                updatedAt = nowTs
            ),
            FluidLog(
                logId = "fl_uat_init_03",
                patientUid = "pt_floor2_timc_03",
                volumeMl = 930,
                intakeType = FluidIntakeType.TEA_COFFEE,
                logDateWib = todayWib,
                recordedAtWib = nowWib,
                idempotencyKey = "fl_uat_init_03",
                createdByUid = "uat_karu_01",
                createdByRole = UserRole.KARU,
                careTeamUids = patients[2].careTeamUids,
                note = "Zona merah (>100%) — edukasi pembatasan cairan",
                createdAt = nowTs,
                updatedAt = nowTs
            ),
            FluidLog(
                logId = "fl_uat_init_04",
                patientUid = "pt_floor2_timd_04",
                volumeMl = 300,
                intakeType = FluidIntakeType.WATER,
                logDateWib = todayWib,
                recordedAtWib = nowWib,
                idempotencyKey = "fl_uat_init_04",
                createdByUid = "uat_karu_01",
                createdByRole = UserRole.KARU,
                careTeamUids = patients[3].careTeamUids,
                note = "Pemantauan pasien Non-Reguler panggilan KARU",
                createdAt = nowTs,
                updatedAt = nowTs
            )
        )

        val bbkValidations = listOf(
            BbkValidation(
                validationId = "bbk_uat_init_01",
                patientUid = "pt_floor1_tima_01",
                proposedBbkKg = 61.5,
                preHdWeightKg = 64.2,
                postHdWeightKg = 61.6,
                status = BbkValidationStatus.PENDING,
                recordedAtWib = nowWib,
                idempotencyKey = "bbk_uat_init_01",
                createdByUid = "uat_pa_tima_01",
                careTeamUids = patients[0].careTeamUids,
                clinicalNote = "Usulan PA Tim A — ultrafiltrasi stabil tanpa kram, mohon validasi PP/Dokter",
                createdAt = nowTs,
                updatedAt = nowTs
            )
        )

        val orders = listOf(
            ClinicalOrder(
                orderId = "ord_uat_init_01",
                patientUid = "pt_floor1_tima_01",
                category = ClinicalOrderCategory.FLUID_TARGET,
                title = "Target IDWG <= 5% & Batasi Kuah Tinggi Natrium",
                instruction = "Pertahankan asupan cairan di zona hijau (<80%). Hindari makanan bersantan dan kuah asin pada interval akhir pekan 4 hari.",
                status = ClinicalOrderStatus.ACTIVE,
                recordedAtWib = nowWib,
                idempotencyKey = "ord_uat_init_01",
                createdByUid = "uat_dokter_01",
                createdByRole = UserRole.DOKTER,
                careTeamUids = patients[0].careTeamUids,
                targetIdwgPercent = 0.05,
                createdAt = nowTs,
                updatedAt = nowTs
            ),
            ClinicalOrder(
                orderId = "ord_uat_init_02",
                patientUid = "pt_floor1_timb_02",
                category = ClinicalOrderCategory.MEDICATION,
                title = "Penyesuaian Antihipertensi Pre-HD",
                instruction = "Tunda Amlodipine 10 mg pada pagi hari jadwal HD Selasa & Jumat; lanjutkan setelah sesi HD selesai.",
                status = ClinicalOrderStatus.ACTIVE,
                recordedAtWib = nowWib,
                idempotencyKey = "ord_uat_init_02",
                createdByUid = "uat_dokter_01",
                createdByRole = UserRole.DOKTER,
                careTeamUids = patients[1].careTeamUids,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        )

        val audits = listOf(
            AuditLog(
                auditId = "aud_uat_init_01",
                actorUid = "uat_sa_01",
                actorRole = UserRole.SUPER_ADMIN,
                action = "INIT_UAT_SANDBOX_7_ROLES",
                targetCollection = "users",
                targetDocId = "uat_sa_01",
                summary = "Inisialisasi 7 akun uji UAT SAGITA V3.1 (Pasien, SA, KARU, PP, PA, Dokter, Farmasi) terisolasi dari produksi",
                timestampWib = nowWib,
                idempotencyKey = "aud_uat_init_01",
                createdAt = nowTs
            )
        )

        return Snapshot(
            users = UatTestAccounts.all.map { it.profile },
            patients = patients,
            schedules = schedules,
            fluidLogs = fluidLogs,
            bbkValidations = bbkValidations,
            clinicalOrders = orders,
            auditLogs = audits
        )
    }
}
