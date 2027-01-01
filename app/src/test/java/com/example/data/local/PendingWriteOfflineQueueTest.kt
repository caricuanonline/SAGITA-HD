package com.example.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.domain.calculator.WibTimeUtils
import com.example.domain.model.FloorCode
import com.example.domain.model.FluidIntakeType
import com.example.domain.model.FluidLog
import com.example.domain.model.FluidStatusZone
import com.example.domain.model.PatientRecord
import com.example.domain.model.ScheduleDayPair
import com.example.domain.model.ScheduleType
import com.example.domain.model.TeamCode
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.ui.viewmodel.SagitaUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

/**
 * Verifies Room offline write queue (pending_writes) under disconnect/reconnect cycles,
 * idempotency_key deduplication, WIB (Asia/Jakarta, UTC+7) timestamp consistency, and
 * identical daily fluid limit calculations across all 7 SAGITA RBAC role dashboards.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PendingWriteOfflineQueueTest {

    private lateinit var database: SagitaLocalDatabase
    private lateinit var dao: PendingWriteDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SagitaLocalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.pendingWriteDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun offlineQueue_deduplicatesByIdempotencyKey_andSurvivesDisconnectReconnectCycle() = runTest {
        val key = "fl_1735430400000_idem0001"
        val epochMs = 1735430400000L
        val wibLabel = WibTimeUtils.formatTimestampWib(epochMs)

        // 1. Offline mutation queued locally
        val initialEntry = PendingWriteEntity(
            idempotencyKey = key,
            collectionName = "fluid_logs",
            documentId = key,
            operationType = "create",
            summaryLabel = "Tn. Hendra +200 mL (Air Putih)",
            status = "QUEUED",
            createdAtWib = wibLabel,
            createdAtEpochMs = epochMs
        )
        dao.upsert(initialEntry)
        assertEquals(1, dao.observePendingCount().first())
        assertEquals(1, dao.countAll())

        // 2. Duplicate submission with the exact same idempotency_key must deduplicate (count stays 1)
        dao.upsert(initialEntry.copy(summaryLabel = "Tn. Hendra +200 mL (Retry Idempoten)"))
        assertEquals(1, dao.observePendingCount().first())
        assertEquals(1, dao.countAll())
        assertEquals("Tn. Hendra +200 mL (Retry Idempoten)", dao.getByKey(key)?.summaryLabel)

        // 3. Network drop / transient error marks FAILED while preserving error message for inspection
        dao.markFailed(key, "UNAVAILABLE: Network offline")
        assertEquals(0, dao.observePendingCount().first())
        val failedRow = dao.getByKey(key)
        assertNotNull(failedRow)
        assertEquals("FAILED", failedRow?.status)
        assertEquals("UNAVAILABLE: Network offline", failedRow?.lastError)
        assertEquals(1, dao.getPendingOrFailedWrites().size)

        // 4. Reconnect retry re-queues with identical idempotency_key and then marks SYNCED
        dao.upsert(initialEntry.copy(status = "QUEUED", lastError = null))
        assertEquals(1, dao.observePendingCount().first())

        dao.markSynced(key)
        assertEquals(0, dao.observePendingCount().first())
        assertEquals(0, dao.getPendingOrFailedWrites().size)
        val syncedRow = dao.getByKey(key)
        assertEquals("SYNCED", syncedRow?.status)
        assertNull(syncedRow?.lastError)
        assertTrue(syncedRow!!.createdAtWib.endsWith("WIB"))
    }

    @Test
    fun pruneSyncedBefore_removesOnlyOldSyncedWritesAndPreservesQueuedOrFailed() = runTest {
        val oldTime = 1700000000000L
        val recentTime = 1735430400000L

        dao.upsert(
            PendingWriteEntity(
                idempotencyKey = "fl_old_synced",
                collectionName = "fluid_logs",
                documentId = "fl_old_synced",
                operationType = "create",
                summaryLabel = "Old Synced",
                status = "SYNCED",
                createdAtWib = WibTimeUtils.formatTimestampWib(oldTime),
                createdAtEpochMs = oldTime
            )
        )
        dao.upsert(
            PendingWriteEntity(
                idempotencyKey = "fl_old_queued",
                collectionName = "fluid_logs",
                documentId = "fl_old_queued",
                operationType = "create",
                summaryLabel = "Old Queued Must Remain",
                status = "QUEUED",
                createdAtWib = WibTimeUtils.formatTimestampWib(oldTime),
                createdAtEpochMs = oldTime
            )
        )
        dao.upsert(
            PendingWriteEntity(
                idempotencyKey = "fl_recent_synced",
                collectionName = "fluid_logs",
                documentId = "fl_recent_synced",
                operationType = "create",
                summaryLabel = "Recent Synced Must Remain",
                status = "SYNCED",
                createdAtWib = WibTimeUtils.formatTimestampWib(recentTime),
                createdAtEpochMs = recentTime
            )
        )

        dao.pruneSyncedBefore(cutoffEpochMs = recentTime - 1000L)

        assertNull(dao.getByKey("fl_old_synced"))
        assertNotNull(dao.getByKey("fl_old_queued"))
        assertNotNull(dao.getByKey("fl_recent_synced"))
        assertEquals(2, dao.countAll())
    }

    @Test
    fun wibTimeUtils_usesAsiaJakartaUtcPlus7AcrossMidnightBoundary() {
        // 2026-12-28 17:30:00 UTC == 2026-12-29 00:30:00 WIB (Asia/Jakarta, UTC+7)
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 28, 17, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val millis = utcCal.timeInMillis

        assertEquals("2026-12-29", WibTimeUtils.currentDateKeyWib(millis))
        assertTrue(WibTimeUtils.formatTimestampWib(millis).contains("00:30 WIB"))
        assertEquals("00:30 WIB", WibTimeUtils.formatClockOnlyWib(millis))
    }

    @Test
    fun dailyFluidLimitEvaluation_isStrictlyConsistentAcrossAllSevenRoleDashboards() {
        val todayWib = WibTimeUtils.currentDateKeyWib()
        val patient = PatientRecord(
            patientUid = "pt_floor1_tima_01",
            mrn = "RM-HD-1001",
            fullName = "Tn. Hendra Wijaya",
            floor = FloorCode.FLOOR_1,
            team = TeamCode.TIM_A,
            scheduleType = ScheduleType.REGULER_2X,
            dayPair = ScheduleDayPair.MON_THU,
            bbkKg = 60.0,
            idwgMaxPercent = 0.05,
            residualUrineMl = 200,
            clinicalAdjustmentMl = 0
        )

        // Include logs for today WIB and yesterday (must be excluded from today's sum)
        val logs = listOf(
            FluidLog(
                logId = "fl_today_1",
                patientUid = patient.patientUid,
                volumeMl = 500,
                intakeType = FluidIntakeType.WATER,
                logDateWib = todayWib,
                recordedAtWib = WibTimeUtils.formatTimestampWib(),
                idempotencyKey = "fl_today_1",
                createdByUid = "pa_uid",
                createdByRole = UserRole.PA
            ),
            FluidLog(
                logId = "fl_today_2",
                patientUid = patient.patientUid,
                volumeMl = 350,
                intakeType = FluidIntakeType.SOUP,
                logDateWib = todayWib,
                recordedAtWib = WibTimeUtils.formatTimestampWib(),
                idempotencyKey = "fl_today_2",
                createdByUid = patient.patientUid,
                createdByRole = UserRole.PASIEN
            ),
            FluidLog(
                logId = "fl_yesterday",
                patientUid = patient.patientUid,
                volumeMl = 900,
                intakeType = FluidIntakeType.WATER,
                logDateWib = "2020-01-01",
                recordedAtWib = "01 Jan 2020, 08:00 WIB",
                idempotencyKey = "fl_yesterday",
                createdByUid = "pa_uid",
                createdByRole = UserRole.PA
            )
        )

        val baseline = SagitaUiState(
            currentUserProfile = UserProfile(
                uid = "super_admin_uid",
                email = "eric.rahman80@gmail.com",
                displayName = "Super Admin",
                role = UserRole.SUPER_ADMIN,
                floor = FloorCode.ALL,
                team = TeamCode.NONE
            ),
            patients = listOf(patient),
            fluidLogs = logs
        ).evaluationFor(patient)

        assertEquals(850, baseline.consumedMl)
        assertTrue(baseline.intervalDays == 3 || baseline.intervalDays == 4)
        assertTrue(baseline.zone in setOf(FluidStatusZone.GREEN, FluidStatusZone.YELLOW, FluidStatusZone.RED))

        // Verify every single role sees identical limit, consumed, interval, percentage, and zone
        for (role in UserRole.entries) {
            val roleState = SagitaUiState(
                currentUserProfile = UserProfile(
                    uid = "user_${role.name.lowercase()}",
                    email = "${role.name.lowercase()}@sagita.local",
                    displayName = role.labelId,
                    role = role,
                    floor = if (role in listOf(UserRole.PP, UserRole.PA, UserRole.PASIEN)) FloorCode.FLOOR_1 else FloorCode.ALL,
                    team = if (role in listOf(UserRole.PA, UserRole.PASIEN)) TeamCode.TIM_A else TeamCode.NONE
                ),
                patients = listOf(patient),
                fluidLogs = logs
            )
            val eval = roleState.evaluationFor(patient)
            assertEquals("Mismatch dailyLimitMl for role $role", baseline.dailyLimitMl, eval.dailyLimitMl)
            assertEquals("Mismatch consumedMl for role $role", baseline.consumedMl, eval.consumedMl)
            assertEquals("Mismatch intervalDays for role $role", baseline.intervalDays, eval.intervalDays)
            assertEquals("Mismatch percentInt for role $role", baseline.percentInt, eval.percentInt)
            assertEquals("Mismatch zone for role $role", baseline.zone, eval.zone)
        }
    }
}
