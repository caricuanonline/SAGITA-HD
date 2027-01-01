package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.UatTestAccount
import com.example.data.local.PendingWriteEntity
import com.example.data.local.SagitaUatSessionStore
import com.example.data.remote.SagitaRepository
import com.example.domain.calculator.FluidLimitCalculator
import com.example.domain.calculator.FluidLimitEvaluation
import com.example.domain.calculator.WibTimeUtils
import com.example.domain.model.AuditLog
import com.example.domain.model.BbkValidation
import com.example.domain.model.ClinicalOrder
import com.example.domain.model.ClinicalOrderCategory
import com.example.domain.model.DialysisSchedule
import com.example.domain.model.FloorCode
import com.example.domain.model.FluidIntakeType
import com.example.domain.model.FluidLog
import com.example.domain.model.PatientRecord
import com.example.domain.model.ScheduleDayPair
import com.example.domain.model.ScheduleType
import com.example.domain.model.TeamCode
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SagitaUiState(
    val isBootstrapping: Boolean = true,
    val isUatSandbox: Boolean = false,
    val uatUsername: String? = null,
    val currentUserProfile: UserProfile? = null,
    val previewRoleOverride: UserRole? = null,
    val users: List<UserProfile> = emptyList(),
    val patients: List<PatientRecord> = emptyList(),
    val schedules: List<DialysisSchedule> = emptyList(),
    val fluidLogs: List<FluidLog> = emptyList(),
    val bbkValidations: List<BbkValidation> = emptyList(),
    val clinicalOrders: List<ClinicalOrder> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val pendingWriteCount: Int = 0,
    val offlineQueue: List<PendingWriteEntity> = emptyList(),
    val selectedPatientUid: String? = null,
    val floorFilter: FloorCode = FloorCode.ALL,
    val teamFilter: TeamCode = TeamCode.NONE,
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
) {
    val actualRole: UserRole
        get() = currentUserProfile?.role ?: UserRole.PASIEN

    val effectiveRole: UserRole
        get() = if (actualRole == UserRole.SUPER_ADMIN && previewRoleOverride != null) {
            previewRoleOverride
        } else {
            actualRole
        }

    val todayDateWib: String
        get() = WibTimeUtils.currentDateKeyWib()

    val visiblePatients: List<PatientRecord>
        get() = patients.filter { patient ->
            val floorMatch = floorFilter == FloorCode.ALL || patient.floor == floorFilter
            val teamMatch = teamFilter == TeamCode.NONE || patient.team == teamFilter
            floorMatch && teamMatch
        }

    val activePatient: PatientRecord?
        get() = visiblePatients.firstOrNull { it.patientUid == selectedPatientUid }
            ?: patients.firstOrNull { it.patientUid == selectedPatientUid }
            ?: visiblePatients.firstOrNull()
            ?: patients.firstOrNull()

    fun todayConsumedMlFor(patientUid: String): Int {
        val today = todayDateWib
        return fluidLogs
            .filter { it.patientUid == patientUid && it.logDateWib == today }
            .sumOf { it.volumeMl }
    }

    fun evaluationFor(patient: PatientRecord): FluidLimitEvaluation {
        return FluidLimitCalculator.evaluatePatient(
            patient = patient,
            consumedTodayMl = todayConsumedMlFor(patient.patientUid)
        )
    }
}

