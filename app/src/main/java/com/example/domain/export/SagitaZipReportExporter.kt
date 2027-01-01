package com.example.domain.export

import com.example.domain.calculator.WibTimeUtils
import com.example.domain.model.FluidStatusZone
import com.example.ui.viewmodel.SagitaUiState
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Governance tag separating clinical production reports, UAT/simulation test runs,
 * and anonymized ADDIE thesis evaluation datasets.
 */
enum class ReportDatasetScope(
    val code: String,
    val labelId: String,
    val fileSuffix: String
) {
    PRODUCTION_CLINICAL(
        code = "PRODUKSI_KLINIS",
        labelId = "Produksi Klinis Unit HD",
        fileSuffix = ""
    ),
    UAT_SIMULATION(
        code = "UAT_SIMULASI",
        labelId = "Uji Coba UAT / Simulasi (NON-TESIS)",
        fileSuffix = "_UAT"
    ),
    ADDIE_THESIS_EVALUATION(
        code = "EVALUASI_TESIS_ADDIE",
        labelId = "Instrumen Evaluasi Tesis ADDIE (Tersanitasi PII)",
        fileSuffix = "_ADDIE_TESIS"
    )
}

/**
 * Generates a self-contained clinical report ZIP archive containing UTF-8 CSV datasets
 * and a WIB executive summary across all 7 canonical SAGITA collections.
 * Designed for zero-permission Android Storage Access Framework (SAF) export.
 */
object SagitaZipReportExporter {

    val CANONICAL_ENTRY_NAMES: List<String> = listOf(
        "00_RINGKASAN_UNIT_WIB.txt",
        "01_PASIEN_DAN_BATAS_CAIRAN.csv",
        "02_LOG_CAIRAN_WIB.csv",
        "03_VALIDASI_BBK.csv",
        "04_CLINICAL_ORDERS.csv",
        "05_JADWAL_HD.csv",
        "06_AUDIT_LOGS_IMMUTABLE.csv"
    )

    fun suggestedFileName(
        nowMillis: Long = System.currentTimeMillis(),
        scope: ReportDatasetScope = ReportDatasetScope.PRODUCTION_CLINICAL
    ): String {
        val dateKey = WibTimeUtils.currentDateKeyWib(nowMillis)
        return "SAGITA_Laporan_HD_${dateKey}${scope.fileSuffix}.zip"
    }

    fun writeZipReport(
        state: SagitaUiState,
        outputStream: OutputStream,
        generatedAtMillis: Long = System.currentTimeMillis(),
        scope: ReportDatasetScope = ReportDatasetScope.PRODUCTION_CLINICAL
    ) {
        val generatedWib = WibTimeUtils.formatTimestampWib(generatedAtMillis)
        val anonymizePii = scope == ReportDatasetScope.ADDIE_THESIS_EVALUATION
        ZipOutputStream(outputStream).use { zip ->
            addTextEntry(zip, CANONICAL_ENTRY_NAMES[0], buildSummaryText(state, generatedWib, scope))
            addTextEntry(zip, CANONICAL_ENTRY_NAMES[1], buildPatientsCsv(state, anonymizePii))
            addTextEntry(zip, CANONICAL_ENTRY_NAMES[2], buildFluidLogsCsv(state))
            addTextEntry(zip, CANONICAL_ENTRY_NAMES[3], buildBbkCsv(state))
            addTextEntry(zip, CANONICAL_ENTRY_NAMES[4], buildOrdersCsv(state))
            addTextEntry(zip, CANONICAL_ENTRY_NAMES[5], buildSchedulesCsv(state))
            addTextEntry(zip, CANONICAL_ENTRY_NAMES[6], buildAuditLogsCsv(state))
        }
    }

