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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.BbkValidation
import com.example.domain.model.BbkValidationStatus
import com.example.domain.model.ClinicalOrder
import com.example.domain.model.ClinicalOrderCategory
import com.example.domain.model.ClinicalOrderStatus
import com.example.domain.model.PatientRecord
import com.example.domain.model.UserRole
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSagitaClinicalColors
import com.example.ui.viewmodel.SagitaUiState

@Composable
fun ClinicalTab(
    state: SagitaUiState,
    onSubmitBbk: (PatientRecord, Double, Double, Double, String?, Boolean) -> Unit,
    onDecideBbk: (BbkValidation, Boolean, String?) -> Unit,
    onCreateOrder: (PatientRecord, ClinicalOrderCategory, String, String, Double?) -> Unit,
    onVerifyOrderPharmacy: (ClinicalOrder, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = BBK, 1 = Clinical Orders
    val activePatient = state.activePatient
    val clinicalColors = LocalSagitaClinicalColors.current

    // BBK form state
    var proposedBbkText by remember(activePatient?.patientUid) {
        mutableStateOf((activePatient?.bbkKg ?: 60.0).toString())
    }
    var preHdText by remember(activePatient?.patientUid) {
        mutableStateOf(((activePatient?.bbkKg ?: 60.0) + 2.4).toString())
    }
    var postHdText by remember(activePatient?.patientUid) {
        mutableStateOf((activePatient?.bbkKg ?: 60.0).toString())
    }
    var bbkNoteText by remember { mutableStateOf("") }

    // Order form state
    var orderCategory by remember { mutableStateOf(ClinicalOrderCategory.FLUID_TARGET) }
    var orderTitle by remember { mutableStateOf("") }
    var orderInstruction by remember { mutableStateOf("") }
    var orderIdwgText by remember { mutableStateOf("4.5") }

    val canSubmitBbk = state.effectiveRole in listOf(
        UserRole.SUPER_ADMIN, UserRole.KARU, UserRole.PP, UserRole.PA, UserRole.DOKTER
    )
    val canValidateBbk = state.effectiveRole in listOf(
        UserRole.SUPER_ADMIN, UserRole.KARU, UserRole.PP, UserRole.DOKTER
    )
    val canCreateOrder = state.effectiveRole in listOf(
        UserRole.SUPER_ADMIN, UserRole.DOKTER, UserRole.KARU, UserRole.PP
    )
    val canVerifyPharmacy = state.effectiveRole in listOf(
        UserRole.SUPER_ADMIN, UserRole.FARMASI, UserRole.DOKTER, UserRole.KARU
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("clinical_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section toggle chips
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    label = { Text("Validasi BBK (${state.bbkValidations.size})") },
                    modifier = Modifier.testTag("section_bbk_chip")
                )
                FilterChip(
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    label = { Text("Clinical Orders (${state.clinicalOrders.size})") },
                    modifier = Modifier.testTag("section_orders_chip")
                )
            }
        }

        if (selectedSection == 0) {
            // BBK Submission Form
            if (canSubmitBbk && activePatient != null) {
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
                            Text(
                                text = "Pengajuan / Validasi BBK — ${activePatient.fullName}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = preHdText,
                                    onValueChange = { preHdText = it },
                                    label = { Text("Pre-HD (kg)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = postHdText,
                                    onValueChange = { postHdText = it },
                                    label = { Text("Post-HD (kg)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = proposedBbkText,
                                    onValueChange = { proposedBbkText = it },
                                    label = { Text("Usulan BBK") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = bbkNoteText,
                                onValueChange = { bbkNoteText = it.take(280) },
                                label = { Text("Catatan Klinis Ultrafiltrasi") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            val bbkVal = proposedBbkText.toDoubleOrNull()
                            val preVal = preHdText.toDoubleOrNull()
                            val postVal = postHdText.toDoubleOrNull()
                            Button(
                                onClick = {
                                    if (bbkVal != null && preVal != null && postVal != null) {
                                        onSubmitBbk(activePatient, bbkVal, preVal, postVal, bbkNoteText, false)
                                        bbkNoteText = ""
                                    }
                                },
                                enabled = !state.isBusy && bbkVal != null && preVal != null && postVal != null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("submit_bbk_button")
                            ) {
                                Text("Kirim Pengajuan BBK (WIB)")
                            }
                        }
                    }
                }
            }

            if (state.bbkValidations.isEmpty()) {
                item {
                    EmptyClinicalStateCard(
                        title = "Belum ada riwayat validasi BBK",
                        subtitle = "PA/PP dapat mengusulkan BBK pasca sesi dialisis untuk divalidasi real-time."
                    )
                }
            } else {
                items(state.bbkValidations, key = { it.validationId }) { item ->
                    val patientName = state.patients.firstOrNull { it.patientUid == item.patientUid }?.fullName ?: item.patientUid
                    val (bg, fg) = when (item.status) {
                        BbkValidationStatus.VALIDATED -> clinicalColors.zoneGreenContainer to clinicalColors.zoneGreenOnContainer
                        BbkValidationStatus.PENDING -> clinicalColors.zoneYellowContainer to clinicalColors.zoneYellowOnContainer
                        BbkValidationStatus.REJECTED -> clinicalColors.zoneRedContainer to clinicalColors.zoneRedOnContainer
                    }
                    Card(
                        shape = RoundedCornerShape(18.dp),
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
                                Text(patientName, style = MaterialTheme.typography.titleMedium)
                                Surface(shape = RoundedCornerShape(50), color = bg) {
                                    Text(
                                        text = item.status.labelId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fg,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = "BBK Usulan: ${item.proposedBbkKg} kg  |  Pre-HD: ${item.preHdWeightKg} kg  |  Post-HD: ${item.postHdWeightKg} kg",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.recordedAtWib,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!item.clinicalNote.isNullOrBlank()) {
                                Text(
                                    text = item.clinicalNote,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (item.status == BbkValidationStatus.PENDING && canValidateBbk) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onDecideBbk(item, true, "Tervalidasi sesuai klinis pasca HD") },
                                        enabled = !state.isBusy,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("approve_bbk_${item.validationId}")
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Validasi")
                                    }
                                    OutlinedButton(
                                        onClick = { onDecideBbk(item, false, "Perlu evaluasi ulang BBK") },
                                        enabled = !state.isBusy,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("reject_bbk_${item.validationId}")
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Tolak")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Clinical Orders Creation Form
            if (canCreateOrder && activePatient != null) {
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
                            Text(
                                text = "Buat Clinical Order — ${activePatient.fullName}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ClinicalOrderCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = orderCategory == cat,
                                        onClick = { orderCategory = cat },
                                        label = { Text(cat.labelId) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = orderTitle,
                                onValueChange = { orderTitle = it.take(120) },
                                label = { Text("Judul Instruksi Klinis") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = orderInstruction,
                                onValueChange = { orderInstruction = it.take(500) },
                                label = { Text("Detail Instruksi Dokter / Keperawatan") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (orderCategory == ClinicalOrderCategory.FLUID_TARGET) {
                                OutlinedTextField(
                                    value = orderIdwgText,
                                    onValueChange = { orderIdwgText = it },
                                    label = { Text("Target Maks IDWG (%) — cth 4.5") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Button(
                                onClick = {
                                    val idwgRatio = if (orderCategory == ClinicalOrderCategory.FLUID_TARGET) {
                                        orderIdwgText.toDoubleOrNull()?.div(100.0)
                                    } else null
                                    onCreateOrder(activePatient, orderCategory, orderTitle, orderInstruction, idwgRatio)
                                    orderTitle = ""
                                    orderInstruction = ""
                                },
                                enabled = !state.isBusy && orderTitle.trim().length >= 2 && orderInstruction.trim().length >= 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("submit_clinical_order_button")
                            ) {
                                Text("Terbitkan Clinical Order")
                            }
                        }
                    }
                }
            }

            if (state.clinicalOrders.isEmpty()) {
                item {
                    EmptyClinicalStateCard(
                        title = "Belum ada clinical order aktif",
                        subtitle = "Instruksi dokter & verifikasi farmasi akan langsung tersinkron ke seluruh dashboard."
                    )
                }
            } else {
                items(state.clinicalOrders, key = { it.orderId }) { order ->
                    val patientName = state.patients.firstOrNull { it.patientUid == order.patientUid }?.fullName ?: order.patientUid
                    Card(
                        shape = RoundedCornerShape(18.dp),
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
                                Text(order.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (order.status == ClinicalOrderStatus.PHARMACY_VERIFIED) {
                                        clinicalColors.zoneGreenContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Text(
                                        text = order.status.labelId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (order.status == ClinicalOrderStatus.PHARMACY_VERIFIED) {
                                            clinicalColors.zoneGreenOnContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = "$patientName • ${order.category.labelId} • Oleh ${order.createdByRole.labelId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(order.instruction, style = MaterialTheme.typography.bodyMedium)
                            if (order.targetIdwgPercent != null) {
                                Text(
                                    text = "Target IDWG: ${(order.targetIdwgPercent * 100)}%",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!order.pharmacyNote.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = clinicalColors.zoneGreenContainer.copy(alpha = 0.6f)
                                ) {
                                    Text(
                                        text = "Farmasi: ${order.pharmacyNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = clinicalColors.zoneGreenOnContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp)
                                    )
                                }
                            }
                            Text(
                                text = order.recordedAtWib,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (order.status == ClinicalOrderStatus.ACTIVE && canVerifyPharmacy) {
                                Button(
                                    onClick = {
                                        onVerifyOrderPharmacy(order, "Telaah resep & interaksi cairan terverifikasi Farmasi Klinis")
                                    },
                                    enabled = !state.isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("verify_pharmacy_${order.orderId}")
                                ) {
                                    Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Verifikasi Farmasi Klinis")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
