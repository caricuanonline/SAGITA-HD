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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.domain.model.FluidIntakeType
import com.example.domain.model.FluidLog
import com.example.domain.model.PatientRecord
import com.example.domain.model.UserRole
import com.example.ui.components.FloorTeamBadge
import com.example.ui.components.FluidProgressRing
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSagitaClinicalColors
import com.example.ui.viewmodel.SagitaUiState

@Composable
fun FluidIntakeTab(
    state: SagitaUiState,
    onSelectPatient: (String) -> Unit,
    onLogFluidIntake: (PatientRecord, Int, FluidIntakeType, String?) -> Unit,
    onDeleteFluidLog: (FluidLog) -> Unit,
    modifier: Modifier = Modifier
) {
    val activePatient = state.activePatient
    var selectedType by remember { mutableStateOf(FluidIntakeType.WATER) }
    var volumeText by remember { mutableStateOf("200") }
    var noteText by remember { mutableStateOf("") }

    if (activePatient == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            EmptyClinicalStateCard(
                title = "Belum ada pasien terpilih",
                subtitle = "Muat data awal unit di tab Beranda atau tambahkan pasien baru di tab Unit & Admin."
            )
        }
        return
    }

    val evaluation = state.evaluationFor(activePatient)
    val patientLogs = state.fluidLogs.filter { it.patientUid == activePatient.patientUid }
    val clinicalColors = LocalSagitaClinicalColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("fluid_intake_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Patient Switcher Row (Staff roles)
        if (state.patients.size > 1 && state.effectiveRole != UserRole.PASIEN) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.patients.forEach { pt ->
                        FilterChip(
                            selected = pt.patientUid == activePatient.patientUid,
                            onClick = { onSelectPatient(pt.patientUid) },
                            label = { Text(pt.fullName) }
                        )
                    }
                }
            }
        }

        // Live Fluid Progress Ring + Formula Breakdown Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                            Text(activePatient.fullName, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${activePatient.scheduleType.labelId} • ${activePatient.dayPair.labelId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FloorTeamBadge(floor = activePatient.floor, team = activePatient.team)
                    }

                    FluidProgressRing(evaluation = evaluation)

                    // Transparent clinical formula card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Rumus Pembatasan Cairan Harian (WIB ${state.todayDateWib})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "(BBK ${activePatient.bbkKg}kg × ${(activePatient.idwgMaxPercent * 100).toInt()}% = ${evaluation.maxInterdialyticGainMl} mL) ÷ ${evaluation.intervalDays} hr = ${evaluation.dailyAllowanceFromIdwgMl} mL + Urin ${evaluation.residualUrineMl} mL",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Quick-Add Offline-First Fluid Intake Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Catat Asupan Cairan (Idempotent & Offline-First)",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FluidIntakeType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = {
                                    selectedType = type
                                    volumeText = type.defaultPresetMl.toString()
                                },
                                label = { Text(type.labelId) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(50, 100, 150, 200, 250).forEach { preset ->
                            FilterChip(
                                selected = volumeText == preset.toString(),
                                onClick = { volumeText = preset.toString() },
                                label = {
                                    Text(
                                        text = "${preset}",
                                        fontFamily = JetBrainsMonoFamily,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = volumeText,
                            onValueChange = { input ->
                                volumeText = input.filter { it.isDigit() }.take(4)
                            },
                            label = { Text("Volume (mL)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(0.42f)
                                .testTag("fluid_volume_input")
                        )
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it.take(200) },
                            label = { Text("Catatan (opsional)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.58f)
                                .testTag("fluid_note_input")
                        )
                    }

                    val parsedMl = volumeText.toIntOrNull() ?: 0
                    Button(
                        onClick = {
                            if (parsedMl in 1..3000) {
                                onLogFluidIntake(activePatient, parsedMl, selectedType, noteText)
                                noteText = ""
                            }
                        },
                        enabled = !state.isBusy && parsedMl in 1..3000,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("submit_fluid_log_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan +${parsedMl} mL (${selectedType.labelId})")
                    }
                }
            }
        }

        // Real-Time Fluid Logs List (WIB)
        item {
            Text(
                text = "Riwayat Asupan Cairan Real-Time (${patientLogs.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (patientLogs.isEmpty()) {
            item {
                EmptyClinicalStateCard(
                    title = "Belum ada catatan cairan",
                    subtitle = "Setiap pencatatan tersimpan dengan timestamp WIB dan idempotency_key anti-duplikasi."
                )
            }
        } else {
            items(patientLogs, key = { it.logId }) { log ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "+${log.volumeMl} mL",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = log.intakeType.labelId,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = if (log.hasPendingLocalWrite) Icons.Outlined.CloudUpload else Icons.Outlined.CloudDone,
                                    contentDescription = if (log.hasPendingLocalWrite) "Antrean offline" else "Tersinkron",
                                    tint = if (log.hasPendingLocalWrite) clinicalColors.zoneYellow else clinicalColors.zoneGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "${log.recordedAtWib} • Oleh ${log.createdByRole.shortCode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!log.note.isNullOrBlank()) {
                                Text(
                                    text = log.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "key: ${log.idempotencyKey.take(22)}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val canDelete = state.actualRole == UserRole.SUPER_ADMIN ||
                            log.createdByUid == state.currentUserProfile?.uid
                        if (canDelete) {
                            IconButton(
                                onClick = { onDeleteFluidLog(log) },
                                modifier = Modifier.testTag("delete_fluid_log_${log.logId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Hapus log cairan",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
