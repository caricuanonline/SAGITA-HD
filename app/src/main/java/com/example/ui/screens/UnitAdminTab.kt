package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.FloorCode
import com.example.domain.model.PatientRecord
import com.example.domain.model.ScheduleDayPair
import com.example.domain.model.ScheduleType
import com.example.domain.model.TeamCode
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.ui.components.FloorTeamBadge
import com.example.ui.components.RolePillBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSagitaClinicalColors
import com.example.ui.viewmodel.SagitaUiState

@Composable
fun UnitAdminTab(
    state: SagitaUiState,
    onCreatePatient: (String, String, FloorCode, TeamCode, ScheduleType, ScheduleDayPair, Double, Int) -> Unit,
    onDeletePatient: (PatientRecord) -> Unit,
    onCreateStaff: (String, String, UserRole, FloorCode, TeamCode, String, Boolean) -> Unit,
    onDeleteUser: (UserProfile) -> Unit,
    onCreateKaruCall: (PatientRecord, String) -> Unit,
    onExportZipReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clinicalColors = LocalSagitaClinicalColors.current
    var showAddPatientDialog by remember { mutableStateOf(false) }
    var showAddStaffDialog by remember { mutableStateOf(false) }

    val isSuperAdmin = state.actualRole == UserRole.SUPER_ADMIN
    val isKaruOrAdmin = state.effectiveRole in listOf(UserRole.SUPER_ADMIN, UserRole.KARU)

    val floor1Patients = state.patients.filter { it.floor == FloorCode.FLOOR_1 }
    val floor2Patients = state.patients.filter { it.floor == FloorCode.FLOOR_2 }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("unit_admin_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 0. Clinical Report Export (ZIP Archive via SAF)
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Laporan Klinis dalam ZIP",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Unduh ringkasan WIB + 6 dataset CSV (pasien, cairan, BBK, order, jadwal, audit_logs) dalam 1 arsip .zip.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = onExportZipReport,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("export_zip_report_button")
                    ) {
                        Text("Unduh ZIP")
                    }
                }
            }
        }

        // 1. 2-Floor Topology Overview Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Topologi Unit Hemodialisis (2 Lantai)", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TopologyFloorBox(
                            title = "Lantai 1 (FLOOR_1)",
                            detail = "2 PP • Tim A & Tim B (PA)",
                            patientCount = floor1Patients.size,
                            accent = clinicalColors.floorOne,
                            modifier = Modifier.weight(1f)
                        )
                        TopologyFloorBox(
                            title = "Lantai 2 (FLOOR_2)",
                            detail = "2 PP • Tim C & Tim D (PA)",
                            patientCount = floor2Patients.size,
                            accent = clinicalColors.floorTwo,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (isKaruOrAdmin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showAddPatientDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_add_patient_dialog")
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tambah Pasien")
                            }
                            if (isSuperAdmin) {
                                OutlinedButton(
                                    onClick = { showAddStaffDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_add_staff_dialog")
                                ) {
                                    Text("Tambah Petugas")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Active Dialysis Schedules + KARU Non-Reguler Call
        item {
            Text(
                text = "Jadwal Hemodialisis (${state.schedules.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (state.schedules.isEmpty()) {
            item {
                EmptyClinicalStateCard(
                    title = "Belum ada jadwal aktif",
                    subtitle = "Jadwal Reguler 2x (pembagi 3/4), Reguler 1x (pembagi 7), dan Non-Reguler panggilan KARU tampil di sini."
                )
            }
        } else {
            items(state.schedules.take(8), key = { it.scheduleId }) { sched ->
                val patient = state.patients.firstOrNull { it.patientUid == sched.patientUid }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(patient?.fullName ?: sched.patientUid, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${sched.scheduleType.labelId} • ${sched.dayPair.labelId} • ${sched.shiftLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FloorTeamBadge(floor = sched.floor, team = sched.team)
                        }
                        if (isKaruOrAdmin && patient != null) {
                            IconButton(
                                onClick = { onCreateKaruCall(patient, "Panggilan HD Non-Reguler KARU") },
                                modifier = Modifier.testTag("karu_call_${sched.scheduleId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Campaign,
                                    contentDescription = "Panggilan Non-Reguler KARU",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. SUPER_ADMIN Staff & Patient Account Directory
        if (isSuperAdmin) {
            item {
                Text(
                    text = "Kontrol Akun Petugas & RBAC (${state.users.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(state.users, key = { it.uid }) { account ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(account.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = account.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                RolePillBadge(role = account.role, legacyPjFlag = account.legacyPjFlag)
                                FloorTeamBadge(floor = account.floor, team = account.team)
                            }
                        }
                        if (account.uid != state.currentUserProfile?.uid) {
                            IconButton(
                                onClick = { onDeleteUser(account) },
                                modifier = Modifier.testTag("delete_user_${account.uid}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Hapus akun petugas",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            if (state.patients.isNotEmpty()) {
                item {
                    Text(
                        text = "Manajemen Master Pasien (${state.patients.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(state.patients, key = { "admin_${it.patientUid}" }) { pt ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${pt.fullName} (${pt.mrn})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${pt.floor.shortCode} ${pt.team.labelId} • BBK ${pt.bbkKg} kg",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeletePatient(pt) },
                                modifier = Modifier.testTag("delete_patient_${pt.patientUid}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Hapus pasien",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Local Room Offline Write Queue Inspector
        item {
            Text(
                text = "Antrean Tulis Offline (${state.offlineQueue.size} terakhir)",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (state.offlineQueue.isEmpty()) {
            item {
                EmptyClinicalStateCard(
                    title = "Antrean lokal bersih",
                    subtitle = "Semua operasi tulis offline-first tercatat dengan idempotency_key di sini."
                )
            }
        } else {
            items(state.offlineQueue.take(6), key = { it.idempotencyKey }) { q ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(q.summaryLabel, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            Text(
                                text = q.status,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (q.status == "SYNCED") clinicalColors.zoneGreen else clinicalColors.zoneYellow
                            )
                        }
                        Text(
                            text = "${q.collectionName} • ${q.createdAtWib}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 5. Immutable Audit Logs Timeline
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Audit Logs Immutable (${state.auditLogs.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
        if (state.auditLogs.isEmpty()) {
            item {
                EmptyClinicalStateCard(
                    title = "Belum ada catatan audit",
                    subtitle = "Setiap aksi administratif dan destruktif terekam permanen (tidak dapat diubah/dihapus)."
                )
            }
        } else {
            items(state.auditLogs.take(10), key = { it.auditId }) { audit ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = audit.action,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = audit.actorRole.shortCode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(audit.summary, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "${audit.timestampWib} • ${audit.targetCollection}/${audit.targetDocId.take(18)}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showAddPatientDialog) {
        AddPatientDialog(
            onDismiss = { showAddPatientDialog = false },
            onConfirm = { name, mrn, floor, team, schedType, dayPair, bbk, urine ->
                onCreatePatient(name, mrn, floor, team, schedType, dayPair, bbk, urine)
                showAddPatientDialog = false
            }
        )
    }

    if (showAddStaffDialog) {
        AddStaffDialog(
            onDismiss = { showAddStaffDialog = false },
            onConfirm = { name, email, role, floor, team, nip, legacyPj ->
                onCreateStaff(name, email, role, floor, team, nip, legacyPj)
                showAddStaffDialog = false
            }
        )
    }
}

@Composable
private fun TopologyFloorBox(
    title: String,
    detail: String,
    patientCount: Int,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = "$patientCount Pasien",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun AddPatientDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, FloorCode, TeamCode, ScheduleType, ScheduleDayPair, Double, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var mrn by remember { mutableStateOf("RM-HD-") }
    var floor by remember { mutableStateOf(FloorCode.FLOOR_1) }
    var team by remember { mutableStateOf(TeamCode.TIM_A) }
    var schedType by remember { mutableStateOf(ScheduleType.REGULER_2X) }
    var dayPair by remember { mutableStateOf(ScheduleDayPair.MON_THU) }
    var bbkText by remember { mutableStateOf("60.0") }
    var urineText by remember { mutableStateOf("200") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Pasien Hemodialisis") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Lengkap") }, singleLine = true)
                OutlinedTextField(value = mrn, onValueChange = { mrn = it }, label = { Text("Nomor RM") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloorCode.patientFloors().forEach { f ->
                        FilterChip(
                            selected = floor == f,
                            onClick = {
                                floor = f
                                team = TeamCode.teamsForFloor(f).first()
                            },
                            label = { Text(f.labelId) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamCode.teamsForFloor(floor).forEach { t ->
                        FilterChip(selected = team == t, onClick = { team = t }, label = { Text(t.labelId) })
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScheduleType.entries.forEach { st ->
                        FilterChip(
                            selected = schedType == st,
                            onClick = {
                                schedType = st
                                dayPair = ScheduleDayPair.optionsFor(st).first()
                            },
                            label = { Text(st.name) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScheduleDayPair.optionsFor(schedType).forEach { dp ->
                        FilterChip(selected = dayPair == dp, onClick = { dayPair = dp }, label = { Text(dp.labelId) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bbkText,
                        onValueChange = { bbkText = it },
                        label = { Text("BBK (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = urineText,
                        onValueChange = { urineText = it.filter(Char::isDigit) },
                        label = { Text("Urin 24j (mL)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            val bbk = bbkText.toDoubleOrNull()
            val urine = urineText.toIntOrNull() ?: 0
            Button(
                onClick = {
                    if (bbk != null) {
                        onConfirm(name, mrn, floor, team, schedType, dayPair, bbk, urine)
                    }
                },
                enabled = name.trim().length >= 2 && mrn.trim().length >= 2 && bbk != null
            ) {
                Text("Simpan")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun AddStaffDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, UserRole, FloorCode, TeamCode, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var nip by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(UserRole.PP) }
    var floor by remember { mutableStateOf(FloorCode.FLOOR_1) }
    var team by remember { mutableStateOf(TeamCode.NONE) }
    var legacyPjFlag by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Akun Petugas / Pengguna") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Lengkap & Gelar") }, singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email Google") }, singleLine = true)
                OutlinedTextField(value = nip, onValueChange = { nip = it }, label = { Text("NIP / STR / MRN") }, singleLine = true)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UserRole.entries.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = {
                                role = r
                                if (r in listOf(UserRole.SUPER_ADMIN, UserRole.KARU, UserRole.DOKTER, UserRole.FARMASI)) {
                                    floor = FloorCode.ALL
                                    team = TeamCode.NONE
                                } else if (r == UserRole.PP) {
                                    if (floor == FloorCode.ALL) floor = FloorCode.FLOOR_1
                                    team = TeamCode.NONE
                                } else {
                                    if (floor == FloorCode.ALL) floor = FloorCode.FLOOR_1
                                    team = TeamCode.teamsForFloor(floor).first()
                                }
                            },
                            label = { Text(r.shortCode) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FloorCode.entries.forEach { f ->
                        FilterChip(
                            selected = floor == f,
                            onClick = {
                                floor = f
                                if (role == UserRole.PA || role == UserRole.PASIEN) {
                                    team = TeamCode.teamsForFloor(if (f == FloorCode.ALL) FloorCode.FLOOR_1 else f).first()
                                }
                            },
                            label = { Text(f.shortCode) }
                        )
                    }
                }
                if (role == UserRole.PA || role == UserRole.PASIEN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TeamCode.teamsForFloor(if (floor == FloorCode.ALL) FloorCode.FLOOR_1 else floor).forEach { t ->
                            FilterChip(selected = team == t, onClick = { team = t }, label = { Text(t.labelId) })
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kompatibilitas legacy_pj_flag (PJ)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = legacyPjFlag, onCheckedChange = { legacyPjFlag = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, email, role, floor, team, nip, legacyPjFlag) },
                enabled = name.trim().length >= 2 && email.contains("@")
            ) {
                Text("Buat Akun")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
