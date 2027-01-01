package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MedicalInformation
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.calculator.WibTimeUtils
import com.example.domain.model.BbkValidationStatus
import com.example.domain.model.ClinicalOrderStatus
import com.example.domain.model.FloorCode
import com.example.domain.model.FluidStatusZone
import com.example.domain.model.PatientRecord
import com.example.domain.model.UserRole
import com.example.ui.components.FloorTeamBadge
import com.example.ui.components.FluidProgressRing
import com.example.ui.components.OfflineQueueStatusChip
import com.example.ui.components.RolePillBadge
import com.example.ui.components.WibClockBadge
import com.example.ui.components.ZoneDotBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSagitaClinicalColors
import com.example.ui.viewmodel.SagitaUiState

@Composable
fun DashboardTab(
    state: SagitaUiState,
    onSelectPatient: (String) -> Unit,
    onOpenFluidTab: () -> Unit,
    onOpenClinicalTab: () -> Unit,
    onOpenUnitAdminTab: () -> Unit,
    onFloorFilterChange: (FloorCode) -> Unit,
    onPreviewRoleChange: (UserRole?) -> Unit,
    onSeedInitialData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clinicalColors = LocalSagitaClinicalColors.current
    val activePatient = state.activePatient
    val isPatientRole = state.effectiveRole == UserRole.PASIEN
    val redCount = state.patients.count { state.evaluationFor(it).zone == FluidStatusZone.RED }
    val yellowCount = state.patients.count { state.evaluationFor(it).zone == FluidStatusZone.YELLOW }
    val pendingBbkCount = state.bbkValidations.count { it.status == BbkValidationStatus.PENDING }
    val activeOrdersCount = state.clinicalOrders.count { it.status == ClinicalOrderStatus.ACTIVE }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_tab_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Session Status & Role Context Header Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.currentUserProfile?.displayName ?: "Pengguna Klinis",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RolePillBadge(
                                    role = state.effectiveRole,
                                    legacyPjFlag = state.currentUserProfile?.legacyPjFlag
                                )
                                if (state.isUatSandbox && !state.uatUsername.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = clinicalColors.zoneYellowContainer
                                    ) {
                                        Text(
                                            text = "UAT: ${state.uatUsername}",
                                            fontFamily = JetBrainsMonoFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = clinicalColors.zoneYellowOnContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                        OfflineQueueStatusChip(pendingCount = state.pendingWriteCount)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WibClockBadge(wibText = WibTimeUtils.formatTimestampWib())
                        state.currentUserProfile?.let { profile ->
                            FloorTeamBadge(floor = profile.floor, team = profile.team)
                        }
                    }

                    // SUPER_ADMIN Role Preview Switcher
                    if (state.actualRole == UserRole.SUPER_ADMIN) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Pratinjau Perspektif 7 Dashboard Peran (Super Admin)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UserRole.entries.forEach { role ->
                                val selected = state.effectiveRole == role
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onPreviewRoleChange(if (role == UserRole.SUPER_ADMIN) null else role)
                                    },
                                    label = { Text(role.shortCode, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("role_preview_chip_${role.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Role-Tailored Action Focus Banner (Distinct workspace entry per role)
        if (!isPatientRole) {
            item {
                RoleFocusBannerCard(
                    role = state.effectiveRole,
                    pendingBbkCount = pendingBbkCount,
                    activeOrdersCount = activeOrdersCount,
                    redCount = redCount,
                    onOpenFluidTab = onOpenFluidTab,
                    onOpenClinicalTab = onOpenClinicalTab,
                    onOpenUnitAdminTab = onOpenUnitAdminTab
                )
            }
        }

        // 3. One-Tap Initial Unit Data Provisioning (SUPER_ADMIN Cloud when empty)
        if (!state.isUatSandbox && state.actualRole == UserRole.SUPER_ADMIN && state.patients.isEmpty() && !state.isBootstrapping) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Inisialisasi Unit Hemodialisis 2 Lantai",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = "Koleksi Firestore kanonis masih kosong. Muat konfigurasi awal Lantai 1 (Tim A/B) & Lantai 2 (Tim C/D) beserta jadwal Reguler 2x/1x, Non-Reguler, log cairan WIB, BBK, dan clinical order.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = onSeedInitialData,
                            enabled = !state.isBusy,
                            modifier = Modifier.testTag("seed_unit_data_button")
                        ) {
                            Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Muat Data Awal Unit HD")
                        }
                    }
                }
            }
        }

        // 4. Staff Real-Time Clinical Summary Metrics (Hidden on Patient Dashboard)
        if (!isPatientRole) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        icon = Icons.Outlined.Group,
                        label = "Pasien Aktif",
                        value = "${state.patients.size}",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        icon = Icons.Outlined.WaterDrop,
                        label = "Merah / Kuning",
                        value = "$redCount / $yellowCount",
                        accent = if (redCount > 0) clinicalColors.zoneRed else clinicalColors.zoneYellow,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        icon = Icons.Outlined.MonitorWeight,
                        label = "BBK Pending",
                        value = "$pendingBbkCount",
                        accent = clinicalColors.floorOne,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        icon = Icons.AutoMirrored.Outlined.Assignment,
                        label = "Order Aktif",
                        value = "$activeOrdersCount",
                        accent = clinicalColors.floorTwo,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 5. Spotlight Patient Fluid Progress Ring (Primary Card for Patient & Clinical Spotlight for Staff)
        if (activePatient != null) {
            val evaluation = state.evaluationFor(activePatient)
            val remainingMl = (evaluation.dailyLimitMl - evaluation.consumedMl).coerceAtLeast(0)
            item {
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.testTag(if (isPatientRole) "patient_dashboard_hero_card" else "staff_spotlight_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isPatientRole) "Target Cairan Harian Saya" else activePatient.fullName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${activePatient.mrn} • ${activePatient.scheduleType.labelId} (${activePatient.dayPair.labelId})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FloorTeamBadge(floor = activePatient.floor, team = activePatient.team)
                        }

                        FluidProgressRing(evaluation = evaluation)

                        Text(
                            text = evaluation.zone.guidanceId,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isPatientRole) {
                                InfoStatBox(
                                    label = "Sisa Kuota Hari Ini",
                                    value = "$remainingMl mL",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            InfoStatBox(
                                label = "BBK Tervalidasi",
                                value = "${activePatient.bbkKg} kg",
                                modifier = Modifier.weight(1f)
                            )
                            InfoStatBox(
                                label = "Urin Residu 24j",
                                value = "${activePatient.residualUrineMl} mL",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = onOpenFluidTab,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("open_fluid_intake_button")
                        ) {
                            Icon(Icons.Outlined.WaterDrop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isPatientRole) "Catat Minum Sekarang (+mL)" else "Catat Asupan & Rincian Cairan")
                        }
                    }
                }
            }

            // 6. Dedicated Patient Schedule & Active Clinical Instructions Cards
            if (isPatientRole) {
                val mySchedule = state.schedules.firstOrNull { it.patientUid == activePatient.patientUid }
                val myOrders = state.clinicalOrders.filter { it.patientUid == activePatient.patientUid }

                if (mySchedule != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Jadwal Hemodialisis Saya",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${mySchedule.scheduleType.labelId} • ${mySchedule.dayPair.labelId} • ${mySchedule.shiftLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!mySchedule.karuCallNote.isNullOrBlank()) {
                                        Text(
                                            text = "Catatan KARU: ${mySchedule.karuCallNote}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MedicalInformation,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text("Instruksi Dokter & Farmasi (${myOrders.size})", style = MaterialTheme.typography.titleSmall)
                                }
                            }
                            if (myOrders.isEmpty()) {
                                Text(
                                    text = "Belum ada instruksi khusus baru. Ikuti target cairan harian dan pembatasan natrium.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                myOrders.take(2).forEach { order ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(order.title, style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                text = order.instruction,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenClinicalTab,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("patient_open_clinical_orders")
                            ) {
                                Text("Lihat Semua Instruksi & Riwayat BBK")
                            }
                        }
                    }
                }
            }
        }

        // 7. 2-Floor Filter & Real-Time Patient Roster (Staff Roles)
        if (!isPatientRole) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pemantauan Pasien Real-Time",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(FloorCode.ALL, FloorCode.FLOOR_1, FloorCode.FLOOR_2).forEach { floor ->
                            FilterChip(
                                selected = state.floorFilter == floor,
                                onClick = { onFloorFilterChange(floor) },
                                label = { Text(floor.shortCode, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            if (state.visiblePatients.isEmpty()) {
                item {
                    EmptyClinicalStateCard(
                        title = "Belum ada pasien pada filter ini",
                        subtitle = "Tambahkan pasien melalui tab Unit & Admin atau ubah filter Lantai 1 / Lantai 2."
                    )
                }
            } else {
                items(state.visiblePatients, key = { it.patientUid }) { patient ->
                    val eval = state.evaluationFor(patient)
                    PatientAdherenceRowCard(
                        patient = patient,
                        consumedMl = eval.consumedMl,
                        dailyLimitMl = eval.dailyLimitMl,
                        intervalDays = eval.intervalDays,
                        zone = eval.zone,
                        percentInt = eval.percentInt,
                        selected = activePatient?.patientUid == patient.patientUid,
                        onClick = { onSelectPatient(patient.patientUid) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RoleFocusBannerCard(
    role: UserRole,
    pendingBbkCount: Int,
    activeOrdersCount: Int,
    redCount: Int,
    onOpenFluidTab: () -> Unit,
    onOpenClinicalTab: () -> Unit,
    onOpenUnitAdminTab: () -> Unit
) {
    val (title, subtitle, ctaLabel, onCta) = when (role) {
        UserRole.SUPER_ADMIN -> Quad(
            "Kontrol Penuh Super Admin",
            "Kelola akun 7 peran, master pasien 2 lantai, audit logs immutable, dan ekspor laporan ZIP.",
            "Buka Unit & Admin",
            onOpenUnitAdminTab
        )
        UserRole.KARU -> Quad(
            "Supervisi KARU — 2 Lantai HD",
            "$redCount pasien zona merah • Akses panggilan HD Non-Reguler cito, tambah pasien, dan validasi BBK.",
            "Kelola Jadwal & Panggilan KARU",
            onOpenUnitAdminTab
        )
        UserRole.PP -> Quad(
            "Workspace Perawat Primer (PP)",
            "$pendingBbkCount pengajuan BBK menunggu validasi final & review kepatuhan cairan lantai Anda.",
            "Validasi BBK Sekarang",
            onOpenClinicalTab
        )
        UserRole.PA -> Quad(
            "Workspace Perawat Pelaksana (PA)",
            "Catat asupan cairan shift WIB dan kirim usulan pengukuran BBK pasca sesi dialisis.",
            "Catat Cairan / Usul BBK",
            onOpenFluidTab
        )
        UserRole.DOKTER -> Quad(
            "Workspace Dokter Unit HD",
            "$pendingBbkCount BBK pending • Terbitkan Clinical Orders (target IDWG, obat, resep dialisis).",
            "Buka Clinical Orders & BBK",
            onOpenClinicalTab
        )
        UserRole.FARMASI -> Quad(
            "Workspace Farmasi Klinis",
            "$activeOrdersCount clinical order menunggu telaah obat & verifikasi Farmasi Klinis.",
            "Verifikasi Resep & Order",
            onOpenClinicalTab
        )
        UserRole.PASIEN -> Quad("", "", "", onOpenFluidTab)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)),
        modifier = Modifier.testTag("role_focus_banner_${role.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when (role) {
                        UserRole.FARMASI -> Icons.Filled.Verified
                        UserRole.SUPER_ADMIN, UserRole.KARU -> Icons.Outlined.AdminPanelSettings
                        else -> Icons.Filled.MedicalInformation
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f)
            )
            OutlinedButton(
                onClick = onCta,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("role_focus_cta_${role.name.lowercase()}")
            ) {
                Text(ctaLabel)
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun InfoStatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PatientAdherenceRowCard(
    patient: PatientRecord,
    consumedMl: Int,
    dailyLimitMl: Int,
    intervalDays: Int,
    zone: FluidStatusZone,
    percentInt: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("patient_card_${patient.patientUid}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = patient.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FloorTeamBadge(floor = patient.floor, team = patient.team)
                    Text(
                        text = "${patient.scheduleType.name} (÷$intervalDays)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "$consumedMl / $dailyLimitMl mL • BBK ${patient.bbkKg} kg",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ZoneDotBadge(zone = zone, percentInt = percentInt)
        }
    }
}

@Composable
fun EmptyClinicalStateCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