    private fun addTextEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildSummaryText(
        state: SagitaUiState,
        generatedWib: String,
        scope: ReportDatasetScope
    ): String {
        val greenCount = state.patients.count { state.evaluationFor(it).zone == FluidStatusZone.GREEN }
        val yellowCount = state.patients.count { state.evaluationFor(it).zone == FluidStatusZone.YELLOW }
        val redCount = state.patients.count { state.evaluationFor(it).zone == FluidStatusZone.RED }

        return buildString {
            appendLine("============================================================")
            appendLine("SAGITA V3.1 — LAPORAN KLINIS TERAPI CAIRAN HEMODIALISIS")
            appendLine("Smart Application for Guiding Intake Therapy Adherence")
            appendLine("Copyright @ Eric Rahman Januar, S.Kep., Ners")
            appendLine("============================================================")
            appendLine("Waktu Ekspor       : $generatedWib")
            appendLine("Tanggal Evaluasi   : ${state.todayDateWib} (WIB)")
            appendLine("Pengekspor         : ${state.currentUserProfile?.displayName ?: "-"} (${state.effectiveRole.name})")
            appendLine("Lingkup Dataset    : ${scope.labelId} [${scope.code}]")
            if (scope == ReportDatasetScope.UAT_SIMULATION) {
                appendLine("PERINGATAN DATA    : DATASET UAT/SIMULASI — DILARANG DICAMPUR DENGAN INSTRUMEN EVALUASI TESIS ADDIE.")
            } else if (scope == ReportDatasetScope.ADDIE_THESIS_EVALUATION) {
                appendLine("KEPATUHAN ETIK     : PII pasien (MRN & nama lengkap) dianonimkan untuk instrumen evaluasi tesis ADDIE.")
            }
            appendLine("Keamanan CSV       : UTF-8 RFC 4180 + Proteksi Formula-Injection (=, +, -, @, TAB)")
            appendLine()
            appendLine("RINGKASAN KEPATUHAN CAIRAN HARIAN:")
            appendLine("- Total Pasien     : ${state.patients.size}")
            appendLine("- Zona Hijau (<80%): $greenCount")
            appendLine("- Zona Kuning      : $yellowCount")
            appendLine("- Zona Merah (>100%): $redCount")
            appendLine()
            appendLine("RINGKASAN KOLEKSI KANONIS FIRESTORE:")
            appendLine("- users            : ${state.users.size}")
            appendLine("- patients         : ${state.patients.size}")
            appendLine("- schedules        : ${state.schedules.size}")
            appendLine("- fluid_logs       : ${state.fluidLogs.size}")
            appendLine("- bbk_validations  : ${state.bbkValidations.size}")
            appendLine("- clinical_orders  : ${state.clinicalOrders.size}")
            appendLine("- audit_logs       : ${state.auditLogs.size}")
            appendLine("- Antrean Offline  : ${state.pendingWriteCount} tertunda")
        }
    }