private data class LocalControls(
    val isBootstrapping: Boolean = true,
    val previewRoleOverride: UserRole? = null,
    val selectedPatientUid: String? = null,
    val floorFilter: FloorCode = FloorCode.ALL,
    val teamFilter: TeamCode = TeamCode.NONE,
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

class SagitaViewModel(
    private val repository: SagitaRepository?,
    private val currentUserId: String,
    private val uatAccount: UatTestAccount? = null,
    private val uatStore: SagitaUatSessionStore? = null
) : ViewModel() {

    private val isUatMode: Boolean = uatAccount != null && uatStore != null

    private val localControls = MutableStateFlow(
        LocalControls(
            isBootstrapping = !isUatMode,
            selectedPatientUid = uatAccount?.linkedPatientUid
        )
    )

    private fun <T> Flow<T>.safeStream(defaultValue: T, streamName: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Stream error on $streamName", rootError)
            localControls.update {
                it.copy(errorMessage = "Sinkronisasi $streamName terganggu: ${rootError.localizedMessage ?: "cek koneksi/izin"}")
            }
            emit(defaultValue)
        }

    private val profileFlow: Flow<UserProfile?> = if (isUatMode) {
        flowOf(uatAccount!!.profile)
    } else {
        repository!!.observeCurrentUserProfile(currentUserId)
            .safeStream(null, "users/$currentUserId")
    }

    private val usersFlow: Flow<List<UserProfile>> = if (isUatMode) {
        uatStore!!.observeUsersFor(uatAccount!!)
    } else {
        repository!!.observeUsers(currentUserId)
            .safeStream(emptyList(), "users")
    }

    private val patientsFlow: Flow<List<PatientRecord>> = if (isUatMode) {
        uatStore!!.observePatientsFor(uatAccount!!)
    } else {
        repository!!.observePatients(currentUserId)
            .safeStream(emptyList(), "patients")
    }

    private val schedulesFlow: Flow<List<DialysisSchedule>> = if (isUatMode) {
        uatStore!!.observeSchedulesFor(uatAccount!!)
    } else {
        repository!!.observeSchedules(currentUserId)
            .safeStream(emptyList(), "schedules")
    }

    private val fluidLogsFlow: Flow<List<FluidLog>> = if (isUatMode) {
        uatStore!!.observeFluidLogsFor(uatAccount!!)
    } else {
        repository!!.observeFluidLogs(currentUserId)
            .safeStream(emptyList(), "fluid_logs")
    }

    private val bbkFlow: Flow<List<BbkValidation>> = if (isUatMode) {
        uatStore!!.observeBbkFor(uatAccount!!)
    } else {
        repository!!.observeBbkValidations(currentUserId)
            .safeStream(emptyList(), "bbk_validations")
    }

    private val ordersFlow: Flow<List<ClinicalOrder>> = if (isUatMode) {
        uatStore!!.observeOrdersFor(uatAccount!!)
    } else {
        repository!!.observeClinicalOrders(currentUserId)
            .safeStream(emptyList(), "clinical_orders")
    }

    private val auditFlow: Flow<List<AuditLog>> = if (isUatMode) {
        uatStore!!.observeAuditLogsFor(uatAccount!!)
    } else {
        repository!!.observeAuditLogs(currentUserId)
            .safeStream(emptyList(), "audit_logs")
    }

    private val pendingCountFlow: Flow<Int> = if (isUatMode) {
        uatStore!!.observePendingWriteCount()
    } else {
        repository!!.observePendingWriteCount()
            .safeStream(0, "pending_writes_count")
    }

    private val queueFlow: Flow<List<PendingWriteEntity>> = if (isUatMode) {
        uatStore!!.observeRecentOfflineQueue()
    } else {
        repository!!.observeRecentOfflineQueue()
            .safeStream(emptyList(), "pending_writes")
    }

    private val coreClinicalFlow = combine(
        profileFlow,
        usersFlow,
        patientsFlow,
        schedulesFlow,
        fluidLogsFlow
    ) { profile, users, patients, schedules, logs ->
        CoreBundle(profile, users, patients, schedules, logs)
    }

    private val secondaryClinicalFlow = combine(
        bbkFlow,
        ordersFlow,
        auditFlow,
        pendingCountFlow,
        queueFlow
    ) { bbk, orders, audits, pendingCount, queue ->
        SecondaryBundle(bbk, orders, audits, pendingCount, queue)
    }

    val uiState: StateFlow<SagitaUiState> = combine(
        coreClinicalFlow,
        secondaryClinicalFlow,
        localControls
    ) { core, secondary, controls ->
        SagitaUiState(
            isBootstrapping = controls.isBootstrapping && core.profile == null,
            isUatSandbox = isUatMode,
            uatUsername = uatAccount?.username,
            currentUserProfile = core.profile,
            previewRoleOverride = controls.previewRoleOverride,
            users = core.users,
            patients = core.patients,
            schedules = core.schedules,
            fluidLogs = core.fluidLogs,
            bbkValidations = secondary.bbkValidations,
            clinicalOrders = secondary.clinicalOrders,
            auditLogs = secondary.auditLogs,
            pendingWriteCount = secondary.pendingWriteCount,
            offlineQueue = secondary.offlineQueue,
            selectedPatientUid = controls.selectedPatientUid,
            floorFilter = controls.floorFilter,
            teamFilter = controls.teamFilter,
            isBusy = controls.isBusy,
            feedbackMessage = controls.feedbackMessage,
            errorMessage = controls.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = SagitaUiState(
            isBootstrapping = !isUatMode,
            isUatSandbox = isUatMode,
            uatUsername = uatAccount?.username,
            currentUserProfile = uatAccount?.profile
        )
    )

    init {
        if (!isUatMode) {
            bootstrapProfile()
        }
    }

    private fun bootstrapProfile() {
        val repo = repository ?: return
        viewModelScope.launch {
            localControls.update { it.copy(isBootstrapping = true) }
            val result = repo.ensureCurrentUserProfile()
            localControls.update { state ->
                state.copy(
                    isBootstrapping = false,
                    errorMessage = result.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun selectPatient(patientUid: String) {
        localControls.update { it.copy(selectedPatientUid = patientUid) }
    }

    fun setFloorFilter(floor: FloorCode) {
        localControls.update { current ->
            val resetTeam = if (floor != FloorCode.ALL && current.teamFilter != TeamCode.NONE && current.teamFilter.floor != floor) {
                TeamCode.NONE
            } else {
                current.teamFilter
            }
            current.copy(floorFilter = floor, teamFilter = resetTeam)
        }
    }

    fun setTeamFilter(team: TeamCode) {
        localControls.update { current ->
            val matchingFloor = if (team != TeamCode.NONE) team.floor else current.floorFilter
            current.copy(floorFilter = matchingFloor, teamFilter = team)
        }
    }

    fun setPreviewRole(role: UserRole?) {
        if (uiState.value.actualRole != UserRole.SUPER_ADMIN) return
        localControls.update { it.copy(previewRoleOverride = role) }
    }

    fun clearMessages() {
        localControls.update { it.copy(feedbackMessage = null, errorMessage = null) }
    }

    fun logFluidIntake(
        patient: PatientRecord,
        volumeMl: Int,
        intakeType: FluidIntakeType,
        note: String?
    ) {
        runMutation("Asupan +${volumeMl} mL tercatat (WIB)") {
            if (isUatMode) {
                uatStore!!.logFluidIntake(uatAccount!!, patient, volumeMl, intakeType, note, uiState.value.effectiveRole)
            } else {
                repository!!.logFluidIntake(patient, volumeMl, intakeType, note, uiState.value.effectiveRole)
            }
        }
    }

    fun deleteFluidLog(log: FluidLog) {
        runMutation("Log cairan dihapus & dicatat di audit_logs") {
            if (isUatMode) {
                uatStore!!.deleteFluidLog(uatAccount!!, log)
            } else {
                repository!!.deleteFluidLog(log, uiState.value.actualRole)
            }
        }
    }

    fun submitBbkValidation(
        patient: PatientRecord,
        proposedBbkKg: Double,
        preHdWeightKg: Double,
        postHdWeightKg: Double,
        clinicalNote: String?,
        autoValidate: Boolean
    ) {
        runMutation("Pengukuran BBK $proposedBbkKg kg dikirim") {
            if (isUatMode) {
                uatStore!!.submitBbkValidation(
                    uatAccount!!, patient, proposedBbkKg, preHdWeightKg, postHdWeightKg, clinicalNote, autoValidate
                )
            } else {
                repository!!.submitBbkValidation(
                    patient, proposedBbkKg, preHdWeightKg, postHdWeightKg, clinicalNote, uiState.value.actualRole, autoValidate
                )
            }
        }
    }

    fun decideBbkValidation(validation: BbkValidation, approve: Boolean, note: String?) {
        runMutation(if (approve) "BBK tervalidasi & aktif pada pasien" else "Pengajuan BBK ditolak") {
            if (isUatMode) {
                uatStore!!.decideBbkValidation(uatAccount!!, validation, approve, note)
            } else {
                repository!!.decideBbkValidation(validation, approve, note, uiState.value.actualRole)
            }
        }
    }

    fun createClinicalOrder(
        patient: PatientRecord,
        category: ClinicalOrderCategory,
        title: String,
        instruction: String,
        targetIdwgPercent: Double?
    ) {
        runMutation("Instruksi klinis tersimpan real-time") {
            if (isUatMode) {
                uatStore!!.createClinicalOrder(uatAccount!!, patient, category, title, instruction, targetIdwgPercent)
            } else {
                repository!!.createClinicalOrder(patient, category, title, instruction, targetIdwgPercent, uiState.value.actualRole)
            }
        }
    }

    fun verifyClinicalOrderPharmacy(order: ClinicalOrder, pharmacyNote: String) {
        runMutation("Order terverifikasi oleh Farmasi Klinis") {
            if (isUatMode) {
                uatStore!!.verifyClinicalOrderPharmacy(uatAccount!!, order, pharmacyNote)
            } else {
                repository!!.verifyClinicalOrderPharmacy(order, pharmacyNote, uiState.value.actualRole)
            }
        }
    }

    fun createPatient(
        fullName: String,
        mrn: String,
        floor: FloorCode,
        team: TeamCode,
        scheduleType: ScheduleType,
        dayPair: ScheduleDayPair,
        bbkKg: Double,
        residualUrineMl: Int
    ) {
        runMutation("Pasien baru $fullName ditambahkan") {
            if (isUatMode) {
                uatStore!!.createPatient(uatAccount!!, fullName, mrn, floor, team, scheduleType, dayPair, bbkKg, residualUrineMl)
            } else {
                repository!!.createPatient(fullName, mrn, floor, team, scheduleType, dayPair, bbkKg, residualUrineMl, uiState.value.actualRole)
            }
        }
    }

    fun deletePatient(patient: PatientRecord) {
        runMutation("Pasien ${patient.fullName} dihapus & tercatat di audit_logs") {
            if (isUatMode) {
                uatStore!!.deletePatient(uatAccount!!, patient)
            } else {
                repository!!.deletePatient(patient, uiState.value.actualRole)
            }
        }
    }

    fun createStaffAccount(
        displayName: String,
        email: String,
        role: UserRole,
        floor: FloorCode,
        team: TeamCode,
        nipOrMrn: String,
        legacyPjFlag: Boolean
    ) {
        runMutation("Akun $displayName (${role.labelId}) dibuat") {
            if (isUatMode) {
                uatStore!!.createStaffAccount(uatAccount!!, displayName, email, role, floor, team, nipOrMrn, legacyPjFlag)
            } else {
                repository!!.createStaffAccount(displayName, email, role, floor, team, nipOrMrn, legacyPjFlag, uiState.value.actualRole)
            }
        }
    }

    fun deleteUserAccount(target: UserProfile) {
        runMutation("Akun ${target.displayName} dihapus & dicatat di audit_logs") {
            if (isUatMode) {
                uatStore!!.deleteUserAccount(uatAccount!!, target)
            } else {
                repository!!.deleteUserAccount(target, uiState.value.actualRole)
            }
        }
    }

    fun createKaruNonRegulerCall(patient: PatientRecord, note: String) {
        runMutation("Panggilan Non-Reguler KARU untuk ${patient.fullName} aktif") {
            if (isUatMode) {
                uatStore!!.createKaruNonRegulerCall(uatAccount!!, patient, note)
            } else {
                repository!!.createKaruNonRegulerCall(patient, note, uiState.value.actualRole)
            }
        }
    }

    fun seedInitialUnitData() {
        if (isUatMode) return
        runMutation("Data awal Unit HD 2 Lantai berhasil diinisialisasi ke Firestore") {
            repository!!.seedInitialUnitData(uiState.value.actualRole)
        }
    }

    private fun runMutation(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            localControls.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val result = block()
            localControls.update { current ->
                if (result.isSuccess) {
                    current.copy(isBusy = false, feedbackMessage = successMessage)
                } else {
                    current.copy(
                        isBusy = false,
                        errorMessage = result.exceptionOrNull()?.localizedMessage ?: "Operasi gagal diproses"
                    )
                }
            }
        }
    }

    private data class CoreBundle(
        val profile: UserProfile?,
        val users: List<UserProfile>,
        val patients: List<PatientRecord>,
        val schedules: List<DialysisSchedule>,
        val fluidLogs: List<FluidLog>
    )

    private data class SecondaryBundle(
        val bbkValidations: List<BbkValidation>,
        val clinicalOrders: List<ClinicalOrder>,
        val auditLogs: List<AuditLog>,
        val pendingWriteCount: Int,
        val offlineQueue: List<PendingWriteEntity>
    )

    private companion object {
        const val TAG = "SagitaVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
