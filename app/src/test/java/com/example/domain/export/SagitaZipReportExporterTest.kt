package com.example.domain.export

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
import com.example.ui.viewmodel.SagitaUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class SagitaZipReportExporterTest {

    private fun buildRichSampleState(): SagitaUiState {
        val today = WibTimeUtils.currentDateKeyWib()
        return SagitaUiState(
            currentUserProfile = UserProfile(
                uid = "admin_1",
                email = "eric.rahman80@gmail.com",
                displayName = "Eric Rahman Januar, S.Kep., Ners",
                role = UserRole.SUPER_ADMIN,
                floor = FloorCode.ALL,
                team = TeamCode.NONE
            ),
            patients = listOf(
                PatientRecord(
                    patientUid = "pt_01",
                    mrn = "RM-1001",
                    fullName = "Tn. Hendra Wijaya",
                    floor = FloorCode.FLOOR_1,
                    team = TeamCode.TIM_A,
                    scheduleType = ScheduleType.REGULER_2X,
                    dayPair = ScheduleDayPair.MON_THU,
                    bbkKg = 60.0,
                    idwgMaxPercent = 0.05,
                    residualUrineMl = 200
                )
            ),
            fluidLogs = listOf(
                FluidLog(
                    logId = "fl_01",
                    patientUid = "pt_01",
                    volumeMl = 250,
                    intakeType = FluidIntakeType.WATER,
                    logDateWib = today,
                    recordedAtWib = "29 Des 2026, 09:30 WIB",
                    idempotencyKey = "fl_key_01",
                    createdByUid = "admin_1",
                    createdByRole = UserRole.PA,
                    note = "=CMD|' /C calc'!A0"
                ),
                FluidLog(
                    logId = "fl_02",
                    patientUid = "pt_01",
                    volumeMl = 150,
                    intakeType = FluidIntakeType.TEA_COFFEE,
                    logDateWib = today,
                    recordedAtWib = "29 Des 2026, 10:00 WIB",
                    idempotencyKey = "fl_key_02",
                    createdByUid = "admin_1",
                    createdByRole = UserRole.PASIEN,
                    note = "+2+3; @SUM(A1:A2); \"quote\"\nnewline"
                )
            ),
            bbkValidations = listOf(
                BbkValidation(
                    validationId = "bbk_01",
                    patientUid = "pt_01",
                    proposedBbkKg = 59.5,
                    preHdWeightKg = 62.0,
                    postHdWeightKg = 59.6,
                    status = BbkValidationStatus.VALIDATED,
                    recordedAtWib = "29 Des 2026, 11:00 WIB",
                    idempotencyKey = "bbk_key_01",
                    createdByUid = "pa_1",
                    validatedByUid = "pp_1",
                    validatedByRole = "PP",
                    clinicalNote = "-1.5 kg stabil"
                )
            ),
            clinicalOrders = listOf(
                ClinicalOrder(
                    orderId = "ord_01",
                    patientUid = "pt_01",
                    category = ClinicalOrderCategory.FLUID_TARGET,
                    title = "Target IDWG 4.5%",
                    instruction = "@Dokter: Pantau edema tungkai",
                    status = ClinicalOrderStatus.PHARMACY_VERIFIED,
                    recordedAtWib = "29 Des 2026, 11:30 WIB",
                    idempotencyKey = "ord_key_01",
                    createdByUid = "dok_1",
                    createdByRole = UserRole.DOKTER,
                    pharmacyNote = "Diverifikasi apt. Farmasi"
                )
            ),
            schedules = listOf(
                DialysisSchedule(
                    scheduleId = "sch_01",
                    patientUid = "pt_01",
                    scheduleType = ScheduleType.NON_REGULER,
                    dayPair = ScheduleDayPair.ON_CALL,
                    floor = FloorCode.FLOOR_1,
                    team = TeamCode.TIM_A,
                    shiftLabel = "Panggilan Cito KARU",
                    status = ScheduleStatus.CALLED_BY_KARU,
                    idempotencyKey = "sch_key_01",
                    createdByUid = "karu_1",
                    karuCallNote = "Sesak napas pasca overload",
                    scheduledDateWib = today
                )
            ),
            auditLogs = listOf(
                AuditLog(
                    auditId = "aud_01",
                    actorUid = "admin_1",
                    actorRole = UserRole.SUPER_ADMIN,
                    action = "VALIDATE_BBK",
                    targetCollection = "bbk_validations",
                    targetDocId = "bbk_01",
                    summary = "Validasi BBK final 59.5 kg untuk pt_01",
                    timestampWib = "29 Des 2026, 11:05 WIB",
                    idempotencyKey = "aud_key_01"
                )
            )
        )
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return entries
    }

    @Test
    fun writeZipReport_producesAllSevenCanonicalReportFilesAndPopulatedAuditLogs() {
        val sampleState = buildRichSampleState()
        val baos = ByteArrayOutputStream()
        SagitaZipReportExporter.writeZipReport(sampleState, baos)

        val entries = readZipEntries(baos.toByteArray())

        assertEquals(7, entries.size)
        assertEquals(SagitaZipReportExporter.CANONICAL_ENTRY_NAMES, entries.keys.toList())
        entries.values.forEach { content -> assertTrue(content.isNotBlank()) }

        val summary = entries.getValue("00_RINGKASAN_UNIT_WIB.txt")
        assertTrue(summary.contains("Copyright @ Eric Rahman Januar, S.Kep., Ners"))
        assertTrue(summary.contains("PRODUKSI_KLINIS"))

        val auditCsv = entries.getValue("06_AUDIT_LOGS_IMMUTABLE.csv")
        assertTrue(auditCsv.contains("VALIDATE_BBK"))
        assertTrue(auditCsv.contains("aud_key_01"))

        val schedulesCsv = entries.getValue("05_JADWAL_HD.csv")
        assertTrue(schedulesCsv.contains("CALLED_BY_KARU"))
        assertTrue(schedulesCsv.contains("NON_REGULER"))
    }

    @Test
    fun escapeCsv_neutralizesAllOwaspFormulaTriggersAndEscapesRfc4180Quotes() {
        assertEquals("\"'=CMD|' /C calc'!A0\"", SagitaZipReportExporter.escapeCsv("=CMD|' /C calc'!A0"))
        assertEquals("\"'+1+2\"", SagitaZipReportExporter.escapeCsv("+1+2"))
        assertEquals("\"'-1.5 kg\"", SagitaZipReportExporter.escapeCsv("-1.5 kg"))
        assertEquals("\"'@SUM(A1:A2)\"", SagitaZipReportExporter.escapeCsv("@SUM(A1:A2)"))
        assertEquals("\"'\t=HYPERLINK()\"", SagitaZipReportExporter.escapeCsv("\t=HYPERLINK()"))
        assertEquals("\"' =EVASION()\"", SagitaZipReportExporter.escapeCsv(" =EVASION()"))
        assertEquals("\"Note \"\"quoted\"\" line2\"", SagitaZipReportExporter.escapeCsv("Note \"quoted\"\nline2"))
    }

    @Test
    fun datasetSeparation_separatesUatSimulationFromAddieThesisEvaluationWithPiiMasking() {
        val sampleState = buildRichSampleState()
        val fixedEpochMs = 1798531200000L // 2026-12-29 WIB

        // 1. Canonical filenames match contract & clearly separate UAT vs ADDIE
        assertTrue(SagitaZipReportExporter.suggestedFileName(fixedEpochMs).matches(Regex("SAGITA_Laporan_HD_\\d{4}-\\d{2}-\\d{2}\\.zip")))
        assertTrue(SagitaZipReportExporter.suggestedFileName(fixedEpochMs, ReportDatasetScope.UAT_SIMULATION).endsWith("_UAT.zip"))
        assertTrue(SagitaZipReportExporter.suggestedFileName(fixedEpochMs, ReportDatasetScope.ADDIE_THESIS_EVALUATION).endsWith("_ADDIE_TESIS.zip"))

        // 2. UAT export stamps explicit non-thesis separation warning
        val uatBaos = ByteArrayOutputStream()
        SagitaZipReportExporter.writeZipReport(sampleState, uatBaos, fixedEpochMs, ReportDatasetScope.UAT_SIMULATION)
        val uatEntries = readZipEntries(uatBaos.toByteArray())
        val uatSummary = uatEntries.getValue("00_RINGKASAN_UNIT_WIB.txt")
        assertTrue(uatSummary.contains("UAT_SIMULASI"))
        assertTrue(uatSummary.contains("DILARANG DICAMPUR DENGAN INSTRUMEN EVALUASI TESIS ADDIE"))

        // 3. ADDIE thesis export anonymizes patient MRN & full name while preserving clinical adherence metrics
        val addieBaos = ByteArrayOutputStream()
        SagitaZipReportExporter.writeZipReport(sampleState, addieBaos, fixedEpochMs, ReportDatasetScope.ADDIE_THESIS_EVALUATION)
        val addieEntries = readZipEntries(addieBaos.toByteArray())
        val addiePatientsCsv = addieEntries.getValue("01_PASIEN_DAN_BATAS_CAIRAN.csv")
        assertFalse("Raw patient name must not appear in ADDIE thesis export", addiePatientsCsv.contains("Tn. Hendra Wijaya"))
        assertFalse("Raw MRN must not appear in ADDIE thesis export", addiePatientsCsv.contains("RM-1001"))
        assertTrue(addiePatientsCsv.contains("ANON-RM-001"))
        assertTrue(addiePatientsCsv.contains("Responden HD #001"))
        assertTrue(addiePatientsCsv.contains("REGULER_2X"))
    }
}