    private fun buildPatientsCsv(state: SagitaUiState, anonymizePii: Boolean): String {
        val sb = StringBuilder()
        sb.appendLine("patient_uid,mrn,full_name,floor,team,schedule_type,day_pair,interval_days,bbk_kg,idwg_max_percent,residual_urine_ml,daily_limit_ml,consumed_today_ml,percent,zone")
        state.patients.forEachIndexed { index, p ->
            val eval = state.evaluationFor(p)
            val displayMrn = if (anonymizePii) "ANON-RM-${(index + 1).toString().padStart(3, '0')}" else p.mrn
            val displayName = if (anonymizePii) "Responden HD #${(index + 1).toString().padStart(3, '0')}" else p.fullName
            sb.appendLine(
                listOf(
                    p.patientUid,
                    displayMrn,
                    displayName,
                    p.floor.name,
                    p.team.name,
                    p.scheduleType.name,
                    p.dayPair.name,
                    eval.intervalDays.toString(),
                    p.bbkKg.toString(),
                    p.idwgMaxPercent.toString(),
                    p.residualUrineMl.toString(),
                    eval.dailyLimitMl.toString(),
                    eval.consumedMl.toString(),
                    eval.percentInt.toString(),
                    eval.zone.name
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    private fun buildFluidLogsCsv(state: SagitaUiState): String {
        val sb = StringBuilder()
        sb.appendLine("log_id,patient_uid,volume_ml,intake_type,log_date_wib,recorded_at_wib,created_by_role,idempotency_key,pending_offline,note")
        for (log in state.fluidLogs) {
            sb.appendLine(
                listOf(
                    log.logId,
                    log.patientUid,
                    log.volumeMl.toString(),
                    log.intakeType.name,
                    log.logDateWib,
                    log.recordedAtWib,
                    log.createdByRole.name,
                    log.idempotencyKey,
                    log.hasPendingLocalWrite.toString(),
                    log.note.orEmpty()
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    private fun buildBbkCsv(state: SagitaUiState): String {
        val sb = StringBuilder()
        sb.appendLine("validation_id,patient_uid,pre_hd_weight_kg,post_hd_weight_kg,proposed_bbk_kg,status,recorded_at_wib,validated_by_role,clinical_note")
        for (item in state.bbkValidations) {
            sb.appendLine(
                listOf(
                    item.validationId,
                    item.patientUid,
                    item.preHdWeightKg.toString(),
                    item.postHdWeightKg.toString(),
                    item.proposedBbkKg.toString(),
                    item.status.name,
                    item.recordedAtWib,
                    item.validatedByRole.orEmpty(),
                    item.clinicalNote.orEmpty()
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    private fun buildOrdersCsv(state: SagitaUiState): String {
        val sb = StringBuilder()
        sb.appendLine("order_id,patient_uid,category,title,instruction,status,created_by_role,recorded_at_wib,pharmacy_note")
        for (order in state.clinicalOrders) {
            sb.appendLine(
                listOf(
                    order.orderId,
                    order.patientUid,
                    order.category.name,
                    order.title,
                    order.instruction,
                    order.status.name,
                    order.createdByRole.name,
                    order.recordedAtWib,
                    order.pharmacyNote.orEmpty()
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    private fun buildSchedulesCsv(state: SagitaUiState): String {
        val sb = StringBuilder()
        sb.appendLine("schedule_id,patient_uid,schedule_type,day_pair,floor,team,shift_label,status,scheduled_date_wib,karu_call_note")
        for (s in state.schedules) {
            sb.appendLine(
                listOf(
                    s.scheduleId,
                    s.patientUid,
                    s.scheduleType.name,
                    s.dayPair.name,
                    s.floor.name,
                    s.team.name,
                    s.shiftLabel,
                    s.status.name,
                    s.scheduledDateWib.orEmpty(),
                    s.karuCallNote.orEmpty()
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    private fun buildAuditLogsCsv(state: SagitaUiState): String {
        val sb = StringBuilder()
        sb.appendLine("audit_id,actor_uid,actor_role,action,target_collection,target_doc_id,timestamp_wib,idempotency_key,summary")
        for (a in state.auditLogs) {
            sb.appendLine(
                listOf(
                    a.auditId,
                    a.actorUid,
                    a.actorRole.name,
                    a.action,
                    a.targetCollection,
                    a.targetDocId,
                    a.timestampWib,
                    a.idempotencyKey,
                    a.summary
                ).joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    /**
     * RFC 4180 CSV escaping with OWASP spreadsheet formula-injection protection
     * for =, +, -, @, and TAB (including leading-whitespace evasion).
     */
    internal fun escapeCsv(raw: String): String {
        val cleaned = raw.replace("\r", " ").replace("\n", " ")
        val firstNonSpace = cleaned.trimStart().firstOrNull()
        val startsWithFormulaTrigger = cleaned.startsWith('\t') ||
            (firstNonSpace != null && firstNonSpace in charArrayOf('=', '+', '-', '@', '\t'))
        val safe = if (startsWithFormulaTrigger) {
            "'$cleaned"
        } else {
            cleaned
        }
        val escapedQuotes = safe.replace("\"", "\"\"")
        return "\"$escapedQuotes\""
    }
}
