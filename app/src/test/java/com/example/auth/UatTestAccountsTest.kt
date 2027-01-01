package com.example.auth

import com.example.data.local.SagitaUatSessionStore
import com.example.domain.model.BbkValidationStatus
import com.example.domain.model.ClinicalOrderCategory
import com.example.domain.model.ClinicalOrderStatus
import com.example.domain.model.FluidIntakeType
import com.example.domain.model.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UatTestAccountsTest {

    @Test
    fun allSevenRequestedUatAccounts_authenticateWithExactRequestedCredentials() {
        val expectedCredentials = listOf(
            Triple("SAGITAHD-PASIEN", "123456", UserRole.PASIEN),
            Triple("SAGITA-SA", "123456", UserRole.SUPER_ADMIN),
            Triple("SAGITA-KARU", "1233456", UserRole.KARU),
            Triple("SAGITA-PP", "123456", UserRole.PP),
            Triple("SAGITA-PA", "123456", UserRole.PA),
            Triple("SAGITA-DOKTER", "123456", UserRole.DOKTER),
            Triple("SAGITA-FARMASI", "123456", UserRole.FARMASI)
        )

        assertEquals(7, UatTestAccounts.all.size)

        for ((user, pass, expectedRole) in expectedCredentials) {
            val matched = UatTestAccounts.authenticate(user, pass)
            assertNotNull("Expected valid login for $user", matched)
            assertEquals("Wrong role for $user", expectedRole, matched!!.profile.role)

            // Wrong password must always fail
            assertNull("Wrong password must fail for $user", UatTestAccounts.authenticate(user, "wrongpass"))
        }

        // Verify KARU specifically requires 1233456 (not 123456)
        assertNull(UatTestAccounts.authenticate("SAGITA-KARU", "123456"))

        // Verify MRN & NIP aliases work seamlessly for the redesigned Pasien / Petugas inputs
        assertEquals(UserRole.PASIEN, UatTestAccounts.authenticate("RM-HD-1001", "123456")?.profile?.role)
        assertEquals(UserRole.KARU, UatTestAccounts.authenticate("KARU-001", "1233456")?.profile?.role)
        assertEquals(1, UatTestAccounts.patientAccounts().size)
        assertEquals(6, UatTestAccounts.staffAccounts().size)
    }

    @Test
    fun uatSessionStore_enforcesRbacAndSyncsAcrossAllSevenRoles() = runTest {
        val store = SagitaUatSessionStore.createFreshForTest()
        val pasien = UatTestAccounts.authenticate("SAGITAHD-PASIEN", "123456")!!
        val pa = UatTestAccounts.authenticate("SAGITA-PA", "123456")!!
        val pp = UatTestAccounts.authenticate("SAGITA-PP", "123456")!!
        val dokter = UatTestAccounts.authenticate("SAGITA-DOKTER", "123456")!!
        val farmasi = UatTestAccounts.authenticate("SAGITA-FARMASI", "123456")!!
        val karu = UatTestAccounts.authenticate("SAGITA-KARU", "1233456")!!
        val sa = UatTestAccounts.authenticate("SAGITA-SA", "123456")!!

        // 1. Patient sees only own patient record; PP sees Floor 1 only (2 patients); SA sees all 4
        val patientRecords = store.observePatientsFor(pasien).first()
        assertEquals(1, patientRecords.size)
        assertEquals(2, store.observePatientsFor(pp).first().size)
        assertEquals(1, store.observePatientsFor(pa).first().size)
        assertEquals(4, store.observePatientsFor(sa).first().size)

        // 2. Patient logs +200 mL -> immediately visible to PA, PP, KARU, SA
        val targetPatient = patientRecords.first()
        assertTrue(store.logFluidIntake(pasien, targetPatient, 200, FluidIntakeType.WATER, "Uji pasien", UserRole.PASIEN).isSuccess)
        val saLogs = store.observeFluidLogsFor(sa).first()
        assertTrue(saLogs.any { it.patientUid == targetPatient.patientUid && it.volumeMl == 200 && it.note == "Uji pasien" })

        // 3. PA proposes BBK -> PA cannot self-validate; PP validates -> terminal lock blocks re-edit by KARU
        assertTrue(store.submitBbkValidation(pa, targetPatient, 61.0, 63.5, 61.1, "Usulan UAT PA", false).isSuccess)
        val pendingBbk = store.observeBbkFor(pp).first().first { it.clinicalNote == "Usulan UAT PA" }
        assertTrue(store.decideBbkValidation(pa, pendingBbk, true, "Self validate").isFailure)
        assertTrue(store.decideBbkValidation(pp, pendingBbk, true, "Validasi PP Lantai 1").isSuccess)
        val validatedBbk = store.observeBbkFor(karu).first().first { it.validationId == pendingBbk.validationId }
        assertEquals(BbkValidationStatus.VALIDATED, validatedBbk.status)
        assertTrue(store.decideBbkValidation(karu, validatedBbk, false, "Override attempt").isFailure)

        // 4. Dokter creates clinical order -> Farmasi verifies -> status becomes PHARMACY_VERIFIED
        assertTrue(
            store.createClinicalOrder(
                dokter,
                targetPatient,
                ClinicalOrderCategory.MEDICATION,
                "Evaluasi Diuretik",
                "Pantau tekanan darah pre-HD dan output urin 24 jam.",
                null
            ).isSuccess
        )
        val newOrder = store.observeOrdersFor(farmasi).first().first { it.title == "Evaluasi Diuretik" }
        assertTrue(store.verifyClinicalOrderPharmacy(farmasi, newOrder, "Terverifikasi Farmasi UAT").isSuccess)
        val verifiedOrder = store.observeOrdersFor(pasien).first().first { it.orderId == newOrder.orderId }
        assertEquals(ClinicalOrderStatus.PHARMACY_VERIFIED, verifiedOrder.status)

        // 5. KARU triggers NON_REGULER call; PA is denied
        assertTrue(store.createKaruNonRegulerCall(pa, targetPatient, "Unauthorized").isFailure)
        assertTrue(store.createKaruNonRegulerCall(karu, targetPatient, "Cito overload UAT").isSuccess)
        assertTrue(store.observeSchedulesFor(sa).first().any { it.karuCallNote == "Cito overload UAT" })
    }
}
